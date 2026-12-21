package com.hbm.uninos.graph;

import com.hbm.capability.ICapabilityBlock;
import com.hbm.capability.MachineCaps;
import com.hbm.uninos.NetInbox;
import com.hbm.util.ChunkPositionIndex;
import dev.golem.core.platform.Lifecycle;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Where a single-block machine declares that it is something a net can serve, so discovery never
 * depends on probing for content we own. Per level, not per graph.
 *
 * <p>Upstream reaches its per-level instance through a {@code hbm$endpoints()} mixin on
 * {@code ServerLevel}. Continuum holds them in a map keyed by level instead: one mixin fewer to
 * carry across three Minecraft versions and three loaders, and the same server-thread confinement
 * {@link com.hbm.uninos.UniNodespace} already relies on. {@link #clearLevel} is the counterpart of
 * that choice: without it the map would pin an unloaded level forever.
 */
public final class EndpointRegistry {

    /** The domains a net can probe for; items answer through the item route, which no net gathers. */
    private static final int NET_DOMAINS = MachineCaps.POWER_IN | MachineCaps.POWER_OUT
            | MachineCaps.FLUID_IN | MachineCaps.FLUID_OUT;

    private static final ConcurrentHashMap<Level, EndpointRegistry> LEVELS = new ConcurrentHashMap<>();

    /**
     * A second table, for claims that are not a net probing a face. The fusion beams claim coordinates
     * that may hold no block at all and are nowhere near their owner, so sharing one table with the
     * machines a duct or a cable resolves would let two unrelated claims on one coordinate overwrite
     * each other every tick. They are the same structure and want none of the same keys.
     */
    private static final ConcurrentHashMap<Level, EndpointRegistry> BEAMS = new ConcurrentHashMap<>();

    private final Long2ObjectOpenHashMap<Endpoint> byCell = new Long2ObjectOpenHashMap<>();
    private final ChunkPositionIndex byChunk = new ChunkPositionIndex();

    public static EndpointRegistry of(ServerLevel level) {
        return LEVELS.computeIfAbsent(level, key -> new EndpointRegistry());
    }

    /** @see #BEAMS */
    public static EndpointRegistry ofBeams(ServerLevel level) {
        return BEAMS.computeIfAbsent(level, key -> new EndpointRegistry());
    }

    public static void init() {
        Lifecycle.onChunkUnload((level, chunk) -> {
            long chunkKey = ChunkPositionIndex.chunkOf(chunk.getPos().getWorldPosition().asLong());
            of(level).onChunkUnload(chunkKey);
            ofBeams(level).onChunkUnload(chunkKey);
        });
    }

    /** Drops a level's tables on unload; nothing else removes a level from the maps. */
    public static void clearLevel(Level level) {
        LEVELS.remove(level);
        BEAMS.remove(level);
    }

    /**
     * Loses nothing: a block entity re-declares every endpoint its chunk carries when the chunk comes
     * back. Without this the table is append-only for the life of the level.
     */
    public void onChunkUnload(long chunkKey) {
        if (NetInbox.deferring()) {
            NetInbox.defer(() -> onChunkUnload(chunkKey));
            return;
        }
        LongOpenHashSet cells = byChunk.take(chunkKey);
        if (cells == null) return;
        for (LongIterator it = cells.iterator(); it.hasNext(); ) byCell.remove(it.nextLong());
    }

    /**
     * Declares a single-block machine's own position on its own behalf, from the block entity's
     * {@code clearRemoved}. The entry is an optimisation, never a gate.
     */
    public static void declareSelfIfEndpoint(ServerLevel level, BlockEntity be) {
        if (!(be.getBlockState().getBlock() instanceof ICapabilityBlock declaring)) return;
        int domains = declaring.caps().declaredBits();
        if ((domains & NET_DOMAINS) != 0) {
            of(level).declare(be.getBlockPos(), be.getBlockPos(), MachineCaps.FACE_MASK_ALL, domains);
        }
    }

    /**
     * Is the memoised chunk still at FULL status? {@code getFullStatus} reads the holder's live
     * ticket level, which {@code !isRemoved()} on the block entity does not imply.
     */
    private static boolean stillFull(@Nullable WeakReference<LevelChunk> memo) {
        LevelChunk chunk = memo == null ? null : memo.get();
        return chunk != null && chunk.getFullStatus().isOrAfter(FullChunkStatus.FULL);
    }

    private static @Nullable LevelChunk readableChunk(ServerLevel level, int x, int z) {
        return level.getChunkSource().getChunkNow(
                SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
    }

    /**
     * Declares {@code cell} as exposing {@code faceMask} on behalf of {@code owner}. An unchanged
     * declaration is left alone rather than replaced: a block entity re-declares on every chunk load,
     * and a machine whose ports are its own footprint re-declares every tick, which would otherwise
     * throw away the resolution this entry has already memoised. Not while edits are queued: {@code byCell} is
     * stale then, and a queued withdraw or different declare for this cell would win.
     */
    public void declare(BlockPos cell, BlockPos owner, int faceMask, int domains) {
        declare(cell.asLong(), owner.asLong(), faceMask, domains);
    }

    private void declare(long cellKey, long ownerKey, int faceMask, int domains) {
        if (faceMask == 0) {
            withdraw(cellKey);
            return;
        }
        Endpoint held = byCell.get(cellKey);
        if (held != null && held.owner() == ownerKey && held.faceMask() == faceMask
                && held.domains() == domains && !NetInbox.pending()) {
            return;
        }
        if (NetInbox.deferring()) {
            NetInbox.defer(() -> declare(cellKey, ownerKey, faceMask, domains));
            return;
        }
        byCell.put(cellKey, new Endpoint(ownerKey, faceMask, domains));
        byChunk.add(cellKey);
    }

    public void withdraw(BlockPos cell) {
        withdraw(cell.asLong());
    }

    private void withdraw(long cellKey) {
        if (NetInbox.deferring()) {
            NetInbox.defer(() -> withdraw(cellKey));
            return;
        }
        byCell.remove(cellKey);
        byChunk.remove(cellKey);
    }

    /** The raw declaration, unvalidated, for bookkeeping. Transfer paths want {@link #resolve}. */
    public @Nullable Endpoint declared(long cellKey) {
        return byCell.get(cellKey);
    }

    /**
     * The live owner exposed at {@code cellKey} on {@code face} for one of {@code domains}, or null.
     * The declaration is an optimisation, never a gate.
     */
    public @Nullable BlockEntity resolve(ServerLevel level, long cellKey, @Nullable Direction face, int domains) {
        Endpoint ep = byCell.get(cellKey);
        if (ep == null) return null;
        if ((ep.domains() & domains) == 0) return null;
        if (face != null && !ep.isOpen(face)) return null;
        Memo memo = ep.memo;
        BlockEntity cached = memo == null ? null : memo.be.get();
        if (cached != null && !cached.isRemoved() && stillFull(memo.chunk)) return cached;
        BlockPos owner = BlockPos.of(ep.owner());
        LevelChunk chunk = readableChunk(level, owner.getX(), owner.getZ());
        if (chunk == null) {
            ep.memo = null;
            return null;
        }
        BlockEntity be = chunk.getBlockEntity(owner);
        if (be == null || be.isRemoved()) {
            ep.memo = null;
            return null;
        }
        ep.memo = new Memo(new WeakReference<>(be), new WeakReference<>(chunk));
        return be;
    }

    public int size() {
        return byCell.size();
    }

    /**
     * One declared exposure: owner, a {@code 1 << Direction.ordinal()} face mask, and the
     * {@link MachineCaps} domains.
     */
    private record Memo(WeakReference<BlockEntity> be, WeakReference<LevelChunk> chunk) {}

    public static final class Endpoint {

        private final long owner;
        private final int faceMask;
        private final int domains;

        /**
         * The last owner that resolved, weak on purpose: a strong field would pin a removed block
         * entity, and its inventories, until something resolved that cell again, which can be never.
         * The owner's chunk rides along because a live block entity can sit in an unreadable chunk.
         * One record: pair replaced atomically, workers resolve concurrently.
         */
        private volatile @Nullable Memo memo;

        public Endpoint(long owner, int faceMask, int domains) {
            this.owner = owner;
            this.faceMask = faceMask;
            this.domains = domains;
        }

        public long owner() {
            return owner;
        }

        public int faceMask() {
            return faceMask;
        }

        public int domains() {
            return domains;
        }

        public boolean isOpen(Direction face) {
            return (faceMask & (1 << face.ordinal())) != 0;
        }
    }
}
