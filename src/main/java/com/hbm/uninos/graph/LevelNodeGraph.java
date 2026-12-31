package com.hbm.uninos.graph;

import com.hbm.Constants;
import com.hbm.uninos.NetInbox;
import com.hbm.util.ChunkPositionIndex;
import dev.golem.core.world.BlockStorage;
import dev.golem.core.world.CompatSavedData;
import dev.golem.core.world.Regions;
import com.hbm.tileentity.GraphResident;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.stream.LongStream;

/**
 * The per-level conductor graph: first-class nodes at junctions, devices and run ends; interior cells as ordered positions on a segment.
 */
public class LevelNodeGraph<D> extends CompatSavedData<LevelNodeGraph<D>> {

    /**
     * The "nothing is blocking" answer; packed ChunkPos keys at z = -2^31, past every world border.
     */
    public static final long NO_BLOCKER = Long.MIN_VALUE;
    /**
     * Blocked by a chunk the prober could not name, so the face must keep polling - never a silent park.
     */
    public static final long BLOCKER_UNKNOWN = Long.MIN_VALUE + 1;
    protected static final Direction[] DIRS = Direction.values();
    protected static final int OPEN_ALL = 0x3F;
    protected static final long[] EMPTY_INTERIOR = new long[0];
    /**
     * Folds whose smaller side exceeds this run on the off-thread compiler; below it the eager absorb is microseconds.
     */
    protected static final int COMPILE_GATE = 256;
    // Codec.LONG.listOf() boxes one Long per cell at each end; LONG_STREAM round-trips a LongArrayTag.
    protected static final Codec<long[]> LONGS = Codec.LONG_STREAM.xmap(LongStream::toArray, Arrays::stream);
    protected static final MapCodec<long[]> REMOTE_CODEC =
            LONGS.optionalFieldOf("r").xmap(
                    o -> o.orElse(EMPTY_INTERIOR),
                    a -> a.length == 0 ? Optional.empty() : Optional.of(a));
    protected static final Codec<NodeEntry> NODE_CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("p").forGetter(NodeEntry::pos),
            Codec.INT.fieldOf("o").forGetter(NodeEntry::mask),
            Codec.INT.fieldOf("d").forGetter(NodeEntry::dataIdx),
            Codec.BOOL.optionalFieldOf("dev", false).forGetter(NodeEntry::dev),
            REMOTE_CODEC.forGetter(NodeEntry::remote),
            Codec.LONG.optionalFieldOf("m", GraphNode.NO_MACHINE).forGetter(NodeEntry::machine)
    ).apply(i, NodeEntry::new));
    protected static final Codec<SegmentEntry> SEGMENT_CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("a").forGetter(SegmentEntry::endA),
            Codec.LONG.fieldOf("b").forGetter(SegmentEntry::endB),
            Codec.INT.fieldOf("da").forGetter(SegmentEntry::dirA),
            Codec.INT.fieldOf("db").forGetter(SegmentEntry::dirB),
            Codec.INT.fieldOf("d").forGetter(SegmentEntry::dataIdx),
            LONGS.fieldOf("cells").forGetter(SegmentEntry::interior)
    ).apply(i, SegmentEntry::new));
    // Built once per provider: DFU names every codec it wraps by eager string concatenation, and each graph
    // lookup (several per machine tick) asks for one.
    protected static final Map<IGraphProvider<?>, Codec<?>> CODECS = new ConcurrentHashMap<>();
    protected static volatile Consumer<Runnable> COMPILER = defaultCompiler();
    protected final IGraphProvider<D> provider;
    /** Concurrent: block entities load and unload on region workers. */
    private final Map<Long, FlowMeter> meters = new ConcurrentHashMap<>();
    protected final Long2ObjectOpenHashMap<GraphNode<D>> nodesByPos = new Long2ObjectOpenHashMap<>();
    protected final Long2ObjectOpenHashMap<GraphSegment<D>> interiorIndex = new Long2ObjectOpenHashMap<>();
    protected final ReferenceOpenHashSet<NodeNetwork<D>> networks = new ReferenceOpenHashSet<>();
    protected final Long2ObjectOpenHashMap<LongOpenHashSet> nodesByChunk = new Long2ObjectOpenHashMap<>();
    /** Chunks whose cells are checked against their blocks once, when they next load, after a session ended unclean. */
    protected final LongOpenHashSet uncheckedChunks = new LongOpenHashSet();
    /** Each block entity holding machine nodes, with the cells it holds, its own first. */
    protected final Long2ObjectOpenHashMap<long[]> machines = new Long2ObjectOpenHashMap<>();
    protected final Long2ObjectOpenHashMap<ReferenceOpenHashSet<GraphNode<D>>> parkedByChunk =
            new Long2ObjectOpenHashMap<>();
    protected final Long2ObjectOpenHashMap<ReferenceOpenHashSet<GraphSegment<D>>> parkedSegmentsByChunk =
            new Long2ObjectOpenHashMap<>();
    /**
     * Finished (or failed) jobs, handed back to the server thread; each application is O(1).
     */
    protected final ConcurrentLinkedQueue<CompiledFold<D>> readySwaps =
            new ConcurrentLinkedQueue<>();
    /**
     * Out-channel from a face probe: which chunk made the last face UNKNOWN, so the drain parks it; server-thread confined.
     */
    public long probeBlocker = NO_BLOCKER;
    /**
     * Monotonic, so a node's stale {@code floodStamp} is a mismatch rather than state that must be cleared.
     */
    protected int floodGeneration;

    /** Bumped by every edit that can change a cell's net, data or open faces. */
    protected long version;

    public LevelNodeGraph(IGraphProvider<D> provider) {
        this.provider = provider;
    }

    protected void deferEdit(Runnable op) {
        setDirty();
        NetInbox.defer(op);
    }

    /**
     * A check-then-act edit: reads decided outside the window can be stale by the time queued edits apply, so the whole
     * decision moves into the window.
     */
    public void edit(Runnable op) {
        if (NetInbox.deferring()) deferEdit(op);
        else op.run();
    }

    /** Changes whenever a join derived from this graph's nets, data or open faces may be stale. */
    public long version() {
        return version;
    }

    protected void edited() {
        version++;
        setDirty();
    }

    /**
     * Drop every per-net derivation keyed on the FIRST-CLASS topology; attachment is slot-indexed, throughputCap is data-only.
     */
    protected static <D> void topologyChanged(NodeNetwork<D> net) {
        net.attachment = null;
    }

    /**
     * Drop a segment the graph does not own; the surviving shell + peel list keep stale index entries resolving, no eager re-point.
     */
    protected static <D> void retire(NodeNetwork<D> net, GraphSegment<D> s, @Nullable GraphSegment<D> successor) {
        net.segments.remove(s);
        if (net.pendingSegments != null) net.pendingSegments.remove(s);
        s.net = null;
        s.forwardTo = successor;
        s.dropArrays();
    }

    protected static <D> int indexOf(GraphSegment<D> s, long posKey) {
        int i = s.offsetOf(posKey);
        if (i < 0) throw new IllegalStateException("interiorIndex disagrees with the segment's own cell list");
        return i;
    }

    protected static <D> boolean rangeContains(GraphSegment<D> s, long posKey) {
        for (int i = 0, n = s.cellCount(); i < n; i++) {
            if (s.cellAt(i) == posKey) return true;
        }
        return false;
    }

    protected static <D> void queue(NodeNetwork<D> net, GraphNode<D> node) {
        if (net.pendingProbe == null) net.pendingProbe = new ReferenceOpenHashSet<>();
        net.pendingProbe.add(node);
    }

    protected static <D> void queue(NodeNetwork<D> net, GraphSegment<D> segment) {
        if (net.pendingSegments == null) net.pendingSegments = new ReferenceOpenHashSet<>();
        net.pendingSegments.add(segment);
    }

    public static void invalidateEndpointsAt(ServerLevel level, BlockPos pos) {
        List<LevelNodeGraph<?>> graphs = graphsOf(level);
        for (int i = 0; i < graphs.size(); i++) graphs.get(i).invalidateNode(pos.asLong());
    }

    public static boolean anyEndpointLookingAt(ServerLevel level, BlockPos pos) {
        List<LevelNodeGraph<?>> graphs = graphsOf(level);
        for (int i = 0; i < graphs.size(); i++) if (graphs.get(i).hasOpenFaceTowards(pos.asLong())) return true;
        return false;
    }

    public static long chunkOf(long posKey) {
        return ChunkPos.pack(SectionPos.blockToSectionCoord(BlockPos.getX(posKey)),
                SectionPos.blockToSectionCoord(BlockPos.getZ(posKey)));
    }

    public static boolean resident(ServerLevel level, long posKey) {
        return level.getChunkSource().getChunkNow(
                SectionPos.blockToSectionCoord(BlockPos.getX(posKey)),
                SectionPos.blockToSectionCoord(BlockPos.getZ(posKey))) != null;
    }

    protected static void mergeFloods(int ri, int rj, int[] parent, ArrayDeque<Object>[] queues,
                                    List<Object>[] comps) {
        if (comps[ri].size() < comps[rj].size()) {
            int t = ri;
            ri = rj;
            rj = t;
        }
        parent[rj] = ri;
        queues[ri].addAll(queues[rj]);
        comps[ri].addAll(comps[rj]);
        queues[rj] = null;
        comps[rj] = null;
    }

    protected static int floodStampOf(Object o) {
        return o instanceof GraphNode<?> n ? n.floodStamp : ((GraphSegment<?>) o).floodStamp;
    }

    protected static int floodOwnerOf(Object o) {
        return o instanceof GraphNode<?> n ? n.floodOwner : ((GraphSegment<?>) o).floodOwner;
    }

    protected static void setFlood(Object o, int gen, int owner) {
        if (o instanceof GraphNode<?> n) {
            n.floodStamp = gen;
            n.floodOwner = owner;
        } else {
            GraphSegment<?> s = (GraphSegment<?>) o;
            s.floodStamp = gen;
            s.floodOwner = owner;
        }
    }

    protected static int findRoot(int[] parent, int i) {
        while (parent[i] != i) {
            parent[i] = parent[parent[i]];
            i = parent[i];
        }
        return i;
    }

    public static long offset(long key, Direction dir) {
        return BlockPos.asLong(
                BlockPos.getX(key) + dir.getStepX(),
                BlockPos.getY(key) + dir.getStepY(),
                BlockPos.getZ(key) + dir.getStepZ());
    }

    protected static int directionBetween(long from, long to) {
        int dx = BlockPos.getX(to) - BlockPos.getX(from);
        if (dx != 0) return dx > 0 ? 5 : 4; // EAST / WEST
        int dy = BlockPos.getY(to) - BlockPos.getY(from);
        if (dy != 0) return dy > 0 ? 1 : 0; // UP / DOWN
        return BlockPos.getZ(to) - BlockPos.getZ(from) > 0 ? 3 : 2; // SOUTH / NORTH
    }

    protected static Consumer<Runnable> defaultCompiler() {
        ExecutorService ex =
                Executors.newSingleThreadExecutor(r -> {
                    Thread t = new Thread(r, "hbm-graph-fold-compiler");
                    t.setDaemon(true);
                    return t;
                });
        return ex::execute;
    }

    protected static int vGroup(GraphNode<?> v, int d1, int d2) {
        return (v.ef == null ? 0 : v.ef.probedMask) & ~((1 << d1) | (1 << d2));
    }

    /**
     * The worker: build merged cells and verdict bits in final endA'->endB' order; pure arithmetic over racy reads, no locks.
     */
    protected static <D> void compileFold(CompiledFold<D> c) {
        GraphSegment<D> keep = c.keepIs1 ? c.s1 : c.s2;
        GraphSegment<D> give = c.keepIs1 ? c.s2 : c.s1;
        int nk = keep.cellCount();
        int ng = give.cellCount();
        long[] cells = new long[nk + 1 + ng];
        int[] groups = new int[cells.length];
        if (c.atB) {
            for (int i = 0; i < nk; i++) {
                cells[i] = keep.cellAt(i);
                groups[i] = keep.groupAt(i);
            }
            cells[nk] = c.v.posKey;
            groups[nk] = c.vGroup;
            for (int j = 0; j < ng; j++) {
                int idx = c.giveForward ? j : ng - 1 - j;
                cells[nk + 1 + j] = give.cellAt(idx);
                groups[nk + 1 + j] = give.groupAt(idx);
            }
        } else {
            for (int j = 0; j < ng; j++) {
                int idx = c.giveForward ? ng - 1 - j : j;
                cells[j] = give.cellAt(idx);
                groups[j] = give.groupAt(idx);
            }
            cells[ng] = c.v.posKey;
            groups[ng] = c.vGroup;
            for (int i = 0; i < nk; i++) {
                cells[ng + 1 + i] = keep.cellAt(i);
                groups[ng + 1 + i] = keep.groupAt(i);
            }
        }
        long[] bits = new long[(cells.length * 6 + 63) / 64];
        int unprobed = 0;
        for (int i = 0; i < cells.length; i++) {
            long prev = i == 0 ? c.endAPos : cells[i - 1];
            long next = i == cells.length - 1 ? c.endBPos : cells[i + 1];
            int runMask = (1 << directionBetween(cells[i], prev)) | (1 << directionBetween(cells[i], next));
            int g = groups[i] & ~runMask & OPEN_ALL;
            for (int f = 0; f < 6; f++) {
                if ((g & (1 << f)) != 0) {
                    int b = i * 6 + f;
                    bits[b >> 6] |= 1L << (b & 63);
                }
            }
            unprobed += 4 - Integer.bitCount(g);
        }
        c.bits = bits;
        c.unprobed = unprobed;
        c.cells = cells;
    }

    /**
     * Upstream keeps the per-level graph list on a {@code hbm$graphs()} mixin over {@code ServerLevel}
     * and its save file identity in a {@code SavedDataType}. Continuum holds the list in a map keyed by
     * level and goes through Golem Core's {@link CompatSavedData}, which is what makes one graph load on
     * three different SavedData APIs. {@link #clearLevel} is the counterpart of the map.
     */
    protected static final ConcurrentHashMap<Level, CopyOnWriteArrayList<LevelNodeGraph<?>>> GRAPHS = new ConcurrentHashMap<>();
    protected static final ConcurrentHashMap<Level, ConcurrentHashMap<String, LevelNodeGraph<?>>> BY_ID = new ConcurrentHashMap<>();

    protected static List<LevelNodeGraph<?>> graphsOf(Level level) {
        List<LevelNodeGraph<?>> graphs = GRAPHS.get(level);
        return graphs == null ? List.of() : graphs;
    }

    public static void clearLevel(Level level) {
        GRAPHS.remove(level);
        BY_ID.remove(level);
    }

    /**
     * Whether a block entity is being removed because its <b>block</b> went, rather than because its
     * chunk is unloading: the question every conductor has to answer before dropping its cells.
     *
     * <p>Dropping cells on an unload would tear a network in half whenever a player walked away from
     * it; the graph parks unloaded cells and keeps them in the save instead. The block state at the
     * position tells the two apart: a removal has already written the new state by the time the block
     * entity hears about it, and an unload has written nothing.
     *
     * <p>The state is read from the chunk we are handed, not through the level: an unload runs this from
     * inside the chunk's own teardown, and {@code Level.getBlockState} would ask the chunk source for a
     * chunk that is on its way out and block the server thread forever. A chunk that cannot be read
     * without loading is an unload, which answers no anyway.
     */
    public static boolean blockWentWithIt(BlockEntity owner) {
        if (!(owner.getLevel() instanceof ServerLevel server)) return false;
        BlockPos pos = owner.getBlockPos();
        LevelChunk chunk = server.getChunkSource().getChunkNow(
                SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
        return chunk != null && !chunk.getBlockState(pos).is(owner.getBlockState().getBlock());
    }

    @Override
    protected Codec<LevelNodeGraph<D>> codec() {
        return codec(provider);
    }

    /**
     * Queues every chunk holding cells for one check against its blocks and checks the loaded ones now. Chunks are
     * written all the time and the graph only with a full save, so a killed game can come back with cells whose blocks
     * are gone, and nothing else would remove them.
     */
    public void checkAfterUncleanEnd(ServerLevel level) {
        uncheckedChunks.addAll(nodesByChunk.keySet());
        setDirty();
        for (LongOpenHashSet inChunk : new ArrayList<>(nodesByChunk.values())) {
            if (inChunk.isEmpty()) continue;
            long any = inChunk.iterator().nextLong();
            LevelChunk chunk = level.getChunkSource().getChunkNow(
                    SectionPos.blockToSectionCoord(BlockPos.getX(any)), SectionPos.blockToSectionCoord(BlockPos.getZ(any)));
            if (chunk != null && uncheckedChunks.remove(chunkOf(any))) dropCellsInAir(level, chunk);
        }
    }

    /** Drops this chunk's cells that stand in air: every cell stands in a block of its owner. */
    public int dropCellsInAir(ServerLevel level, LevelChunk chunk) {
        LongOpenHashSet inChunk = nodesByChunk.get(chunkOf(chunk.getPos().getWorldPosition().asLong()));
        if (inChunk == null) return 0;
        LongArrayList gone = new LongArrayList();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (LongIterator it = inChunk.iterator(); it.hasNext(); ) {
            long cell = it.nextLong();
            pos.set(cell);
            if (BlockStorage.inSections(level, pos.getX(), pos.getZ()) && chunk.getBlockState(pos).isAir()) gone.add(cell);
        }
        for (int i = 0; i < gone.size(); i++) removeNode(gone.getLong(i));
        if (!gone.isEmpty()) Constants.LOG.warn("Dropped {} network cell(s) with no block in chunk {}", gone.size(), chunk.getPos());
        return gone.size();
    }

    /** Every graph id requested or registered, loaded before each tick's level ticks while hosted. */
    protected static final ConcurrentHashMap<String, IGraphProvider<?>> KNOWN = new ConcurrentHashMap<>();

    protected static String keyOf(String id) {
        return id.indexOf(':') < 0 ? Constants.MOD_ID + ":" + id : id;
    }

    /** Init-time, for an addon graph a region worker may touch first: it is loaded with every level from the start. */
    public static void register(IGraphProvider<?> provider, String id) {
        KNOWN.putIfAbsent(keyOf(id), provider);
    }

    /** Loads every known graph in {@code level} on the main thread, since a region worker cannot. Hosted only. */
    public static void preloadKnown(ServerLevel level) {
        if (!Regions.hosted()) return;
        KNOWN.forEach((key, provider) -> getOrCreate(level, provider, key));
    }

    /** {@code id} is the saved-data id, {@code namespace:path}; a bare path is in the {@code hbm} namespace. */
    @SuppressWarnings("unchecked")
    public static <D> LevelNodeGraph<D> getOrCreate(ServerLevel level, IGraphProvider<D> provider, String id) {
        String key = keyOf(id);
        ConcurrentHashMap<String, LevelNodeGraph<?>> byId = BY_ID.get(level);
        LevelNodeGraph<?> held = byId == null ? null : byId.get(key);
        if (held != null) return (LevelNodeGraph<D>) held;
        KNOWN.putIfAbsent(key, provider);
        Regions.assertMainOrExclusive("Graph load " + key);
        LevelNodeGraph<D> graph = CompatSavedData.get(level, key, () -> new LevelNodeGraph<>(provider), codec(provider));
        BY_ID.computeIfAbsent(level, k -> new ConcurrentHashMap<>()).put(key, graph);
        List<LevelNodeGraph<?>> graphs = GRAPHS.computeIfAbsent(level, k -> new CopyOnWriteArrayList<>());
        if (graphs.contains(graph)) return graph;
        graphs.add(graph);
        if (GraphSession.lastEndedUnclean(level.getServer())) graph.checkAfterUncleanEnd(level);
        return graph;
    }

    public static void invalidateEndpointsAround(ServerLevel level, BlockPos pos) {
        List<LevelNodeGraph<?>> graphs = graphsOf(level);
        for (int i = 0; i < graphs.size(); i++) graphs.get(i).invalidateAround(pos.asLong());
    }

    /**
     * The third notification channel, the only one that reaches a FOREIGN endpoint; fires on rising edges into FULL.
     */
    public static void onChunkFull(ServerLevel level, LevelChunk chunk) {

        List<LevelNodeGraph<?>> graphs = graphsOf(level);
        if (graphs.isEmpty()) return;
        long chunkKey = ChunkPositionIndex.chunkOf(chunk.getPos().getWorldPosition().asLong());
        for (int i = 0; i < graphs.size(); i++) {
            LevelNodeGraph<?> graph = graphs.get(i);
            if (graph.nodeCount() == 0) continue;
            if (!graph.uncheckedChunks.isEmpty() && graph.uncheckedChunks.remove(chunkKey)) {
                graph.setDirty();
                graph.dropCellsInAir(level, chunk);
            }
            graph.queueNodesIn(chunkKey);
            graph.unparkChunk(chunkKey);
            for (var entry : chunk.getBlockEntities().entrySet()) {
                if (entry.getValue() instanceof GraphResident) continue;
                graph.invalidateAround(entry.getKey().asLong());
            }
        }
    }

    @SuppressWarnings("unchecked")
    public static <D> Codec<LevelNodeGraph<D>> codec(IGraphProvider<D> provider) {
        return (Codec<LevelNodeGraph<D>>) CODECS.computeIfAbsent(provider, key ->
                graphDataCodec(provider).xmap(gd -> fromData(gd, provider), LevelNodeGraph::toData));
    }

    protected static <D> Codec<GraphData<D>> graphDataCodec(IGraphProvider<D> provider) {
        return RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("v", 1).forGetter(GraphData::version),
                provider.dataCodec().listOf().fieldOf("data").forGetter(GraphData::data),
                NODE_CODEC.listOf().fieldOf("nodes").forGetter(GraphData::nodes),
                SEGMENT_CODEC.listOf().optionalFieldOf("segs", List.of()).forGetter(GraphData::segments),
                Codec.LONG.listOf().optionalFieldOf("unchecked", List.of()).forGetter(GraphData::unchecked)
        ).apply(i, GraphData::new));
    }

    protected static <D> GraphData<D> toData(LevelNodeGraph<D> graph) {
        NetInbox.drainForSave();
        Object2IntOpenHashMap<D> index = new Object2IntOpenHashMap<>();
        index.defaultReturnValue(-1);
        List<D> dataTable = new ArrayList<>();
        List<NodeEntry> entries = new ArrayList<>(graph.nodesByPos.size());
        for (GraphNode<D> node : graph.nodesByPos.values()) {
            int di = dataIndexOf(index, dataTable, node.data);
            long[] remote = node.hasRemoteLinks() ? node.remoteLinks.toLongArray() : EMPTY_INTERIOR;
            entries.add(new NodeEntry(node.posKey, node.openConnections, di, node.device, remote, node.machine));
        }
        List<SegmentEntry> segs = new ArrayList<>();
        for (GraphSegment<D> s : graph.allSegments()) {
            long[] cells = new long[s.cellCount()];
            for (int i = 0; i < cells.length; i++) cells[i] = s.cellAt(i);
            segs.add(new SegmentEntry(s.endA.posKey, s.endB.posKey, s.dirA, s.dirB,
                    dataIndexOf(index, dataTable, s.data), cells));
        }
        List<Long> unchecked = new ArrayList<>(graph.uncheckedChunks);
        return new GraphData<>(5, dataTable, entries, segs, unchecked);
    }

    protected static <D> int dataIndexOf(Object2IntOpenHashMap<D> index, List<D> table, D data) {
        int di = index.getInt(data);
        if (di < 0) {
            di = table.size();
            index.put(data, di);
            table.add(data);
        }
        return di;
    }

    protected static <D> LevelNodeGraph<D> fromData(GraphData<D> gd, IGraphProvider<D> provider) {
        LevelNodeGraph<D> graph = new LevelNodeGraph<>(provider);
        for (NodeEntry e : gd.nodes()) {
            GraphNode<D> node = new GraphNode<>(e.pos(), gd.data().get(e.dataIdx()), e.mask());
            node.device = e.dev();
            if (e.remote().length != 0) node.remoteLinks = new LongOpenHashSet(e.remote());
            node.machine = e.machine();
            // the owner's own cell answers as an endpoint at itself
            if (e.machine() == e.pos()) node.selfEndpoint = true;
            if (e.machine() != GraphNode.NO_MACHINE) graph.indexMachineCell(e.machine(), e.pos());
            graph.nodesByPos.put(e.pos(), node);
            graph.nodesByChunk.computeIfAbsent(chunkOf(e.pos()), k -> new LongOpenHashSet()).add(e.pos());
        }
        for (SegmentEntry e : gd.segments()) {
            GraphNode<D> endA = graph.nodesByPos.get(e.endA());
            GraphNode<D> endB = graph.nodesByPos.get(e.endB());
            if (endA == null || endB == null) {
                throw new IllegalStateException("segment endpoint without a node entry - the save is corrupt");
            }
            long[] interior = e.interior();
            GraphSegment<D> s = new GraphSegment<>(endA, endB, e.dirA(), e.dirB(), interior,
                    gd.data().get(e.dataIdx()));
            endA.segments[e.dirA()] = s;
            endB.segments[e.dirB()] = s;
            endA.degree++;
            endB.degree++;
            for (long c : interior) {
                graph.interiorIndex.put(c, s);
                graph.nodesByChunk.computeIfAbsent(chunkOf(c), k -> new LongOpenHashSet()).add(c);
            }
        }
        graph.uncheckedChunks.addAll(gd.unchecked());
        graph.rebuildNetworks();
        if (gd.version() < 2) {
            for (GraphNode<D> node : new ArrayList<>(graph.nodesByPos.values())) graph.foldAt(node);
        }
        return graph;
    }

    /**
     * Hold node until chunkKey loads instead of re-probing it every tick; no race, both run on the server thread.
     */
    protected void park(GraphNode<D> node, long chunkKey) {
        parkedByChunk.computeIfAbsent(chunkKey, k -> new ReferenceOpenHashSet<>()).add(node);
    }

    protected void parkSegment(GraphSegment<D> segment, long chunkKey) {
        parkedSegmentsByChunk.computeIfAbsent(chunkKey, k -> new ReferenceOpenHashSet<>()).add(segment);
    }

    public void unparkChunk(long chunkKey) {
        if (NetInbox.deferring()) {
            NetInbox.defer(() -> unparkChunk(chunkKey));
            return;
        }
        ReferenceOpenHashSet<GraphNode<D>> waiting = parkedByChunk.remove(chunkKey);
        if (waiting != null) {
            for (GraphNode<D> node : waiting) {
                if (node.net != null && node.ef != null && nodesByPos.get(node.posKey) == node) {
                    queue(node.net, node);
                }
            }
        }
        ReferenceOpenHashSet<GraphSegment<D>> waitingSegs = parkedSegmentsByChunk.remove(chunkKey);
        if (waitingSegs != null) {
            for (GraphSegment<D> s : waitingSegs) {
                if (s.net != null && s.net.segments.contains(s)) queue(s.net, s);
            }
        }
    }

    public int parkedCount(long chunkKey) {
        int n = 0;
        ReferenceOpenHashSet<GraphNode<D>> waiting = parkedByChunk.get(chunkKey);
        if (waiting != null) n += waiting.size();
        ReferenceOpenHashSet<GraphSegment<D>> segs = parkedSegmentsByChunk.get(chunkKey);
        if (segs != null) n += segs.size();
        return n;
    }

    public GraphNode<D> getNode(long posKey) {
        return nodesByPos.get(posKey);
    }

    public boolean containsCell(long posKey) {
        return nodesByPos.containsKey(posKey) || interiorIndex.containsKey(posKey);
    }

    /**
     * Is posKey a member of net? Never write net.nodes.contains(posKey) - it autoboxes and answers false forever.
     */
    public boolean isMember(NodeNetwork<D> net, long posKey) {
        GraphNode<D> node = nodesByPos.get(posKey);
        if (node != null) return node.net == net;
        GraphSegment<D> s = segmentAtNoWrite(posKey);
        return s != null && s.net == net;
    }

    public boolean isQueued(NodeNetwork<D> net, long posKey) {
        GraphNode<D> node = nodesByPos.get(posKey);
        if (node != null) return net.pendingProbe != null && net.pendingProbe.contains(node);
        GraphSegment<D> s = segmentAtNoWrite(posKey);
        return s != null && net.pendingSegments != null && net.pendingSegments.contains(s);
    }

    public NodeNetwork<D> networkAt(long posKey) {
        GraphNode<D> node = nodesByPos.get(posKey);
        if (node != null) return node.net;
        GraphSegment<D> s = segmentAtNoWrite(posKey);
        return s == null ? null : s.net;
    }

    // Do not mutate.
    public ReferenceOpenHashSet<NodeNetwork<D>> networks() {
        return networks;
    }

    public int nodeCount() {
        return nodesByPos.size() + interiorIndex.size();
    }

    public void addNode(long posKey, D data, int openConnections) {
        if (NetInbox.deferring()) {
            deferEdit(() -> addNode(posKey, data, openConnections));
            return;
        }
        if (containsCell(posKey)) return;
        addNode(new GraphNode<>(posKey, data, openConnections));
    }

    /**
     * Holds {@code cells} (cell to open faces) as machine nodes of the block entity at {@code owner}, so the machine
     * is a member of the networks they join: every cell carries {@code data} and links to the owner's own cell,
     * which is always held (with its mask from {@code cells}, closed otherwise) and answers as an endpoint at itself,
     * so whatever reads a network's members finds the block entity there. Machine nodes never fold into a run and
     * persist with the graph.
     *
     * <p>Replaces whatever the owner held before; an unchanged attachment is left alone, so the owner calls this on
     * load ({@link com.hbm.tileentity.GraphResident#onGraphLoad}) and on every neighbour or state change that moves
     * its cells, and {@link #detachMachine} when it stops conducting. A block entity removed with its block is
     * detached by {@link com.hbm.tileentity.TileEntityLoadedBase}; one replaced under the same block leaves them to its
     * successor, which on load either attaches or detaches. The cells are the machine's own blocks: an
     * ordinary node found there is dropped, another machine's is an error.
     */
    public void attachMachine(long owner, D data, Long2IntMap cells) {
        if (NetInbox.deferring()) {
            Long2IntMap held = new Long2IntOpenHashMap(cells);
            deferEdit(() -> attachMachine(owner, data, held));
            return;
        }
        if (holds(owner, data, cells)) return;
        detachMachine(owner);
        long[] held = new long[1 + cells.size() - (cells.containsKey(owner) ? 1 : 0)];
        int count = 0;
        held[count++] = owner;
        addMachineNode(owner, owner, data, cells.getOrDefault(owner, 0));
        for (var entry : cells.long2IntEntrySet()) {
            long cell = entry.getLongKey();
            if (cell == owner) continue;
            addMachineNode(owner, cell, data, entry.getIntValue());
            addRemoteLink(owner, cell);
            held[count++] = cell;
        }
        setSelfEndpoint(owner, true);
        machines.put(owner, held);
    }

    /** Drops every machine node the block entity at {@code owner} holds; nothing when it holds none. */
    public void detachMachine(long owner) {
        if (NetInbox.deferring()) {
            deferEdit(() -> detachMachine(owner));
            return;
        }
        long[] held = machines.remove(owner);
        if (held == null) return;
        for (long cell : held) {
            GraphNode<D> node = nodesByPos.get(cell);
            if (node != null && node.machine == owner) removeNode(cell);
        }
    }

    /** {@link #detachMachine} in every graph of {@code level}. */
    public static void detachMachines(ServerLevel level, long owner) {
        List<LevelNodeGraph<?>> graphs = graphsOf(level);
        for (int i = 0; i < graphs.size(); i++) graphs.get(i).detachMachine(owner);
    }

    /** Whether any graph of {@code level} holds machine nodes for {@code owner}. */
    public static boolean holdsMachine(ServerLevel level, long owner) {
        List<LevelNodeGraph<?>> graphs = graphsOf(level);
        for (int i = 0; i < graphs.size(); i++) if (graphs.get(i).machines.containsKey(owner)) return true;
        return false;
    }

    protected boolean holds(long owner, D data, Long2IntMap cells) {
        long[] held = machines.get(owner);
        if (held == null || held.length != 1 + cells.size() - (cells.containsKey(owner) ? 1 : 0)) return false;
        for (long cell : held) {
            GraphNode<D> node = nodesByPos.get(cell);
            if (node == null || node.machine != owner || !node.data.equals(data)) return false;
            if (cell != owner && !cells.containsKey(cell)) return false;
            if (node.openConnections != cells.getOrDefault(cell, 0)) return false;
        }
        return true;
    }

    protected void addMachineNode(long owner, long cell, D data, int openConnections) {
        GraphNode<D> existing = firstClass(cell);
        if (existing != null) {
            if (existing.machine != GraphNode.NO_MACHINE) {
                throw new IllegalStateException("Machine cell " + BlockPos.of(cell) + " of " + BlockPos.of(owner)
                        + " is held by " + BlockPos.of(existing.machine));
            }
            removeNode(cell);
        }
        GraphNode<D> node = new GraphNode<>(cell, data, openConnections);
        node.machine = owner;
        addNode(node);
    }

    protected void indexMachineCell(long owner, long cell) {
        long[] held = machines.get(owner);
        long[] grown = held == null ? new long[1] : Arrays.copyOf(held, held.length + 1);
        if (cell == owner && held != null) {
            // the owner's own cell stays first
            System.arraycopy(held, 0, grown, 1, held.length);
            grown[0] = cell;
        } else {
            grown[grown.length - 1] = cell;
        }
        machines.put(owner, grown);
    }

    protected void addNode(GraphNode<D> node) {
        long posKey = node.posKey;
        nodesByPos.put(posKey, node);
        nodesByChunk.computeIfAbsent(chunkOf(posKey), k -> new LongOpenHashSet()).add(posKey);

        for (Direction dir : DIRS) {
            long nbKey = offset(posKey, dir);
            GraphNode<D> nb = nodesByPos.get(nbKey);
            if (nb == null) {
                GraphSegment<D> s = segmentAt(nbKey);
                if (s != null && connectableToRun(node, dir, s)) {
                    nb = promote(s, indexOf(s, nbKey));
                }
            }
            if (nb == null) continue;
            link(node, dir.ordinal(), nb);
        }

        NodeNetwork<D> target = null;
        for (Direction dir : DIRS) {
            GraphSegment<D> s = node.segments[dir.ordinal()];
            if (s == null) continue;
            GraphNode<D> far = s.other(node);
            if (far.net == null || !canTraverse(node, dir.ordinal(), s, far)) continue;
            if (target == null) target = far.net;
            else if (far.net != target) target = unite(target, far.net);
        }
        if (target == null) {
            target = new NodeNetwork<>();
            networks.add(target);
        }
        target.nodes.add(node);
        target.cells++;
        node.net = target;
        for (Direction dir : DIRS) {
            GraphSegment<D> s = node.segments[dir.ordinal()];
            if (s != null && s.net == null) {
                s.net = target;
                target.segments.add(s);
            }
        }
        target.throughputCapDirty = true;
        topologyChanged(target);

        int edgeMask = 0;
        for (Direction dir : DIRS) {
            GraphSegment<D> s = node.segments[dir.ordinal()];
            if (s == null) {
                if (node.isOpen(dir)) edgeMask |= 1 << dir.ordinal();
            } else {
                GraphNode<D> nb = s.other(node);
                if (nb.isOpen(s.slotAt(nb))) clearEdgeBit(nb, DIRS[s.slotAt(nb)]);
            }
        }
        if (edgeMask != 0 && target.edgeFaces != null) {
            EdgeFaces ef = new EdgeFaces();
            ef.mask = edgeMask;
            node.ef = ef;
            target.edgeFaces.add(node);
            queue(target, node);
        }
        edited();

        List<GraphNode<D>> foldCandidates = new ArrayList<>(6);
        for (Direction dir : DIRS) {
            GraphSegment<D> s = node.segments[dir.ordinal()];
            if (s != null) foldCandidates.add(s.other(node));
        }
        foldAt(node);
        for (GraphNode<D> candidate : foldCandidates) foldAt(candidate);

        invalidateAround(posKey);
    }

    protected void link(GraphNode<D> a, int dirA, GraphNode<D> b) {
        GraphSegment<D> s = new GraphSegment<>(a, b, dirA, dirA ^ 1, new long[0], a.data);
        a.segments[dirA] = s;
        b.segments[dirA ^ 1] = s;
        a.degree++;
        b.degree++;
    }

    protected boolean connectableToRun(GraphNode<D> node, Direction dir, GraphSegment<D> run) {
        return node.isOpen(dir) && provider.dataCompatible(node.data, run.data)
                && provider.dataCompatible(run.data, node.data);
    }

    protected void foldAt(GraphNode<D> v) {
        if (v.foldQueued) return;
        if (v.degree != 2 || v.openConnections != OPEN_ALL || v.device || v.selfEndpoint
                || v.machine != GraphNode.NO_MACHINE) return;
        if (v.ef != null && v.ef.activeMask != 0) return;
        int d1 = -1, d2 = -1;
        for (int d = 0; d < 6; d++) {
            if (v.segments[d] == null) continue;
            if (d1 < 0) d1 = d;
            else d2 = d;
        }
        GraphSegment<D> s1 = v.segments[d1];
        GraphSegment<D> s2 = v.segments[d2];
        if (s1 == s2) return; // a pure ring keeps one anchor node
        if (!v.data.equals(s1.data) || !v.data.equals(s2.data)) return;
        if (s1.net != v.net || s2.net != v.net) return;
        GraphNode<D> farA = s1.other(v);
        GraphNode<D> farB = s2.other(v);
        if (farA == v || farB == v) return;

        GraphSegment<D> keep = s1.cellCount() >= s2.cellCount() ? s1 : s2;
        GraphSegment<D> give = keep == s1 ? s2 : s1;
        if (give.cellCount() > COMPILE_GATE) {
            submitCompile(v, d1, d2);
            return;
        }
        GraphNode<D> farGive = give.other(v);
        boolean atB = keep.endB == v;
        NodeNetwork<D> net = v.net;

        int runMaskV = (1 << d1) | (1 << d2);
        int vGroup = (v.ef == null ? 0 : v.ef.probedMask) & ~runMaskV;
        if (atB) keep.appendAtB(v.posKey, vGroup, 4 - Integer.bitCount(vGroup));
        else keep.appendAtA(v.posKey, vGroup, 4 - Integer.bitCount(vGroup));
        interiorIndex.put(v.posKey, keep);

        int n = give.cellCount();
        boolean giveForward = give.endA == v;
        long prev = v.posKey;
        for (int j = 0; j < n; j++) {
            int idx = giveForward ? j : n - 1 - j;
            long cell = give.cellAt(idx);
            long next = j == n - 1 ? farGive.posKey : give.cellAt(giveForward ? idx + 1 : idx - 1);
            int runMask = (1 << directionBetween(cell, prev)) | (1 << directionBetween(cell, next));
            int group = give.groupAt(idx) & ~runMask;
            if (atB) keep.appendAtB(cell, group, 4 - Integer.bitCount(group));
            else keep.appendAtA(cell, group, 4 - Integer.bitCount(group));
            interiorIndex.put(cell, keep);
            prev = cell;
        }

        int slotFarGive = give.slotAt(farGive);
        if (atB) {
            keep.endB = farGive;
            keep.dirB = slotFarGive;
        } else {
            keep.endA = farGive;
            keep.dirA = slotFarGive;
        }
        farGive.segments[slotFarGive] = keep;

        net.nodes.remove(v);
        retire(net, give, keep);
        topologyChanged(net);
        nodesByPos.remove(v.posKey);
        if (net.edgeFaces != null && v.ef != null) {
            net.edgeFaces.remove(v);
            if (net.activeFaces != null) net.activeFaces.remove(v);
            if (net.pendingProbe != null) net.pendingProbe.remove(v);
        }
        if (net.activeFaces != null && keep.hasUnprobed()) queue(net, keep);
        edited();
    }

    protected GraphSegment<D> resolveChain(GraphSegment<D> s, long posKey) {
        GraphSegment<D> found = resolveFrom(s, posKey, true);
        return found != null ? found : s;
    }

    /**
     * Walks the peel and forward records; a view's range can shrink mid-split, so a branch cannot be range-pruned.
     * The records are not a tree: a peel folded back into its origin forwards to a segment that still lists it.
     */
    protected @Nullable GraphSegment<D> resolveFrom(GraphSegment<D> start, long posKey, boolean offsetIndex) {
        ReferenceOpenHashSet<GraphSegment<D>> seen = new ReferenceOpenHashSet<>();
        ArrayDeque<GraphSegment<D>> stack = new ArrayDeque<>();
        stack.push(start);
        while (!stack.isEmpty()) {
            GraphSegment<D> s = stack.pop();
            if (!seen.add(s)) continue;
            if (offsetIndex ? s.offsetOf(posKey) >= 0 : rangeContains(s, posKey)) return s;
            if (s.forwardTo != null) stack.push(s.forwardTo);
            ArrayDeque<GraphSegment<D>> peels = new ArrayDeque<>();
            for (GraphSegment<D> peel = s.pendingPeel; peel != null; peel = peel.peelNext) peels.push(peel);
            while (!peels.isEmpty()) stack.push(peels.pop());
        }
        return null;
    }

    protected @Nullable GraphSegment<D> segmentAt(long posKey) {
        GraphSegment<D> s = interiorIndex.get(posKey);
        if (s == null) return null;
        if (s.pendingPeel == null && s.forwardTo == null) return s;
        GraphSegment<D> resolved = resolveChain(s, posKey);
        if (resolved != s) interiorIndex.put(posKey, resolved);
        return resolved;
    }

    /**
     * segmentAt minus the compression put and lazy offset-map builds - the pure-query paths reachable off-thread.
     */
    protected @Nullable GraphSegment<D> segmentAtNoWrite(long posKey) {
        GraphSegment<D> s = interiorIndex.get(posKey);
        if (s == null) return null;
        if (s.pendingPeel == null && s.forwardTo == null) return s;
        GraphSegment<D> found = resolveFrom(s, posKey, false);
        return found != null ? found : s;
    }

    /**
     * Junctionize the interior cell at offset: an end cell is O(1); a mid cell keeps the larger side and defers the smaller side's re-point behind a peel record.
     */
    protected GraphNode<D> promote(GraphSegment<D> s, int offset) {
        NodeNetwork<D> net = s.net;
        int len = s.cellCount();
        long posKey = s.cellAt(offset);
        int dirToA = directionBetween(posKey, offset == 0 ? s.endA.posKey : s.cellAt(offset - 1));
        int dirToB = directionBetween(posKey, offset == len - 1 ? s.endB.posKey : s.cellAt(offset + 1));

        GraphNode<D> v = new GraphNode<>(posKey, s.data, OPEN_ALL);
        v.degree = 2;
        v.net = net;

        int group = s.groupAt(offset); // read before a range edit vacates the slot

        GraphSegment<D> minted;
        if (offset == 0) {
            GraphNode<D> oldEnd = s.endA;
            int oldDir = s.dirA;
            s.shrinkAtA(dirToA, dirToB);
            s.endA = v;
            s.dirA = dirToB;
            v.segments[dirToB] = s;
            minted = new GraphSegment<>(oldEnd, v, oldDir, dirToA, EMPTY_INTERIOR, s.data);
            oldEnd.segments[oldDir] = minted;
            v.segments[dirToA] = minted;
        } else if (offset == len - 1) {
            GraphNode<D> oldEnd = s.endB;
            int oldDir = s.dirB;
            s.shrinkAtB(dirToA, dirToB);
            s.endB = v;
            s.dirB = dirToA;
            v.segments[dirToA] = s;
            minted = new GraphSegment<>(v, oldEnd, dirToB, oldDir, EMPTY_INTERIOR, s.data);
            oldEnd.segments[oldDir] = minted;
            v.segments[dirToB] = minted;
        } else {
            int absSplit = s.from + offset;
            int inherited = s.unprobedSideFaces;
            if (len - offset - 1 >= offset) {
                GraphNode<D> oldEnd = s.endA;
                int oldDir = s.dirA;
                minted = GraphSegment.sharedView(oldEnd, v, oldDir, dirToA, s,
                        s.from, absSplit, s.ownedFrom, absSplit + 1, inherited);
                s.narrowTo(absSplit + 1, s.to, absSplit + 1, s.ownedTo);
                s.endA = v;
                s.dirA = dirToB;
                v.segments[dirToB] = s;
                oldEnd.segments[oldDir] = minted;
                v.segments[dirToA] = minted;
            } else {
                GraphNode<D> oldEnd = s.endB;
                int oldDir = s.dirB;
                minted = GraphSegment.sharedView(v, oldEnd, dirToB, oldDir, s,
                        absSplit + 1, s.to, absSplit, s.ownedTo, inherited);
                s.narrowTo(s.from, absSplit, s.ownedFrom, absSplit);
                s.endB = v;
                s.dirB = dirToA;
                v.segments[dirToA] = s;
                oldEnd.segments[oldDir] = minted;
                v.segments[dirToB] = minted;
            }
            minted.peelNext = s.pendingPeel;
            s.pendingPeel = minted;
            minted.peelOrigin = s;
        }
        minted.net = net;
        net.segments.add(minted);
        net.nodes.add(v);
        topologyChanged(net);
        nodesByPos.put(posKey, v);
        interiorIndex.remove(posKey);

        if (net.edgeFaces != null) {
            int runBits = (1 << dirToA) | (1 << dirToB);
            int mask = OPEN_ALL & ~runBits;
            EdgeFaces ef = new EdgeFaces();
            ef.mask = mask;
            ef.probedMask = group & ~runBits;
            v.ef = ef;
            net.edgeFaces.add(v);
            if (ef.probedMask != mask) queue(net, v);
            if (s.hasUnprobed()) queue(net, s);
            if (minted.hasUnprobed()) queue(net, minted);
        }
        edited();
        return v;
    }

    public void removeNode(long posKey) {
        if (NetInbox.deferring()) {
            deferEdit(() -> removeNode(posKey));
            return;
        }
        GraphNode<D> node = nodesByPos.get(posKey);
        if (node == null) {
            GraphSegment<D> s = segmentAt(posKey);
            if (s != null) {
                removeNode(promote(s, indexOf(s, posKey)).posKey);
            }
            return;
        }
        nodesByPos.remove(posKey);
        removeFromChunkIndex(posKey);
        NodeNetwork<D> net = node.net;
        node.net = null;
        edited();
        if (node.hasRemoteLinks()) {
            for (LongIterator it = node.remoteLinks.iterator(); it.hasNext(); ) {
                GraphNode<D> peer = nodesByPos.get(it.nextLong());
                if (peer != null && peer.remoteLinks != null) peer.remoteLinks.remove(posKey);
            }
        }
        List<Object> seeds = new ArrayList<>(6);
        List<GraphNode<D>> survivors = new ArrayList<>(6);
        for (Direction dir : DIRS) {
            GraphSegment<D> s = node.segments[dir.ordinal()];
            if (s == null) continue;
            boolean live = node.isOpen(dir) && provider.dataCompatible(node.data, s.data)
                    && provider.dataCompatible(s.data, node.data);
            GraphNode<D> survivor = rehomeOnRemoval(s, node);
            if (live && survivor.net == net) seeds.add(survivor);
            survivors.add(survivor);
        }
        if (net != null) {
            net.nodes.remove(node);
            net.cells--;
            net.throughputCapDirty = true;
            topologyChanged(net);
            if (net.edgeFaces != null) net.edgeFaces.remove(node);
            if (net.activeFaces != null) net.activeFaces.remove(node);
            if (net.pendingProbe != null) net.pendingProbe.remove(node);
            if (net.nodes.isEmpty()) {
                networks.remove(net);
            } else {
                if (node.hasRemoteLinks()) {
                    for (LongIterator it = node.remoteLinks.iterator(); it.hasNext(); ) {
                        GraphNode<D> peer = nodesByPos.get(it.nextLong());
                        if (peer == null || peer.net != net || seeds.contains(peer)) continue;
                        if (remoteCompatible(node, peer)) seeds.add(peer);
                    }
                }
                if (seeds.size() >= 2) splitNet(net, seeds);
            }
        }
        for (GraphNode<D> survivor : survivors) {
            Direction holeFace = DIRS[directionBetween(survivor.posKey, posKey)];
            if (survivor.isOpen(holeFace)) setEdgeBit(survivor, holeFace);
        }
        invalidateAround(posKey);
    }

    /**
     * Detach s from the removed node, give its far side a run end; returns the cell now terminating this side.
     */
    protected GraphNode<D> rehomeOnRemoval(GraphSegment<D> s, GraphNode<D> removed) {
        NodeNetwork<D> net = s.net;
        GraphNode<D> far = s.other(removed);
        if (s.cellCount() == 0) {
            retire(net, s, null);
            far.segments[s.slotAt(far)] = null;
            far.degree--;
            removed.segments[s.slotAt(removed)] = null;
            return far;
        }
        // captured before promote re-seats the endpoint
        int slotOnRemoved = s.slotAt(removed);
        GraphNode<D> leaf = promote(s, s.endA == removed ? 0 : s.cellCount() - 1);
        GraphSegment<D> stub = removed.segments[slotOnRemoved];
        removed.segments[slotOnRemoved] = null;
        retire(net, stub, null);
        leaf.segments[stub.slotAt(leaf)] = null;
        leaf.degree--;
        return leaf;
    }

    protected void removeFromChunkIndex(long posKey) {
        LongOpenHashSet inChunk = nodesByChunk.get(chunkOf(posKey));
        if (inChunk != null && inChunk.remove(posKey) && inChunk.isEmpty()) nodesByChunk.remove(chunkOf(posKey));
    }

    protected void setEdgeBit(GraphNode<D> node, Direction face) {
        NodeNetwork<D> net = node.net;
        if (net == null || net.edgeFaces == null) return;
        EdgeFaces ef = node.ef;
        if (ef == null) {
            node.ef = ef = new EdgeFaces();
            net.edgeFaces.add(node);
        }
        ef.mask |= 1 << face.ordinal();
        markUnprobed(net, node, ef, face.ordinal());
    }

    protected void clearEdgeBit(GraphNode<D> node, Direction face) {
        NodeNetwork<D> net = node.net;
        if (net == null || net.edgeFaces == null) return;
        EdgeFaces ef = node.ef;
        if (ef == null) return;
        int o = face.ordinal();
        ef.mask &= ~(1 << o);
        ef.attachments[o] = null;
        ef.probedMask &= ~(1 << o);
        ef.activeMask &= ~(1 << o);
        if (ef.activeMask == 0 && net.activeFaces != null) net.activeFaces.remove(node);
        if (ef.mask == 0) {
            net.edgeFaces.remove(node);
            node.ef = null;
        }
    }

    /**
     * A gather found NOTHING behind a face recorded PRESENT - re-open it; clears probedMask only, never activeMask.
     */
    public void markFaceStale(NodeNetwork<D> net, GraphNode<D> node, EdgeFaces ef, int faceIndex) {
        markUnprobed(net, node, ef, faceIndex);
    }

    /**
     * Queue one face for re-probing. The ONLY way a cleared {@code activeMask} bit can ever come back.
     */
    protected void markUnprobed(NodeNetwork<D> net, GraphNode<D> node, EdgeFaces ef, int faceIndex) {
        ef.probedMask &= ~(1 << faceIndex);
        queue(net, node);
    }

    public void invalidateAround(long posKey) {
        if (NetInbox.deferring()) {
            NetInbox.defer(() -> invalidateAround(posKey));
            return;
        }
        if (nodesByPos.isEmpty() && interiorIndex.isEmpty()) return;
        for (Direction dir : DIRS) {
            long nbKey = offset(posKey, dir);
            GraphNode<D> node = nodesByPos.get(nbKey);
            if (node == null) {
                GraphSegment<D> s = segmentAt(nbKey);
                if (s != null) {
                    int idx = indexOf(s, nbKey);
                    s.clearProbed(idx, dir.getOpposite().ordinal());
                    if (s.net != null) queue(s.net, s);
                }
                continue;
            }
            Direction face = dir.getOpposite();
            if (!node.isOpen(face)) continue;
            NodeNetwork<D> net = node.net;
            EdgeFaces ef = node.ef;
            if (net == null || net.edgeFaces == null || ef == null) continue;
            if ((ef.mask & (1 << face.ordinal())) == 0) continue;
            markUnprobed(net, node, ef, face.ordinal());
        }
    }

    public void invalidateNode(long posKey) {
        if (NetInbox.deferring()) {
            NetInbox.defer(() -> invalidateNode(posKey));
            return;
        }
        if (nodesByPos.isEmpty() && interiorIndex.isEmpty()) return;
        GraphNode<D> node = nodesByPos.get(posKey);
        if (node == null) {
            GraphSegment<D> s = segmentAt(posKey);
            if (s != null && s.net != null) {
                int idx = indexOf(s, posKey);
                for (int f = 0; f < 6; f++) s.clearProbed(idx, f);
                queue(s.net, s);
            }
            return;
        }
        if (node.net == null || node.net.edgeFaces == null || node.ef == null) return;
        node.ef.probedMask = 0;
        queue(node.net, node);
    }

    public boolean hasOpenFaceTowards(long posKey) {
        if (nodesByPos.isEmpty() && interiorIndex.isEmpty()) return false;
        for (Direction dir : DIRS) {
            long nbKey = offset(posKey, dir);
            GraphNode<D> node = nodesByPos.get(nbKey);
            if (node == null) {
                if (interiorIndex.containsKey(nbKey)) return true;
                continue;
            }
            Direction face = dir.getOpposite();
            if (!node.isOpen(face)) continue;
            NodeNetwork<D> net = node.net;
            EdgeFaces ef = node.ef;
            if (net == null || net.edgeFaces == null || ef == null) continue;
            if ((ef.mask & (1 << face.ordinal())) != 0) return true;
        }
        return false;
    }

    /**
     * Re-queue every cell in a chunk that just became readable - the drain drops non-resident cells.
     */
    public void queueNodesIn(long chunkKey) {
        if (NetInbox.deferring()) {
            NetInbox.defer(() -> queueNodesIn(chunkKey));
            return;
        }
        LongOpenHashSet inChunk = nodesByChunk.get(chunkKey);
        if (inChunk == null) return;
        for (LongIterator it = inChunk.iterator(); it.hasNext(); ) {
            long posKey = it.nextLong();
            GraphNode<D> node = nodesByPos.get(posKey);
            if (node != null) {
                if (node.net != null) queue(node.net, node);
                continue;
            }
            GraphSegment<D> s = segmentAt(posKey);
            if (s != null && s.net != null) queue(s.net, s);
        }
    }

    /**
     * Evaluate every queued face and fold the verdicts into activeMask; split from the gather because the distributor owns the capability vocabulary.
     */
    public ReferenceOpenHashSet<GraphNode<D>> drainProbes(NodeNetwork<D> net, ServerLevel level, FaceProbe<D> probe) {
        ReferenceOpenHashSet<GraphNode<D>> active = activeFaces(net);
        drainNodeProbes(net, level, probe, active);
        drainSegmentProbes(net, level, probe);
        return active;
    }

    protected void drainNodeProbes(NodeNetwork<D> net, ServerLevel level, FaceProbe<D> probe,
                                 ReferenceOpenHashSet<GraphNode<D>> active) {
        ReferenceOpenHashSet<GraphNode<D>> pending = net.pendingProbe;
        if (pending == null || pending.isEmpty()) return;
        net.pendingProbe = null;
        for (GraphNode<D> node : pending) {
            EdgeFaces ef = node.ef;
            if (ef == null || node.net != net) continue;
            if (!resident(level, node.posKey)) continue; // DROPPED - queueNodesIn re-asks on load
            int todo = ef.mask & ~ef.probedMask;
            int resolved = 0;
            boolean repoll = false;
            for (int f = 0; f <= EdgeFaces.SELF; f++) {
                int bit = 1 << f;
                if ((todo & bit) == 0) continue;
                probeBlocker = NO_BLOCKER;
                Probe verdict = probe.present(level, this, node.posKey, ef, f);
                if (verdict == Probe.UNKNOWN) {
                    long blocker = probeBlocker;
                    if (blocker != NO_BLOCKER && blocker != BLOCKER_UNKNOWN) park(node, blocker);
                    else repoll = true;
                    continue;
                }
                resolved |= bit;
                if (verdict == Probe.PRESENT) ef.activeMask |= bit;
                else ef.activeMask &= ~bit;
            }
            probeBlocker = NO_BLOCKER;
            ef.probedMask |= resolved;
            if (repoll) queue(net, node);
            if (ef.activeMask != 0) active.add(node);
            else active.remove(node);
        }
    }

    protected void drainSegmentProbes(NodeNetwork<D> net, ServerLevel level, FaceProbe<D> probe) {
        ReferenceOpenHashSet<GraphSegment<D>> pending = net.pendingSegments;
        if (pending == null || pending.isEmpty()) return;
        net.pendingSegments = null;
        for (GraphSegment<D> seg : pending) {
            if (seg.net != net) continue;
            boolean repoll = false;
            boolean walked = true;
            int leftUnprobed = 0;
            int junctionizeAt = -1;
            int n = seg.cellCount();
            for (int i = 0; i < n && junctionizeAt < 0; i++) {
                long cell = seg.cellAt(i);
                if (!resident(level, cell)) { // DROPPED - queueNodesIn re-asks on load
                    walked = false;
                    continue;
                }
                int runDirA = directionBetween(cell, i == 0 ? seg.endA.posKey : seg.cellAt(i - 1));
                int runDirB = directionBetween(cell, i == n - 1 ? seg.endB.posKey : seg.cellAt(i + 1));
                for (int f = 0; f < 6; f++) {
                    if (f == runDirA || f == runDirB) continue;
                    if (seg.probed(i, f)) continue;
                    probeBlocker = NO_BLOCKER;
                    Probe verdict = probe.present(level, this, cell, null, f);
                    if (verdict == Probe.UNKNOWN) {
                        long blocker = probeBlocker;
                        if (blocker != NO_BLOCKER && blocker != BLOCKER_UNKNOWN) parkSegment(seg, blocker);
                        else repoll = true;
                        leftUnprobed++;
                        continue;
                    }
                    if (verdict == Probe.PRESENT) {
                        junctionizeAt = i;
                        break;
                    }
                    seg.markProbed(i, f);
                }
            }
            probeBlocker = NO_BLOCKER;
            if (junctionizeAt >= 0) {
                GraphNode<D> v = promote(seg, junctionizeAt);
                if (v.net != null && v.net.edgeFaces != null) {
                    v.ef.probedMask = 0;
                    queue(v.net, v);
                }
            } else {
                if (walked) seg.rebaseUnprobed(leftUnprobed);
                if (repoll) {
                    queue(net, seg);
                }
            }
        }
    }

    /**
     * The faces a probe found an endpoint at - what the gather iterates; deriving queues every face for one full pass.
     */
    public ReferenceOpenHashSet<GraphNode<D>> activeFaces(NodeNetwork<D> net) {
        ReferenceOpenHashSet<GraphNode<D>> active = net.activeFaces;
        if (active != null) return active;
        ReferenceOpenHashSet<GraphNode<D>> edges = edgeFaces(net);
        active = net.activeFaces = new ReferenceOpenHashSet<>();
        ReferenceOpenHashSet<GraphNode<D>> pending = net.pendingProbe = new ReferenceOpenHashSet<>();
        for (GraphNode<D> node : edges) {
            node.ef.probedMask = 0;
            pending.add(node);
        }
        net.pendingSegments = new ReferenceOpenHashSet<>(net.segments);
        return active;
    }

    /**
     * The net's edge-face register - every first-class open face onto a node-less position; run interiors live in the segments' bitsets.
     */
    public ReferenceOpenHashSet<GraphNode<D>> edgeFaces(NodeNetwork<D> net) {
        ReferenceOpenHashSet<GraphNode<D>> set = net.edgeFaces;
        if (set != null) return set;
        set = new ReferenceOpenHashSet<>();
        for (GraphNode<D> node : net.nodes) {
            int mask = node.selfEndpoint ? 1 << EdgeFaces.SELF : 0;
            for (Direction dir : DIRS) {
                if (node.isOpen(dir) && node.segments[dir.ordinal()] == null) mask |= 1 << dir.ordinal();
            }
            if (mask == 0) {
                node.ef = null;
                continue;
            }
            EdgeFaces ef = new EdgeFaces();
            ef.mask = mask;
            node.ef = ef;
            set.add(node);
        }
        net.edgeFaces = set;
        return set;
    }

    /**
     * Flip a node's transient endpoint-at-self flag and mirror it into the live edge register.
     */
    public void setSelfEndpoint(long posKey, boolean on) {
        if (NetInbox.deferring()) {
            NetInbox.defer(() -> setSelfEndpoint(posKey, on));
            return;
        }
        GraphNode<D> node = nodesByPos.get(posKey);
        if (node == null) {
            GraphSegment<D> s = segmentAt(posKey);
            if (s != null) node = promote(s, indexOf(s, posKey));
            if (node == null) return;
        }
        if (node.selfEndpoint == on) return;
        node.selfEndpoint = on;
        NodeNetwork<D> net = node.net;
        if (net == null || net.edgeFaces == null) return;
        EdgeFaces ef = node.ef;
        if (on) {
            if (ef == null) {
                node.ef = ef = new EdgeFaces();
                net.edgeFaces.add(node);
            }
            ef.mask |= 1 << EdgeFaces.SELF;
            markUnprobed(net, node, ef, EdgeFaces.SELF);
        } else if (ef != null) {
            ef.mask &= ~(1 << EdgeFaces.SELF);
            ef.attachments[EdgeFaces.SELF] = null;
            ef.probedMask &= ~(1 << EdgeFaces.SELF);
            ef.activeMask &= ~(1 << EdgeFaces.SELF);
            if (ef.activeMask == 0 && net.activeFaces != null) net.activeFaces.remove(node);
            if (ef.mask == 0) {
                net.edgeFaces.remove(node);
                node.ef = null;
            }
        }
    }

    /**
     * Change which faces a node exposes IN PLACE, never via remove+re-add: a toggle on a folded cell junctionizes first, and opening can only merge, so it never reaches the split path.
     */
    public void updateConnections(long posKey, int newMask) {
        if (NetInbox.deferring()) {
            deferEdit(() -> updateConnections(posKey, newMask));
            return;
        }
        GraphNode<D> node = nodesByPos.get(posKey);
        if (node == null) {
            GraphSegment<D> s = segmentAt(posKey);
            if (s == null) return;
            node = promote(s, indexOf(s, posKey));
        }
        if (node.openConnections == newMask) return;
        node.device = true;
        int old = node.openConnections;
        int opened = newMask & ~old;
        int closed = old & ~newMask;
        node.openConnections = newMask;
        edited();

        NodeNetwork<D> net = node.net;
        if (net == null) return;

        for (Direction dir : DIRS) {
            int o = dir.ordinal();
            if ((opened & (1 << o)) == 0 || node.segments[o] != null) continue;
            long nbKey = offset(posKey, dir);
            GraphNode<D> nb = nodesByPos.get(nbKey);
            if (nb == null) {
                GraphSegment<D> s = segmentAt(nbKey);
                if (s != null && connectableToRun(node, dir, s)) nb = promote(s, indexOf(s, nbKey));
            }
            if (nb == null) continue;
            link(node, o, nb);
            GraphSegment<D> fresh = node.segments[o];
            fresh.net = net;
            net.segments.add(fresh);
            topologyChanged(net);
            Direction back = DIRS[o ^ 1];
            if (nb.isOpen(back)) clearEdgeBit(nb, back);
        }

        for (Direction dir : DIRS) {
            int bit = 1 << dir.ordinal();
            if (((opened | closed) & bit) == 0) continue;
            if (node.segments[dir.ordinal()] != null) continue;
            if ((opened & bit) != 0) setEdgeBit(node, dir);
            else clearEdgeBit(node, dir);
        }

        for (Direction dir : DIRS) {
            if ((opened & (1 << dir.ordinal())) == 0) continue;
            GraphSegment<D> s = node.segments[dir.ordinal()];
            if (s == null) continue;
            if (s.net != net && provider.dataCompatible(node.data, s.data)
                    && provider.dataCompatible(s.data, node.data)) net = unite(net, s.net);
            GraphNode<D> far = s.other(node);
            if (far.net != net && far.isOpen(s.slotAt(far)) && provider.dataCompatible(s.data, far.data)
                    && provider.dataCompatible(far.data, s.data)) net = unite(net, far.net);
        }

        if (closed != 0) {
            List<Object> seeds = new ArrayList<>(7);
            seeds.add(node);
            for (Direction dir : DIRS) {
                GraphSegment<D> s = node.segments[dir.ordinal()];
                if (s == null || s.net != net) continue;
                seeds.add(s);
                GraphNode<D> far = s.other(node);
                if (far.net == net) seeds.add(far);
            }
            if (seeds.size() >= 2) splitNet(net, seeds);
        }
    }

    public void replaceNodeData(long posKey, D data) {
        if (NetInbox.deferring()) {
            deferEdit(() -> replaceNodeData(posKey, data));
            return;
        }
        // A folded interior cell must be retyped too: answering only for first-class nodes left a duct typed
        // in the middle of a straight run carrying its old fluid in the graph, which cut the run in two.
        // Compare before promoting, so an unchanged cell (every duct on chunk load) never unfolds its segment.
        D current = dataAt(posKey);
        if (current == null || current.equals(data)) return;
        GraphNode<D> node = firstClass(posKey);
        if (node == null) return;
        replaceNode(posKey, data, node.openConnections);
    }

    protected void replaceNode(long posKey, D data, int mask) {
        GraphNode<D> node = nodesByPos.get(posKey);
        long[] links = node.hasRemoteLinks() ? node.remoteLinks.toLongArray() : null;
        boolean device = node.device;
        long machine = node.machine;
        removeNode(posKey);
        GraphNode<D> replacement = new GraphNode<>(posKey, data, mask);
        replacement.device = device;
        replacement.machine = machine;
        addNode(replacement);
        if (machine == posKey) setSelfEndpoint(posKey, true);
        if (links != null) for (long peer : links) addRemoteLink(posKey, peer);
    }

    /**
     * The net's throughput cap: min member rate, Long.MAX_VALUE when untiered (as in 1.7); re-derived after any membership/data edit.
     */
    public long throughputCap(NodeNetwork<D> net) {
        if (!provider.hasTieredRates()) return Long.MAX_VALUE;
        if (net.throughputCapDirty) {
            long cap = Long.MAX_VALUE;
            for (GraphNode<D> node : net.nodes) cap = Math.min(cap, provider.rateOf(node.data));
            for (GraphSegment<D> s : net.segments) cap = Math.min(cap, provider.rateOf(s.data));
            net.throughputCap = cap;
            net.throughputCapDirty = false;
        }
        return net.throughputCap;
    }

    /**
     * Link two non-adjacent nodes (1.7 pipe anchors). Mutual; unites their nets when data-compatible.
     */
    public void addRemoteLink(long a, long b) {
        if (NetInbox.deferring()) {
            deferEdit(() -> addRemoteLink(a, b));
            return;
        }
        GraphNode<D> na = firstClass(a);
        GraphNode<D> nb = firstClass(b);
        if (na == null || nb == null || a == b) return;
        if (na.remoteLinks == null) na.remoteLinks = new LongOpenHashSet(2);
        if (nb.remoteLinks == null) nb.remoteLinks = new LongOpenHashSet(2);
        na.remoteLinks.add(b);
        nb.remoteLinks.add(a);
        edited();
        if (!remoteCompatible(na, nb)) return;
        if (na.net != null && nb.net != null && na.net != nb.net) unite(na.net, nb.net);
    }

    public void removeRemoteLink(long a, long b) {
        if (NetInbox.deferring()) {
            deferEdit(() -> removeRemoteLink(a, b));
            return;
        }
        GraphNode<D> na = nodesByPos.get(a);
        GraphNode<D> nb = nodesByPos.get(b);
        if (na != null && na.remoteLinks != null) na.remoteLinks.remove(b);
        if (nb != null && nb.remoteLinks != null) nb.remoteLinks.remove(a);
        edited();
        if (na == null || nb == null || na.net == null || na.net != nb.net) return;
        List<Object> seeds = new ArrayList<>(2);
        seeds.add(na);
        seeds.add(nb);
        splitNet(na.net, seeds);
    }

    /**
     * Fold every foldable cell into its run: the batch repair for paths that churn first-class cells.
     */
    public void compact() {
        if (NetInbox.deferring()) {
            NetInbox.defer(() -> compact());
            return;
        }
        for (GraphNode<D> node : new ArrayList<>(nodesByPos.values())) foldAt(node);
    }

    /**
     * Junctionize-on-demand: remote links, retypes and self-endpoints only exist on first-class cells.
     */
    public GraphNode<D> firstClass(long posKey) {
        GraphNode<D> node = nodesByPos.get(posKey);
        if (node != null) return node;
        GraphSegment<D> s = segmentAt(posKey);
        return s == null ? null : promote(s, indexOf(s, posKey));
    }

    /**
     * Can the cell at posKey take a connection on {@code side}? Asked by a NEIGHBOUR, so it must answer for an
     * INTERIOR cell too and must not promote one: {@link #foldAt} collapses a cell into a segment only while
     * its mask is OPEN_ALL, so an interior cell is open on every face by that gate. Ask {@link #containsCell}
     * first - a cell the graph does not hold answers false here for the same reason a closed face does.
     */
    public boolean isOpenAt(long posKey, Direction side) {
        GraphNode<D> node = nodesByPos.get(posKey);
        if (node != null) return (node.openConnections & (1 << side.ordinal())) != 0;
        return interiorIndex.containsKey(posKey);
    }

    public @Nullable D dataAt(long posKey) {
        GraphNode<D> node = nodesByPos.get(posKey);
        if (node != null) return node.data;
        GraphSegment<D> s = interiorIndex.get(posKey);
        return s == null ? null : s.data;
    }

    public void rebuildAllNetworks() {
        if (NetInbox.deferring()) {
            NetInbox.defer(() -> rebuildAllNetworks());
            return;
        }
        rebuildNetworks();
    }

    protected void rebuildNetworks() {
        version++;
        networks.clear();
        for (GraphNode<D> node : nodesByPos.values()) node.net = null;
        for (GraphSegment<D> s : allSegments()) s.net = null;
        for (GraphNode<D> start : nodesByPos.values()) {
            if (start.net != null) continue;
            NodeNetwork<D> net = new NodeNetwork<>();
            networks.add(net);
            ArrayDeque<GraphNode<D>> queue = new ArrayDeque<>();
            queue.add(start);
            start.net = net;
            net.nodes.add(start);
            net.cells++;
            while (!queue.isEmpty()) {
                GraphNode<D> cur = queue.poll();
                for (Direction dir : DIRS) {
                    if (!cur.isOpen(dir)) continue;
                    GraphSegment<D> s = cur.segments[dir.ordinal()];
                    if (s == null || s.net != null) continue;
                    if (!provider.dataCompatible(cur.data, s.data) || !provider.dataCompatible(s.data, cur.data)) {
                        continue;
                    }
                    // claimed on entry regardless of the far end
                    s.net = net;
                    net.segments.add(s);
                    net.cells += s.cellCount();
                    GraphNode<D> far = s.other(cur);
                    if (far.net != null || !far.isOpen(s.slotAt(far))
                            || !provider.dataCompatible(s.data, far.data)
                            || !provider.dataCompatible(far.data, s.data)) continue;
                    far.net = net;
                    net.nodes.add(far);
                    net.cells++;
                    queue.add(far);
                }
                if (cur.hasRemoteLinks()) {
                    for (LongIterator lit = cur.remoteLinks.iterator(); lit.hasNext(); ) {
                        GraphNode<D> peer = nodesByPos.get(lit.nextLong());
                        if (peer == null || peer.net != null || !remoteCompatible(cur, peer)) continue;
                        peer.net = net;
                        net.nodes.add(peer);
                        net.cells++;
                        queue.add(peer);
                    }
                }
            }
        }
        for (GraphSegment<D> s : allSegments()) {
            if (s.net != null) continue;
            NodeNetwork<D> net = new NodeNetwork<>();
            networks.add(net);
            s.net = net;
            net.segments.add(s);
            net.cells += s.cellCount();
        }
    }

    protected List<GraphSegment<D>> allSegments() {
        ReferenceOpenHashSet<GraphSegment<D>> seen = new ReferenceOpenHashSet<>();
        for (GraphSegment<D> s : interiorIndex.values()) {
            if (s.net != null) seen.add(s);
        }
        for (GraphNode<D> node : nodesByPos.values()) {
            for (Direction dir : DIRS) {
                GraphSegment<D> s = node.segments[dir.ordinal()];
                if (s != null) seen.add(s);
            }
        }
        return new ArrayList<>(seen);
    }

    protected NodeNetwork<D> unite(NodeNetwork<D> a, NodeNetwork<D> b) {
        if (a == b) return a;
        NodeNetwork<D> keep = a.nodes.size() + a.segments.size() >= b.nodes.size() + b.segments.size() ? a : b;
        NodeNetwork<D> drain = (keep == a) ? b : a;
        provider.onNetsMerged(keep, drain);
        keep.throughputCapDirty = true;
        topologyChanged(keep);
        for (GraphNode<D> p : drain.nodes) {
            keep.nodes.add(p);
            p.net = keep;
        }
        for (GraphSegment<D> s : drain.segments) {
            keep.segments.add(s);
            s.net = keep;
        }
        keep.cells += drain.cells;
        if (keep.edgeFaces != null) {
            if (drain.edgeFaces == null) edgeFaces(drain);
            keep.edgeFaces.addAll(drain.edgeFaces);
            mergeProbeState(keep, drain);
        }
        drain.nodes.clear();
        drain.segments.clear();
        drain.cells = 0;
        networks.remove(drain);
        return keep;
    }

    protected void mergeProbeState(NodeNetwork<D> keep, NodeNetwork<D> drain) {
        if (keep.activeFaces == null) return;
        if (drain.activeFaces != null) {
            keep.activeFaces.addAll(drain.activeFaces);
            if (drain.pendingProbe != null && !drain.pendingProbe.isEmpty()) {
                if (keep.pendingProbe == null) keep.pendingProbe = new ReferenceOpenHashSet<>();
                keep.pendingProbe.addAll(drain.pendingProbe);
            }
            if (drain.pendingSegments != null && !drain.pendingSegments.isEmpty()) {
                if (keep.pendingSegments == null) keep.pendingSegments = new ReferenceOpenHashSet<>();
                keep.pendingSegments.addAll(drain.pendingSegments);
            }
            return;
        }
        for (GraphNode<D> node : drain.edgeFaces) {
            node.ef.probedMask = 0;
            node.ef.activeMask = 0;
            queue(keep, node);
        }
        for (GraphSegment<D> s : drain.segments) {
            if (s.hasUnprobed()) queue(keep, s);
        }
    }

    protected void splitNet(NodeNetwork<D> net, List<Object> seeds) {
        net.throughputCapDirty = true;
        topologyChanged(net);
        int k = seeds.size();
        int[] parent = new int[k];
        @SuppressWarnings("unchecked")
        ArrayDeque<Object>[] queues = new ArrayDeque[k];
        @SuppressWarnings("unchecked")
        List<Object>[] comps = new List[k];
        int gen = ++floodGeneration;
        int open = 0;
        for (int i = 0; i < k; i++) {
            parent[i] = i;
            Object seed = seeds.get(i);
            if (floodStampOf(seed) == gen) {
                parent[i] = findRoot(parent, floodOwnerOf(seed));
                continue;
            }
            setFlood(seed, gen, i);
            queues[i] = new ArrayDeque<>();
            queues[i].add(seed);
            comps[i] = new ArrayList<>();
            comps[i].add(seed);
            open++;
        }
        while (open > 1) {
            for (int i = 0; i < k && open > 1; i++) {
                if (parent[i] != i || queues[i] == null) continue;
                ArrayDeque<Object> queue = queues[i];
                if (queue.isEmpty()) {
                    peel(net, comps[i]);
                    queues[i] = null;
                    comps[i] = null;
                    open--;
                    continue;
                }
                Object cur = queue.poll();
                if (cur instanceof GraphSegment<?> seg) {
                    open -= continueFromSeedSegment(net, (GraphSegment<D>) seg, i, parent, queues, comps, gen);
                } else {
                    open -= expandNode(net, (GraphNode<D>) cur, i, parent, queues, comps, gen);
                }
            }
        }
    }

    protected int continueFromSeedSegment(NodeNetwork<D> net, GraphSegment<D> seg, int i, int[] parent,
                                        ArrayDeque<Object>[] queues, List<Object>[] comps, int gen) {
        int merges = 0;
        int ri = findRoot(parent, i);
        for (GraphNode<D> end : new GraphNode[]{seg.endA, seg.endB}) {
            if (end.net != net || !end.isOpen(seg.slotAt(end))) continue;
            if (!provider.dataCompatible(seg.data, end.data) || !provider.dataCompatible(end.data, seg.data)) {
                continue;
            }
            merges += claimNode(net, end, ri, parent, queues, comps, gen);
        }
        return merges;
    }

    protected int expandNode(NodeNetwork<D> net, GraphNode<D> cur, int i, int[] parent,
                           ArrayDeque<Object>[] queues, List<Object>[] comps, int gen) {
        int merges = 0;
        for (Direction dir : DIRS) {
            GraphSegment<D> s = cur.segments[dir.ordinal()];
            if (s == null || !cur.isOpen(dir)) continue;
            if (s.net != net) continue;
            if (!provider.dataCompatible(cur.data, s.data) || !provider.dataCompatible(s.data, cur.data)) {
                continue;
            }
            if (s.floodStamp == gen) {
                int rj = findRoot(parent, s.floodOwner);
                int ri = findRoot(parent, i);
                if (rj != ri) {
                    mergeFloods(ri, rj, parent, queues, comps);
                    merges++;
                }
                continue;
            }
            int ri = findRoot(parent, i);
            s.floodStamp = gen;
            s.floodOwner = ri;
            comps[ri].add(s);
            GraphNode<D> far = s.other(cur);
            if (far.net != net) continue;
            if (far.isOpen(s.slotAt(far)) && provider.dataCompatible(s.data, far.data)
                    && provider.dataCompatible(far.data, s.data)) {
                merges += claimNode(net, far, ri, parent, queues, comps, gen);
            }
        }
        if (cur.hasRemoteLinks()) {
            for (LongIterator lit = cur.remoteLinks.iterator(); lit.hasNext(); ) {
                GraphNode<D> peer = nodesByPos.get(lit.nextLong());
                if (peer == null || peer.net != net || !remoteCompatible(cur, peer)) continue;
                merges += claimNode(net, peer, i, parent, queues, comps, gen);
            }
        }
        return merges;
    }

    protected int claimNode(NodeNetwork<D> net, GraphNode<D> nb, int i, int[] parent,
                          ArrayDeque<Object>[] queues, List<Object>[] comps, int gen) {
        int ri = findRoot(parent, i);
        if (nb.floodStamp != gen) {
            nb.floodStamp = gen;
            nb.floodOwner = ri;
            queues[ri].add(nb);
            comps[ri].add(nb);
            return 0;
        }
        int rj = findRoot(parent, nb.floodOwner);
        if (rj == ri) return 0;
        mergeFloods(ri, rj, parent, queues, comps);
        return 1;
    }

    protected void peel(NodeNetwork<D> net, List<Object> comp) {
        NodeNetwork<D> split = new NodeNetwork<>();
        networks.add(split);
        boolean faces = net.edgeFaces != null;
        if (faces) split.edgeFaces = new ReferenceOpenHashSet<>();
        if (net.activeFaces != null) split.activeFaces = new ReferenceOpenHashSet<>();
        for (int j = 0; j < comp.size(); j++) {
            Object o = comp.get(j);
            if (o instanceof GraphNode<?> raw) {
                @SuppressWarnings("unchecked")
                GraphNode<D> p = (GraphNode<D>) raw;
                net.nodes.remove(p);
                split.nodes.add(p);
                p.net = split;
                net.cells--;
                split.cells++;
                if (!faces || p.ef == null) continue;
                net.edgeFaces.remove(p);
                split.edgeFaces.add(p);
                if (net.activeFaces != null && net.activeFaces.remove(p)) split.activeFaces.add(p);
                if (net.pendingProbe != null && net.pendingProbe.remove(p)) {
                    if (split.pendingProbe == null) split.pendingProbe = new ReferenceOpenHashSet<>();
                    split.pendingProbe.add(p);
                }
            } else {
                @SuppressWarnings("unchecked")
                GraphSegment<D> s = (GraphSegment<D>) o;
                net.segments.remove(s);
                split.segments.add(s);
                s.net = split;
                net.cells -= s.cellCount();
                split.cells += s.cellCount();
                if (net.pendingSegments != null && net.pendingSegments.remove(s)) {
                    if (split.pendingSegments == null) split.pendingSegments = new ReferenceOpenHashSet<>();
                    split.pendingSegments.add(s);
                }
            }
        }
    }

    protected boolean canTraverse(GraphNode<D> from, int dirOrdinal, GraphSegment<D> s, GraphNode<D> far) {
        return from.isOpen(DIRS[dirOrdinal]) && far.isOpen(DIRS[s.slotAt(far)])
                && provider.dataCompatible(from.data, s.data) && provider.dataCompatible(s.data, from.data)
                && provider.dataCompatible(s.data, far.data) && provider.dataCompatible(far.data, s.data);
    }

    protected boolean remoteCompatible(GraphNode<D> a, GraphNode<D> b) {
        return provider.dataCompatible(a.data, b.data) && provider.dataCompatible(b.data, a.data);
    }

    /**
     * Capture everything on the server thread, hand the array build to the compiler. O(1) here.
     */
    protected void submitCompile(GraphNode<D> v, int d1, int d2) {
        v.foldQueued = true;
        GraphSegment<D> s1 = v.segments[d1];
        GraphSegment<D> s2 = v.segments[d2];
        boolean keepIs1 = s1.cellCount() >= s2.cellCount();
        GraphSegment<D> keep = keepIs1 ? s1 : s2;
        GraphSegment<D> give = keepIs1 ? s2 : s1;
        boolean atB = keep.endB == v;
        GraphNode<D> farGive = give.other(v);
        long endAPos = atB ? keep.endA.posKey : farGive.posKey;
        long endBPos = atB ? farGive.posKey : keep.endB.posKey;
        CompiledFold<D> job = new CompiledFold<>(v, d1, d2, s1, s2, vGroup(v, d1, d2),
                keepIs1, atB, give.endA == v, endAPos, endBPos);
        COMPILER.accept(() -> {
            try {
                compileFold(job);
            } catch (RuntimeException e) {
                job.cells = null;
            }
            readySwaps.add(job);
        });
    }

    /**
     * Install every finished compile - O(1) each: revalidate, swap in, retire sources as shells.
     */
    public void applyCompiledSwaps() {
        CompiledFold<D> c;
        while ((c = readySwaps.poll()) != null) {
            GraphNode<D> v = c.v;
            v.foldQueued = false;
            if (nodesByPos.get(v.posKey) != v || v.net == null) continue;
            if (v.degree != 2 || v.openConnections != OPEN_ALL || v.device || v.selfEndpoint
                    || v.machine != GraphNode.NO_MACHINE) continue;
            if (v.ef != null && v.ef.activeMask != 0) continue;
            if (v.segments[c.d1] != c.s1 || v.segments[c.d2] != c.s2) {
                foldAt(v);
                continue;
            }
            if (c.s1.net != v.net || c.s2.net != v.net) continue;
            if (c.cells == null || c.s1.structMod != c.mod1 || c.s2.structMod != c.mod2
                    || vGroup(v, c.d1, c.d2) != c.vGroup) {
                submitCompile(v, c.d1, c.d2);
                continue;
            }
            swapIn(c);
        }
    }

    protected void swapIn(CompiledFold<D> c) {
        GraphNode<D> v = c.v;
        NodeNetwork<D> net = v.net;
        GraphSegment<D> keep = c.keepIs1 ? c.s1 : c.s2;
        GraphSegment<D> give = c.keepIs1 ? c.s2 : c.s1;
        GraphNode<D> farGive = give.other(v);
        int slotFarGive = give.slotAt(farGive);
        GraphNode<D> newEndA = c.atB ? keep.endA : farGive;
        GraphNode<D> newEndB = c.atB ? farGive : keep.endB;
        int newDirA = c.atB ? keep.dirA : slotFarGive;
        int newDirB = c.atB ? slotFarGive : keep.dirB;
        GraphSegment<D> merged = GraphSegment.compiled(newEndA, newEndB, newDirA, newDirB,
                c.cells, c.bits, c.unprobed, keep.data);
        merged.net = net;
        net.segments.add(merged);
        newEndA.segments[newDirA] = merged;
        newEndB.segments[newDirB] = merged;
        net.nodes.remove(v);
        nodesByPos.remove(v.posKey);
        interiorIndex.put(v.posKey, merged);
        retire(net, keep, merged);
        retire(net, give, merged);
        topologyChanged(net);
        if (net.edgeFaces != null && v.ef != null) {
            net.edgeFaces.remove(v);
            if (net.activeFaces != null) net.activeFaces.remove(v);
            if (net.pendingProbe != null) net.pendingProbe.remove(v);
        }
        if (net.activeFaces != null && merged.hasUnprobed()) queue(net, merged);
        edited();
    }

    /**
     * A face probe's verdict; UNKNOWN (parked, not polled) is why this is not a boolean - an unreadable world must not record ABSENT.
     */
    public enum Probe {
        PRESENT,
        ABSENT,
        UNKNOWN
    }

    /**
     * What a distributor answers for one unprobed face; faces is null for a run-interior face.
     */
    @FunctionalInterface
    public interface FaceProbe<D> {
        Probe present(ServerLevel level, LevelNodeGraph<D> graph, long cellPos, @Nullable EdgeFaces faces,
                      int faceOrdinal);
    }

    protected static final class CompiledFold<D> {
        final GraphNode<D> v;
        final int d1;
        final int d2;
        final GraphSegment<D> s1;
        final GraphSegment<D> s2;
        final int mod1;
        final int mod2;
        final int vGroup;
        final boolean keepIs1;
        final boolean atB;
        final boolean giveForward;
        final long endAPos;
        final long endBPos;
        long @Nullable [] cells;
        long @Nullable [] bits;
        int unprobed;

        CompiledFold(GraphNode<D> v, int d1, int d2, GraphSegment<D> s1, GraphSegment<D> s2, int vGroup,
                     boolean keepIs1, boolean atB, boolean giveForward, long endAPos, long endBPos) {
            this.v = v;
            this.d1 = d1;
            this.d2 = d2;
            this.s1 = s1;
            this.s2 = s2;
            this.mod1 = s1.structMod;
            this.mod2 = s2.structMod;
            this.vGroup = vGroup;
            this.keepIs1 = keepIs1;
            this.atB = atB;
            this.giveForward = giveForward;
            this.endAPos = endAPos;
            this.endBPos = endBPos;
        }
    }

    protected record NodeEntry(long pos, int mask, int dataIdx, boolean dev, long[] remote, long machine) {
    }

    protected record SegmentEntry(long endA, long endB, int dirA, int dirB, int dataIdx, long[] interior) {
    }

    protected record GraphData<D>(int version, List<D> data, List<NodeEntry> nodes,
                                List<SegmentEntry> segments, List<Long> unchecked) {
    }

    public void addMeter(long pos, FlowMeter meter) {
        meters.put(pos, meter);
    }

    public void removeMeter(long pos, FlowMeter meter) {
        meters.remove(pos, meter);
    }

    public void sampleMeters(long gameTime) {
        meters.forEach((pos, meter) -> {
            NodeNetwork<D> net = networkAt(pos);
            if (net != null) meter.metered(net.tracker, gameTime);
        });
    }
}
