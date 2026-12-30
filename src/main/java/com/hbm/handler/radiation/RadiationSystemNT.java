package com.hbm.handler.radiation;

import com.hbm.Constants;
import com.hbm.config.GeneralConfig;
import dev.golem.core.hook.Hook;
import dev.golem.core.world.ChunkSidecar;
import dev.golem.core.world.Compat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import com.hbm.config.RadiationConfig;
import com.hbm.interfaces.IRadResistantBlock;
import com.hbm.uninos.NetInbox;
import dev.golem.core.world.Regions;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jspecify.annotations.Nullable;

/**
 * The chunk radiation engine: a faithful port of the <i>behaviour</i> of 1.12.2's {@code RadiationSystemNT}
 * (the pocket model). Radiation is a per-block density (RAD/s) stored per <b>pocket</b>: a maximal
 * flood-filled region of non-{@link IRadResistantBlock} blocks within a 16³ section. Rad-resistant blocks
 * are walls, so a sealed lead room holds its radiation separately from the rest of its section. Radiation
 * diffuses between pockets across section faces (mass-conserving exchange toward equilibrium, weighted by
 * open contact area) and decays exponentially (t½ = {@link RadiationConfig#radHalfLifeSeconds}).
 *
 * <p>A step is in two halves and the split is the safety property, not an optimisation. {@link
 * WorldRadiationData#prepare()} builds every section the sweep will touch <b>on the server thread</b>,
 * because building reads block state; the sweep that follows runs on {@link #RAD_POOL} and touches
 * nothing but plain numeric arrays. The fork flood-fills off-thread and this does not. Hosted, region workers
 * never build: reads of an unbuilt section answer 0, writes queue to the exclusive window.
 *
 * <p>The sweeps are parity-bucketed exactly as the fork's are. In a pass only chunks of one coordinate
 * parity exchange with their {@code +axis} neighbour, so every chunk is written by at most one pair and
 * the pairs need no locking. The server thread joins before returning, so no other tick logic races the
 * density arrays.
 *
 * <p>Radiation is stored per chunk, in region files of its own beside the dimension's {@code region},
 * {@code entities} and {@code poi} ({@link ChunkSidecar}, carrying a {@link RadiationPayload}). It is
 * read when a chunk arrives and written when it leaves or the level saves, so a save costs what the
 * radiation costs rather than what the world does.
 *
 * <p><b>Deviations from the fork.</b> The payload is a sidecar rather than extra fields on the chunk's
 * own NBT. That gives the same per-chunk granularity without a mixin on three different chunk serializers.
 * There is no {@code sun.misc.Unsafe} and no SIMD: the sweep is plain Java over {@code double[]}. Observable
 * gameplay matches: spread through air, sealing by resistant blocks, and the exact decay and diffusivity
 * constants.
 */
public final class RadiationSystemNT {

    private RadiationSystemNT() {}

    static final double RAD_EPSILON = 1.0e-5D;
    static final double RAD_MAX = Double.MAX_VALUE / 2.0D;
    static final short WALL = -1;

    /** The fork's {@code sanitize}: NaN to 0, |v| below epsilon to 0, clamp to [0, RAD_MAX]. */
    static double sanitize(double v) {
        if (Double.isNaN(v) || Math.abs(v) < RAD_EPSILON) return 0.0D;
        return Math.max(Math.min(v, RAD_MAX), 0.0D);
    }

    private static final Map<ServerLevel, WorldRadiationData> worldMap = new ConcurrentHashMap<>(4);

    /** The sidecar's folder, one per dimension, alongside vanilla's own chunk stores. */
    private static final String SIDECAR_NAME = "hbm_radiation";

    /** The fingerprint of a chunk the sidecar holds nothing for. */
    static final long NOTHING_STORED = 0L;

    /**
     * The diffusion pool; the server thread joins each sweep, so nothing races the density arrays. Not the common
     * pool, where the join would wait behind a crater's ray batches and other mods' tasks.
     */
    private static final AtomicInteger RAD_THREADS = new AtomicInteger();
    static final ForkJoinPool RAD_POOL = new ForkJoinPool(Math.max(1, Runtime.getRuntime().availableProcessors() - 1),
            pool -> {
                ForkJoinWorkerThread thread = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(pool);
                thread.setName("HBM Radiation " + RAD_THREADS.incrementAndGet());
                thread.setDaemon(true);
                return thread;
            }, null, false);

    // Tuning (derived from RadiationConfig, mirroring the fork's updateConfigValues)
    static double dT() { return RadiationConfig.radTickRate / 20.0D; }
    /** {@code exp(ln0.5 · dT/halfLife)}, the fork's retention factor per simulation step. */
    static double retentionDt() { return Math.pow(0.5D, dT() / RadiationConfig.radHalfLifeSeconds); }
    static double diffusionDt() { return RadiationConfig.radDiffusivity * dT(); }

    static long ticks;
    /** Increments once per executed simulation step. Selects the sweep permutation and pass flips (fork's workEpoch). */
    static long workEpoch;

    /**
     * A field that replaces HBM's: its ticking, loading and saving stop and every entry point delegates. Only one field
     * can own the world, so the first registered wins; register during mod construction.
     */
    public static final Hook<RadiationBackend> BACKEND = Hook.of(listeners -> {
        if (listeners.size() > 1) Constants.LOG.warn("[HBM] {} radiation backends registered; using the first, {}",
                listeners.size(), listeners.get(0).getClass().getName());
        return listeners.isEmpty() ? null : listeners.get(0);
    });

    public static @Nullable RadiationBackend backend() {
        return BACKEND.invoker();
    }

    // Public API (called via ChunkRadiationManager.proxy)

    public static double getRadForCoord(ServerLevel level, BlockPos pos) {
        RadiationBackend b = backend();
        if (b != null) return b.getRadiation(level, pos);
        WorldRadiationData data = worldMap.get(level);
        if (data == null) return 0D;
        return data.getDensity(pos);
    }

    public static void setRadForCoord(ServerLevel level, BlockPos pos, double amount) {
        RadiationBackend b = backend();
        if (b != null) {
            b.setRadiation(level, pos, amount);
            return;
        }
        get(level).setDensity(pos, Math.max(0D, amount));
    }

    public static void incrementRad(ServerLevel level, BlockPos pos, double amount, double max) {
        RadiationBackend b = backend();
        if (b != null) {
            b.incrementRad(level, pos, amount, max);
            return;
        }
        get(level).incrementDensity(pos, amount, max);
    }

    public static void decrementRad(ServerLevel level, BlockPos pos, double amount) {
        RadiationBackend b = backend();
        if (b != null) {
            b.decrementRad(level, pos, amount);
            return;
        }
        get(level).incrementDensity(pos, -amount, Double.MAX_VALUE);
    }

    /** Receives a live chunk and the highest pocket density among its sections. */
    @FunctionalInterface
    public interface ChunkMaxConsumer {
        void accept(int chunkX, int chunkZ, double maxDensity);
    }

    /**
     * Read-only view for {@link RadiationFog}: every live chunk of the level with its highest pocket density.
     * Server thread only; changes nothing in the simulation.
     */
    public static void forEachChunkMax(ServerLevel level, ChunkMaxConsumer consumer) {
        RadiationBackend b = backend();
        if (b != null) {
            b.forEachChunkMax(level, consumer);
            return;
        }
        WorldRadiationData data = worldMap.get(level);
        if (data == null) return;
        for (ChunkRad cr : data.chunks.values()) {
            double max = 0D;
            for (SectionRad sr : cr.sections) if (sr != null && sr.maxDensity > max) max = sr.maxDensity;
            if (max > 0D) consumer.accept(cr.cx, cr.cz, max);
        }
    }

    /** A rad-resistant block was placed/removed: rebuild that section's pockets on next access. */
    public static void markSectionForRebuild(ServerLevel level, BlockPos pos) {
        RadiationBackend b = backend();
        if (b != null) {
            b.markSectionForRebuild(level, pos);
            return;
        }
        WorldRadiationData data = worldMap.get(level);
        if (data != null) data.markDirty(pos);
    }

    /** What counts as a wall changed everywhere (a datapack reload): rebuild every loaded section on next access. */
    public static void markAllForRebuild() {
        RadiationBackend b = backend();
        if (b != null) {
            b.markAllForRebuild();
            return;
        }
        for (WorldRadiationData data : worldMap.values()) {
            for (ChunkRad cr : data.chunks.values()) {
                for (SectionRad sr : cr.sections) if (sr != null) sr.dirty = true;
            }
        }
    }

    // Lifecycle (wired from the loader entrypoints)

    private static boolean initialized;

    /** Registers the per-tick step as an exclusive task, the end-of-tick listener host-less. */
    public static void init() {
        if (initialized) return;
        initialized = true;
        NetInbox.install();
        NetInbox.exclusive(RadiationSystemNT::tick, RadiationSystemNT::due, RadiationSystemNT::idle);
    }

    private static boolean radsOn() {
        return GeneralConfig.enableRads && RadiationConfig.enableChunkRads;
    }

    /** False exactly when {@link #tick} would change nothing but the counters {@link #idle} advances. */
    private static boolean due(MinecraftServer server) {
        if (backend() != null) return false;
        boolean hosted = Regions.hosted();
        boolean rads = radsOn();
        for (WorldRadiationData data : worldMap.values()) {
            if (hosted && data.hostedWork()) return true;
            if (rads && (data.active.get() || RadiationConfig.worldRadEffects && data.destructionQueueSize.get() > 0)) return true;
        }
        return false;
    }

    private static void idle(MinecraftServer server) {
        if (backend() != null || !radsOn()) return;
        ticks++;
        if ((ticks + 17) % Math.max(1, RadiationConfig.radTickRate) == 0) workEpoch++;
    }

    public static void tickServer(MinecraftServer server) {
        tick(server);
    }

    private static void tick(MinecraftServer server) {
        if (backend() != null) return;
        if (Regions.hosted()) for (WorldRadiationData data : worldMap.values()) data.drainHosted();
        // 1.7 RADIATION_01_enableChunkRads gated the chunk system's tick (ChunkRadiationManager); only the switch is
        // ported, the engine is unchanged
        if (!GeneralConfig.enableRads || !RadiationConfig.enableChunkRads) return;
        ticks++;

        // World block decay: drain ONE queued high-radiation pocket per level per tick, like the fork,
        // this runs every world tick, NOT behind the radTickRate gate (the queue is fed by the decay pass).
        if (RadiationConfig.worldRadEffects) {
            for (ServerLevel level : server.getAllLevels()) {
                WorldRadiationData data = worldMap.get(level);
                if (data != null) RadiationWorldHandler.handleWorldDestruction(data);
            }
        }

        // The fork's gate: (ticks + 17) % tickDelay == 0.
        if ((ticks + 17) % Math.max(1, RadiationConfig.radTickRate) != 0) return;
        workEpoch++;

        List<WorldRadiationData> worlds = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            WorldRadiationData data = worldMap.get(level);
            if (data != null && (data.active.get() || Regions.hosted() && data.hasPendingReads())) worlds.add(data);
        }
        if (worlds.isEmpty()) return;

        // 1) server thread: build sections (reads block state) for active + frontier.
        for (WorldRadiationData data : worlds) data.prepare();

        // 2) parallel phase (joined): the density-exchange sweeps and decay. Pure array math, no MC access.
        for (WorldRadiationData data : worlds) {
            if (!data.runParallelSimulation(workEpoch)) {
                // The failed step was rolled back. Leave the world live and retry on the next gate;
                // reporting failure here is important because a joined worker failure is not success.
                Constants.LOG.error("[HBM] radiation step {} failed; retrying", workEpoch);
            } else {
                data.refreshActive();
            }
        }
    }

    /** Submits a parallel task to {@link #RAD_POOL} and blocks the (server) thread until it completes. */
    static void submitJoin(Runnable task) {
        try {
            RAD_POOL.submit(task).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("radiation worker interrupted", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Error error) throw error;
            if (cause instanceof RuntimeException runtime) throw runtime;
            throw new RuntimeException("radiation worker failed", cause);
        }
    }

    public static void onChunkLoaded(ServerLevel level, LevelChunk chunk) {
        if (backend() != null) return;
        get(level).onChunkLoaded(chunk.getPos());
    }

    public static void onChunkUnloaded(ServerLevel level, LevelChunk chunk) {
        if (backend() != null) return;
        WorldRadiationData data = worldMap.get(level);
        if (data != null) data.onChunkUnloaded(chunk.getPos());
    }

    /**
     * Writes every loaded chunk whose radiation changed, before the level serialises (mixin on save).
     * {@code flush} waits for the disk, exactly as vanilla's own chunk save does with the same flag.
     */
    public static void flushForSave(ServerLevel level, boolean flush) {
        if (backend() != null) return;
        WorldRadiationData data = worldMap.get(level);
        if (data != null) data.flushForSave(flush);
    }

    /**
     * The level is going away: persist what is loaded, then release the region files. What is on disk
     * stays there. This ends a session, not the world's radiation.
     */
    public static void closeWorld(ServerLevel level) {
        WorldRadiationData data = worldMap.remove(level);
        if (data != null) data.close();
    }

    /**
     * Erases the level's radiation, live and stored. Split from {@link #closeWorld} because the two were
     * one method: while the store was a blob that only held unloaded chunks, dropping the live map was
     * indistinguishable from erasing radiation. It is not, once a chunk can read its own back.
     */
    public static void clearWorld(ServerLevel level) {
        RadiationBackend b = backend();
        if (b != null) {
            b.clear(level);
            return;
        }
        WorldRadiationData data = worldMap.get(level);
        if (data != null) data.clearRadiation();
    }

    private static WorldRadiationData get(ServerLevel level) {
        return worldMap.computeIfAbsent(level, WorldRadiationData::new);
    }

    // Per-level state
    static final class WorldRadiationData {

        final ServerLevel level;
        final int minSectionY;
        final ChunkSidecar sidecar;
        /** Live per-chunk data, loaded chunks only. */
        final ConcurrentHashMap<Long, ChunkRad> chunks = new ConcurrentHashMap<>();
        /**
         * Sidecar reads started when a chunk arrived and not yet taken. Deferring the take to first use
         * gives the read a tick of other work to hide behind instead of stalling the chunk-load callback.
         */
        private final ConcurrentHashMap<Long, CompletableFuture<byte[]>> pendingReads = new ConcurrentHashMap<>();

        /** Section writes a region worker could not apply (unbuilt section); drained in the exclusive window. */
        final ConcurrentLinkedQueue<Runnable> deferred = new ConcurrentLinkedQueue<>();
        /** False only while no section holds more than {@link #RAD_EPSILON}, when a step changes nothing. */
        final AtomicBoolean active = new AtomicBoolean(true);
        /** A region worker created a chunk entry; the next hosted drain checks it against the loaded chunks. */
        private volatile boolean strays;
        /**
         * High-radiation pockets queued for world block decay ({@code {cx, sy, cz, pocketIndex}}).
         * Offered from RAD_POOL workers during the joined decay pass (pure numeric phase, mirroring the
         * fork's destructionQueue), drained one per tick on the server thread by
         * {@link RadiationWorldHandler#handleWorldDestruction}.
         */
        final ConcurrentLinkedQueue<int[]> destructionQueue = new ConcurrentLinkedQueue<>();
        final AtomicInteger destructionQueueSize = new AtomicInteger();
        private static final int DESTRUCTION_QUEUE_CAP = 512;

        WorldRadiationData(ServerLevel level) {
            this.level = level;
            this.minSectionY = level.getMinSectionY();
            this.sidecar = ChunkSidecar.open(level, SIDECAR_NAME);
            migrateSavedData();
        }

        /**
         * Moves a pre-sidecar world's parked radiation into the per-chunk store, once. The blob only ever
         * held unloaded chunks, so every row in it is a chunk the sidecar does not have.
         */
        private void migrateSavedData() {
            RadiationSavedData.get(level).drainTo((cx, cz, densities) -> {
                byte[] payload = RadiationPayload.encode(densities);
                if (payload != null) sidecar.write(new ChunkPos(cx, cz), payload);
            });
        }

        void queueDestruction(int cx, int sy, int cz, int pocketIndex) {
            if (destructionQueueSize.get() >= DESTRUCTION_QUEUE_CAP) return; // soft cap; drops are harmless
            destructionQueueSize.incrementAndGet();
            destructionQueue.offer(new int[] {cx, sy, cz, pocketIndex});
        }

        int[] pollDestruction() {
            int[] key = destructionQueue.poll();
            if (key != null) destructionQueueSize.decrementAndGet();
            return key;
        }

        // Coordinate helpers
        private ChunkRad chunkAt(int cx, int cz, boolean create) {
            long key = ChunkPos.pack(cx, cz);
            ChunkRad cr = chunks.get(key);
            if (cr == null && create) cr = chunks.computeIfAbsent(key, k -> {
                if (Regions.onRegionThread()) strays = true;
                return new ChunkRad(this, cx, cz);
            });
            if (cr != null && !pendingReads.isEmpty() && !Regions.onRegionThread()) settle(key, cr);
            return cr;
        }

        /**
         * Takes the read started when this chunk arrived, if it has one outstanding.
         *
         * <p>This is the only place that waits for the disk, and it is reached only when something asks
         * this chunk about its radiation. That is the moment the answer is actually needed. An
         * outstanding read is therefore also a proof: every route to a chunk's radiation comes through
         * {@link #chunkAt}, so a chunk whose read is still outstanding is a chunk nothing has touched
         * since it arrived, and what the sidecar holds for it is still what it should hold.
         */
        private void settle(long key, ChunkRad cr) {
            if (!pendingReads.containsKey(key)) return;
            synchronized (cr) {
                CompletableFuture<byte[]> pending = pendingReads.get(key);
                if (pending == null) return;
                try {
                    byte[] payload = pending.join();
                    if (payload == null) return;
                    double[][] densities = RadiationPayload.decode(payload);
                    if (densities == null) {
                        Constants.LOG.warn("[HBM] discarding unreadable stored radiation for chunk [{}, {}]",
                                cr.cx, cr.cz);
                        return;
                    }
                    cr.applyPending(densities);
                    cr.storedFingerprint = RadiationPayload.fingerprint(payload);
                } finally {
                    pendingReads.remove(key);
                }
            }
        }

        /**
         * Writes a chunk's radiation, or clears its entry, and does neither where the sidecar already
         * holds exactly this. A save then costs what the radiation that <i>moved</i> costs, rather than
         * what all the radiation costs, and a chunk that has none is never written at all.
         */
        private void persist(ChunkPos pos, ChunkRad cr) {
            byte[] payload = RadiationPayload.encode(cr.snapshot());
            long fingerprint = payload == null ? NOTHING_STORED : RadiationPayload.fingerprint(payload);
            if (fingerprint == cr.storedFingerprint) return;
            sidecar.write(pos, payload);
            cr.storedFingerprint = fingerprint;
        }

        double getDensity(BlockPos pos) {
            ServerChunkCache cache = level.getChunkSource();
            if (cache.getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) return 0D;
            ChunkRad cr = chunkAt(pos.getX() >> 4, pos.getZ() >> 4, false);
            if (cr == null) return 0D;
            return cr.getDensity(pos);
        }

        void setDensity(BlockPos pos, double amount) {
            ChunkRad cr = loadedChunk(pos);
            if (cr != null) cr.setDensity(pos, amount);
        }

        void incrementDensity(BlockPos pos, double amount, double max) {
            ChunkRad cr = loadedChunk(pos);
            if (cr != null) cr.incrementDensity(pos, amount, max);
        }

        private ChunkRad loadedChunk(BlockPos pos) {
            ServerChunkCache cache = level.getChunkSource();
            if (cache.getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) return null;
            return chunkAt(pos.getX() >> 4, pos.getZ() >> 4, true);
        }

        void markDirty(BlockPos pos) {
            ChunkRad cr = chunkAt(pos.getX() >> 4, pos.getZ() >> 4, false);
            if (cr != null) cr.markDirty(pos.getY());
        }

        void onChunkLoaded(ChunkPos pos) {
            int cx = Compat.chunkX(pos), cz = Compat.chunkZ(pos);
            long key = ChunkPos.pack(cx, cz);
            chunks.compute(key, (k, cr) -> {
                if (cr == null) cr = new ChunkRad(this, cx, cz);
                if (!cr.hasRadiation() && !pendingReads.containsKey(key)) pendingReads.put(key, sidecar.read(pos));
                return cr;
            });
        }

        void onChunkUnloaded(ChunkPos pos) {
            long key = ChunkPos.pack(Compat.chunkX(pos), Compat.chunkZ(pos));
            ChunkRad cr = chunks.remove(key);
            if (cr == null) {
                pendingReads.remove(key);
                return;
            }
            saveOne(key, cr);
            pendingReads.remove(key);
        }

        /** A chunk with its read outstanding is untouched and its stored data stands, unless region workers wrote to it. */
        private void saveOne(long key, ChunkRad cr) {
            if (pendingReads.containsKey(key)) {
                if (!Regions.hosted() || !cr.hasRadiation()) return;
                settle(key, cr);
            }
            persist(new ChunkPos(cr.cx, cr.cz), cr);
        }

        void flushForSave(boolean flush) {
            for (ChunkRad cr : chunks.values()) saveOne(ChunkPos.pack(cr.cx, cr.cz), cr);
            if (flush) sidecar.flush();
        }

        boolean hasPendingReads() {
            return !pendingReads.isEmpty();
        }

        boolean hostedWork() {
            return strays || !deferred.isEmpty() || !pendingReads.isEmpty();
        }

        void refreshActive() {
            active.set(false);
            for (ChunkRad cr : chunks.values()) {
                if (cr.hasRadiation()) {
                    active.set(true);
                    return;
                }
            }
        }

        /** Exclusive window, hosted: workers defer builds, never join reads, and may recreate an unloaded chunk's entry. */
        void drainHosted() {
            strays = false;
            for (Runnable op; (op = deferred.poll()) != null; ) op.run();
            for (var e : pendingReads.entrySet()) {
                if (!e.getValue().isDone()) continue;
                ChunkRad cr = chunks.get(e.getKey());
                if (cr == null) pendingReads.remove(e.getKey());
                else settle(e.getKey(), cr);
            }
            for (ChunkRad cr : chunks.values()) {
                long key = ChunkPos.pack(cr.cx, cr.cz);
                if (pendingReads.containsKey(key) || level.getChunkSource().getChunkNow(cr.cx, cr.cz) != null) continue;
                // built by a worker after the unload had saved this chunk: saving it would overwrite that save
                chunks.remove(key, cr);
            }
        }

        void close() {
            flushForSave(false);
            sidecar.close();
        }

        /** Drops the live radiation, and the stored radiation of every chunk this level has loaded. */
        void clearRadiation() {
            for (ChunkRad cr : chunks.values()) {
                if (cr.storedFingerprint != NOTHING_STORED) sidecar.write(new ChunkPos(cr.cx, cr.cz), null);
            }
            chunks.clear();
            pendingReads.clear();
            destructionQueue.clear();
            destructionQueueSize.set(0);
        }

        LevelChunkSection section(int cx, int sy, int cz) {
            ServerChunkCache cache = level.getChunkSource();
            LevelChunk chunk = cache.getChunkNow(cx, cz);
            if (chunk == null) return null;
            int idx = sy - minSectionY;
            if (idx < 0 || idx >= chunk.getSections().length) return null;
            return chunk.getSection(idx);
        }

        /** Snapshot of the live chunks taken on the server thread; the parallel sweep iterates this (never
         * the live map, which stays fixed during the join since chunk load/unload runs on the server thread). */
        private transient List<ChunkRad> snapshot = List.of();
        /** Primitive-keyed view of {@link #snapshot} for the sweeps' neighbour lookups; read-only during the join. */
        private transient Long2ObjectMap<ChunkRad> index = new Long2ObjectOpenHashMap<>();

        // Server-thread pre-pass: build the sections the sweep will touch (reads block state)
        void prepare() {
            // Region workers never settle a read, so hosted every read settles here; host-less only on first use
            if (Regions.hosted()) {
                for (Long key : new ArrayList<>(pendingReads.keySet())) {
                    ChunkRad cr = chunks.get(key);
                    if (cr == null) pendingReads.remove(key);
                    else settle(key, cr);
                }
            }
            snapshot = new ArrayList<>(chunks.values());
            Neighbour[] sides = {new Neighbour(1, 0), new Neighbour(-1, 0), new Neighbour(0, 1), new Neighbour(0, -1)};
            for (ChunkRad cr : snapshot) {
                boolean resolved = false;
                for (int i = 0; i < cr.sections.length; i++) {
                    SectionRad sr = cr.sections[i];
                    if (sr == null || sr.maxDensity <= RAD_EPSILON) continue;
                    // build this section + its 6 neighbours (in loaded chunks) so the parallel sweep can
                    // push radiation into them without any block-state access off-thread.
                    ensureBuilt(cr, i);
                    ensureBuilt(cr, i + 1);
                    ensureBuilt(cr, i - 1);
                    if (!resolved) {
                        for (Neighbour side : sides) side.resolve(cr);
                        resolved = true;
                    }
                    for (Neighbour side : sides) side.ensureBuilt(i);
                }
            }
            // re-snapshot in case building created new frontier chunks
            snapshot = new ArrayList<>(chunks.values());
            index = new Long2ObjectOpenHashMap<>(snapshot.size() * 2);
            for (ChunkRad cr : snapshot) index.put(ChunkPos.pack(cr.cx, cr.cz), cr);
        }

        /**
         * One horizontal neighbour of the chunk {@link #prepare} is at, looked up once per chunk instead of once per
         * section: chunk keys of a square field collide in {@link #chunks}, and those lookups were most of the step.
         * Only the chunk is kept. Its sections are read live, since building one can activate others.
         */
        private final class Neighbour {
            private final int dx, dz;
            private int cx, cz;
            private ChunkRad chunk;
            private boolean absent;

            Neighbour(int dx, int dz) {
                this.dx = dx;
                this.dz = dz;
            }

            void resolve(ChunkRad of) {
                cx = of.cx + dx;
                cz = of.cz + dz;
                chunk = chunks.get(ChunkPos.pack(cx, cz));
                // chunks neither load nor unload while the server thread is in prepare()
                absent = chunk == null && level.getChunkSource().getChunkNow(cx, cz) == null;
            }

            void ensureBuilt(int sectionIndex) {
                if (absent) return;
                if (chunk != null) {
                    WorldRadiationData.this.ensureBuilt(chunk, sectionIndex);
                    return;
                }
                WorldRadiationData.this.ensureBuilt(cx, cz, sectionIndex);
                chunk = chunks.get(ChunkPos.pack(cx, cz));
            }
        }

        private void ensureBuilt(ChunkRad cr, int sectionIndex) {
            if (sectionIndex < 0 || sectionIndex >= cr.sections.length) return;
            SectionRad sr = cr.sections[sectionIndex];
            if (sr == null || !sr.built || sr.dirty) ensureBuilt(cr.cx, cr.cz, sectionIndex);
        }

        private void ensureBuilt(int cx, int cz, int sectionIndex) {
            if (sectionIndex < 0 || sectionIndex >= level.getSectionsCount()) return;
            ChunkRad known = chunks.get(ChunkPos.pack(cx, cz));
            if (known != null) {
                SectionRad built = known.sections[sectionIndex];
                if (built != null && built.built && !built.dirty) return;
            }
            if (level.getChunkSource().getChunkNow(cx, cz) == null) return;
            ChunkRad cr = chunkAt(cx, cz, true);
            SectionRad sr = cr.section(sectionIndex, true);
            if (sr != null) sr.ensureBuilt();
        }

        // Parallel phase: parity-bucketed exchange sweeps and decay, launched on RAD_POOL and joined
        /**
         * One simulation step, mirroring the fork's {@code runExactExchangeSweeps} exactly: the three axis
         * sweeps run in one of <b>6 permutations</b> selected by {@code workEpoch % 6}, with the pass-order
         * flips {@code fx = epoch&1}, {@code fz = epoch&2} (which parity bucket sweeps first per horizontal
         * axis) and {@code yPar = epoch&4} (the Y sweep's starting parity). Then the decay pass
         * ({@code postSweepDecayAndEffects}).
         */
        boolean runParallelSimulation(long epoch) {
            List<ChunkRad> all = snapshot;
            if (all.isEmpty()) return true;

            // A worker can fail after earlier disjoint passes have already changed densities. Keep the
            // whole simulation step transactional so the next gate retries the old state, not a partial
            // step with a misleadingly successful result.
            List<int[]> queuedBefore = new ArrayList<>(destructionQueue);

            try {
                submitJoin(() -> all.parallelStream().forEach(cr -> {
                    for (SectionRad sr : cr.sections) if (sr != null) sr.backUp(epoch);
                }));
                int s = (int) epoch;
                boolean fx = (s & 1) != 0, fz = (s & 2) != 0;
                int yPar = (s & 4) != 0 ? 1 : 0;
                int perm = s % 6;
                if (perm < 0) perm += 6;

                switch (perm) {
                    case 0 -> { sweepAxis(all, Axis.X, fx); sweepAxis(all, Axis.Z, fz); sweepY(all, yPar); }
                    case 1 -> { sweepAxis(all, Axis.X, fx); sweepY(all, yPar); sweepAxis(all, Axis.Z, fz); }
                    case 2 -> { sweepY(all, yPar); sweepAxis(all, Axis.Z, fz); sweepAxis(all, Axis.X, fx); }
                    case 3 -> { sweepY(all, yPar); sweepAxis(all, Axis.X, fx); sweepAxis(all, Axis.Z, fz); }
                    case 4 -> { sweepAxis(all, Axis.Z, fz); sweepAxis(all, Axis.X, fx); sweepY(all, yPar); }
                    default -> { sweepAxis(all, Axis.Z, fz); sweepY(all, yPar); sweepAxis(all, Axis.X, fx); }
                }

                // decay (per-chunk disjoint): postSweepDecayAndEffects.
                double retention = retentionDt();
                submitJoin(() -> all.parallelStream().forEach(cr -> cr.decay(retention)));
                return true;
            } catch (RuntimeException | Error failure) {
                for (ChunkRad cr : all) {
                    for (SectionRad sr : cr.sections) if (sr != null) sr.restore(epoch);
                }
                destructionQueue.clear();
                destructionQueue.addAll(queuedBefore);
                destructionQueueSize.set(queuedBefore.size());
                Constants.LOG.error("[HBM] radiation worker failed; rolled back simulation step", failure);
                return false;
            }
        }

        /**
         * One horizontal axis, two parity passes ({@code flip} reverses which parity goes first, the fork's
         * {@code fx}/{@code fz}). In a pass, only chunks whose {@code cx}/{@code cz} has the given parity
         * exchange with their +axis neighbour, so every chunk is written by at most one pair. The pairs are
         * disjoint and run in parallel with no locking (the fork's parity-bucketing).
         */
        private void sweepAxis(List<ChunkRad> all, Axis axis, boolean flip) {
            for (int pass = 0; pass < 2; pass++) {
                final int p = (flip ? 1 - pass : pass);
                submitJoin(() -> all.parallelStream().forEach(a -> {
                    int coord = (axis == Axis.X) ? a.cx : a.cz;
                    if ((coord & 1) != p) return;
                    ChunkRad b = (axis == Axis.X)
                            ? index.get(ChunkPos.pack(a.cx + 1, a.cz))
                            : index.get(ChunkPos.pack(a.cx, a.cz + 1));
                    if (b == null) return;
                    for (int i = 0; i < a.sections.length; i++) {
                        exchangeFace(a.sections[i], b.sections[i], axis);
                    }
                }));
            }
        }

        /** Y sweep: internal to each chunk, so whole chunks are disjoint and run in parallel.
         * {@code startParity} is the fork's {@code yPar} (which section-index parity exchanges first). */
        private void sweepY(List<ChunkRad> all, int startParity) {
            submitJoin(() -> all.parallelStream().forEach(cr -> cr.exchangeY(startParity)));
        }
    }

    // Per-chunk data: one SectionRad per section that radiation has reached
    static final class ChunkRad {

        final WorldRadiationData world;
        final int cx, cz;
        final SectionRad[] sections;
        /** {@link RadiationPayload#fingerprint} of what the sidecar holds for this chunk, if anything. */
        long storedFingerprint = NOTHING_STORED;

        ChunkRad(WorldRadiationData world, int cx, int cz) {
            this.world = world;
            this.cx = cx;
            this.cz = cz;
            this.sections = new SectionRad[world.level.getSectionsCount()];
        }

        private int index(int worldY) {
            return (worldY >> 4) - world.minSectionY;
        }

        private SectionRad section(int sectionIndex, boolean create) {
            if (sectionIndex < 0 || sectionIndex >= sections.length) return null;
            SectionRad sr = sections[sectionIndex];
            if (sr == null && create) {
                synchronized (sections) {
                    sr = sections[sectionIndex];
                    if (sr == null) sections[sectionIndex] = sr = new SectionRad(world, cx, sectionIndex + world.minSectionY, cz);
                }
            }
            return sr;
        }

        double getDensity(BlockPos pos) {
            SectionRad sr = section(index(pos.getY()), false);
            if (sr == null) return 0D;
            return sr.densityAt(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
        }

        void setDensity(BlockPos pos, double amount) {
            SectionRad sr = section(index(pos.getY()), true);
            if (sr != null) sr.setAt(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, amount);
        }

        void incrementDensity(BlockPos pos, double amount, double max) {
            SectionRad sr = section(index(pos.getY()), true);
            if (sr != null) sr.incrementAt(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, amount, max);
        }

        void markDirty(int worldY) {
            int i = index(worldY);
            if (i >= 0 && i < sections.length && sections[i] != null) sections[i].dirty = true;
        }

        boolean hasRadiation() {
            for (SectionRad sr : sections) if (sr != null && sr.maxDensity > RAD_EPSILON) return true;
            return false;
        }

        /** Y-axis exchange, internal to this chunk (section i and i+1). Two parity passes over the section
         * index so no section is written twice in one pass. This is the vertical analogue of the horizontal
         * parity-bucketing; {@code startParity} is the fork's alternating {@code yPar}. Runs on a pool
         * worker; only this chunk's own sections are touched. */
        void exchangeY(int startParity) {
            for (int pass = 0; pass < 2; pass++) {
                int parity = startParity ^ pass;
                for (int i = parity; i + 1 < sections.length; i += 2) {
                    exchangeFace(sections[i], sections[i + 1], Axis.Y);
                }
            }
        }

        void decay(double retention) {
            for (SectionRad sr : sections) if (sr != null) sr.decay(retention);
        }

        /** Snapshot per-section pocket densities for persistence, or null if empty. */
        double[][] snapshot() {
            double[][] out = null;
            for (int i = 0; i < sections.length; i++) {
                SectionRad sr = sections[i];
                if (sr == null || sr.maxDensity <= RAD_EPSILON) continue;
                if (out == null) out = new double[sections.length][];
                synchronized (sr) { out[i] = sr.density.clone(); }
            }
            return out;
        }

        void applyPending(double[][] pending) {
            for (int i = 0; i < pending.length && i < sections.length; i++) {
                if (pending[i] == null) continue;
                SectionRad sr = section(i, true);
                // Hosted, region workers may have written before the read settled, so the store adds to it
                sr.applyStored(pending[i], Regions.hosted());
            }
        }
    }

    private enum Axis { X, Y, Z }

    /**
     * Exchanges radiation across the positive-{@code axis} face between two sections' pockets. The exact
     * 2-node analytical solution from the old {@code SectionRef.exchangeWith*} family:
     * <pre>
     *   e     = exp(−(area / distSum) · (1/vA + 1/vB) · diffusionDt)
     *   rStar = (ra·(1/vB) + rb·(1/vA)) / (1/vA + 1/vB)      // mass-weighted equilibrium
     *   ra'   = rStar + (ra − rStar)·e ;  rb' likewise
     * </pre>
     * where {@code area} = open block-face pairs between the two pockets on the shared face, and
     * {@code distSum} = both pockets' centre-of-mass distance to that face (uniform full section = 8.0,
     * reproducing the old uniform-uniform {@code UU_E = exp(−diffusionDt/128)} exactly). Pocket pairs are
     * processed sequentially in face-scan discovery order (the old edge-list order), reading fresh
     * densities per pair like the old Gauss–Seidel loops. Rad-resistant walls contribute no area, so
     * sealed pockets never exchange.
     */
    private static void exchangeFace(SectionRad a, SectionRad b, Axis axis) {
        // Runs on a pool worker during the joined parallel phase, so it must NOT touch block state. Sections
        // are pre-built on the server thread in WorldRadiationData.prepare(); skip any that isn't
        // (old: KIND_NONE means no exchange).
        if (a == null || b == null || !a.built || !b.built) return;
        if (a.maxDensity <= RAD_EPSILON && b.maxDensity <= RAD_EPSILON) return;
        if (a.pocketCount == 0 || b.pocketCount == 0) return;

        // Old SectionRef face ordinals for the two sides of the shared +axis face.
        final int faceA, faceB;
        switch (axis) {
            case X -> { faceA = 5; faceB = 4; }   // A's EAST face ↔ B's WEST face
            case Y -> { faceA = 1; faceB = 0; }   // A's UP ↔ B's DOWN
            default -> { faceA = 3; faceB = 2; }  // A's SOUTH ↔ B's NORTH
        }

        // Collect (pa, pb) pairs with their contact areas, in first-discovery face-scan order. Two uniform
        // sections meet in one pair over the whole face, which is what the scan would find.
        int[] pairKeys;
        int[] pairAreas;
        int pairCount = 0;
        if (a.uniform && b.uniform) {
            pairKeys = UNIFORM_PAIR;
            pairAreas = UNIFORM_AREA;
            pairCount = 1;
        } else {
            pairKeys = new int[64];
            pairAreas = new int[64];
            for (int u = 0; u < 16; u++) {
                for (int v = 0; v < 16; v++) {
                    int ia, ib;
                    switch (axis) {
                        case X -> { ia = idx(15, u, v); ib = idx(0, u, v); }
                        case Y -> { ia = idx(u, 15, v); ib = idx(u, 0, v); }
                        default -> { ia = idx(u, v, 15); ib = idx(u, v, 0); }
                    }
                    short pa = a.pocketOf[ia], pb = b.pocketOf[ib];
                    if (pa == WALL || pb == WALL) continue;
                    int key = (pa << 11) | pb;
                    int found = -1;
                    for (int i = 0; i < pairCount; i++) {
                        if (pairKeys[i] == key) { found = i; break; }
                    }
                    if (found >= 0) {
                        pairAreas[found]++;
                    } else {
                        if (pairCount == pairKeys.length) {
                            pairKeys = Arrays.copyOf(pairKeys, pairCount * 2);
                            pairAreas = Arrays.copyOf(pairAreas, pairCount * 2);
                        }
                        pairKeys[pairCount] = key;
                        pairAreas[pairCount] = 1;
                        pairCount++;
                    }
                }
            }
        }
        if (pairCount == 0) return;

        double diffusionDt = diffusionDt();
        boolean changed = false;
        for (int i = 0; i < pairCount; i++) {
            int pa = pairKeys[i] >>> 11, pb = pairKeys[i] & 0x7FF;
            double ra = a.density[pa], rb = b.density[pb];
            if (ra == rb) continue;

            double invVa = 1.0D / a.volume[pa];
            double invVb = 1.0D / b.volume[pb];
            double denomInv = invVa + invVb;
            double distSum = a.faceDist[pa * 6 + faceA] + b.faceDist[pb * 6 + faceB];
            if (distSum <= 0.0D) continue;

            double e = Math.exp(-((pairAreas[i] / distSum) * denomInv * diffusionDt));
            double rStar = (ra * invVb + rb * invVa) / denomInv;

            a.density[pa] = rStar + (ra - rStar) * e;
            b.density[pb] = rStar + (rb - rStar) * e;
            changed = true;
        }
        if (changed) {
            a.recomputeMax();
            b.recomputeMax();
        }
    }

    private static final int[] UNIFORM_PAIR = {0};
    private static final int[] UNIFORM_AREA = {256};

    static int idx(int x, int y, int z) {
        return (y << 8) | (z << 4) | x;
    }

    // Per-section pocket data
    static final class SectionRad {

        final WorldRadiationData world;
        final int cx, sy, cz;

        boolean built;
        volatile boolean dirty;
        /** No wall in the section, so one pocket of all 4096 blocks with every face distance 8. */
        boolean uniform;
        short[] pocketOf;   // 4096, pocket index per block, WALL for rad-resistant
        int pocketCount;
        double[] density;   // per pocket
        int[] volume;       // per pocket
        float[] faceDist;   // per pocket × 6 faces: centre-of-mass distance to the face (old SectionRef)
        double maxDensity;
        /** The densities at the start of step {@link #backupEpoch}, kept between steps to spare the allocation. */
        private double[] backup;
        private long backupEpoch = -1;

        SectionRad(WorldRadiationData world, int cx, int sy, int cz) {
            this.world = world;
            this.cx = cx;
            this.sy = sy;
            this.cz = cz;
        }

        /** False on a region worker for an unbuilt section, since building reads other regions' blocks. */
        private boolean usable() {
            if (built) {
                if (dirty && !Regions.onRegionThread()) ensureBuilt();
                return true;
            }
            if (Regions.onRegionThread()) return false;
            ensureBuilt();
            return true;
        }

        synchronized void ensureBuilt() {
            if (built && !dirty) return;
            dirty = false;
            double[] oldDensity = built ? density : null;
            short[] oldPocketOf = built ? pocketOf : null;
            try {
                build();
            } catch (RuntimeException | Error e) {
                dirty = true;
                throw e;
            }
            // Preserve radiation across a wall-change rebuild by carrying each old pocket's density to the
            // new pocket its first block maps to (best-effort; walls rarely change under active radiation).
            if (oldDensity != null && oldPocketOf != null) {
                double[] carried = new double[pocketCount];
                boolean[] set = new boolean[pocketCount];
                for (int i = 0; i < SECTION_BLOCKS; i++) {
                    short np = pocketOf[i];
                    short op = oldPocketOf[i];
                    if (np == WALL || op == WALL) continue;
                    if (!set[np]) { carried[np] = oldDensity[op]; set[np] = true; }
                }
                density = carried;
                recomputeMax();
            }
        }

        private void build() {
            LevelChunkSection sec = world.section(cx, sy, cz);
            pocketOf = new short[SECTION_BLOCKS];
            if (sec == null || sec.hasOnlyAir() || !sec.maybeHas(RadiationWalls::mayBeWall)) {
                // one pocket covering the whole section (no block in the palette can be a wall). Centre of
                // mass is the exact section centre (7.5), so every face distance is 8.0 (the old code's 8.0d).
                Arrays.fill(pocketOf, (short) 0);
                pocketCount = 1;
                density = density != null && density.length == 1 ? density : new double[] {0D};
                volume = new int[] {SECTION_BLOCKS};
                faceDist = new float[] {8f, 8f, 8f, 8f, 8f, 8f};
                uniform = true;
                built = true;
                return;
            }
            // mark walls
            boolean[] wall = new boolean[SECTION_BLOCKS];
            boolean anyWall = false;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                BlockState state = sec.getBlockState(x, y, z);
                if (RadiationWalls.isWall(world.level, state, cx, sy, cz, x, y, z)) {
                    wall[idx(x, y, z)] = true;
                    anyWall = true;
                }
            }
            uniform = !anyWall;
            // flood fill non-wall blocks into pockets, accumulating each pocket's centre-of-mass sums
            Arrays.fill(pocketOf, WALL);
            int[] stack = new int[SECTION_BLOCKS];
            List<Integer> vols = new ArrayList<>();
            List<long[]> sums = new ArrayList<>(); // per pocket: {sumX, sumY, sumZ}
            short pocket = 0;
            for (int start = 0; start < SECTION_BLOCKS; start++) {
                if (wall[start] || pocketOf[start] != WALL) continue;
                int sp = 0;
                stack[sp++] = start;
                pocketOf[start] = pocket;
                int vol = 0;
                long sx = 0, sy2 = 0, sz = 0;
                while (sp > 0) {
                    int cur = stack[--sp];
                    vol++;
                    int x = cur & 15, y = (cur >> 8) & 15, z = (cur >> 4) & 15;
                    sx += x; sy2 += y; sz += z;
                    if (x > 0) sp = push(stack, sp, idx(x - 1, y, z), wall, pocket);
                    if (x < 15) sp = push(stack, sp, idx(x + 1, y, z), wall, pocket);
                    if (z > 0) sp = push(stack, sp, idx(x, y, z - 1), wall, pocket);
                    if (z < 15) sp = push(stack, sp, idx(x, y, z + 1), wall, pocket);
                    if (y > 0) sp = push(stack, sp, idx(x, y - 1, z), wall, pocket);
                    if (y < 15) sp = push(stack, sp, idx(x, y + 1, z), wall, pocket);
                }
                vols.add(vol);
                sums.add(new long[] {sx, sy2, sz});
                pocket++;
            }
            pocketCount = pocket;
            volume = new int[pocketCount];
            faceDist = new float[pocketCount * 6];
            for (int i = 0; i < pocketCount; i++) {
                int vol = vols.get(i);
                volume[i] = vol;
                long[] s = sums.get(i);
                // Per-pocket centre-of-mass distance to each face. The old SectionRef face ordinals:
                // 0=DOWN, 1=UP, 2=NORTH(-z), 3=SOUTH(+z), 4=WEST(-x), 5=EAST(+x); ±0.5 as in getFaceDist.
                double comX = (double) s[0] / vol, comY = (double) s[1] / vol, comZ = (double) s[2] / vol;
                faceDist[i * 6] = (float) (comY + 0.5D);
                faceDist[i * 6 + 1] = (float) (15.5D - comY);
                faceDist[i * 6 + 2] = (float) (comZ + 0.5D);
                faceDist[i * 6 + 3] = (float) (15.5D - comZ);
                faceDist[i * 6 + 4] = (float) (comX + 0.5D);
                faceDist[i * 6 + 5] = (float) (15.5D - comX);
            }
            density = new double[pocketCount];
            built = true;
        }

        private int push(int[] stack, int sp, int i, boolean[] wall, short pocket) {
            if (!wall[i] && pocketOf[i] == WALL) {
                pocketOf[i] = pocket;
                stack[sp++] = i;
            }
            return sp;
        }

        synchronized void applyStored(double[] stored, boolean add) {
            ensureBuilt();
            for (int p = 0; p < stored.length && p < density.length; p++) density[p] = add ? density[p] + stored[p] : stored[p];
            recomputeMax();
        }

        synchronized double densityAt(int x, int y, int z) {
            if (!usable()) return 0D;
            short p = pocketOf[idx(x, y, z)];
            return p == WALL ? 0D : density[p];
        }

        synchronized void setAt(int x, int y, int z, double amount) {
            if (!usable()) {
                world.deferred.add(() -> setAt(x, y, z, amount));
                return;
            }
            short p = pocketOf[idx(x, y, z)];
            if (p == WALL) return;
            double d = sanitize(amount);
            density[p] = d;
            if (d > maxDensity) maxDensity = d;
            noteActive();
        }

        synchronized void incrementAt(int x, int y, int z, double amount, double max) {
            if (Math.abs(amount) < RAD_EPSILON) return; // fork: increments below epsilon are dropped
            if (!usable()) {
                world.deferred.add(() -> incrementAt(x, y, z, amount, max));
                return;
            }
            short p = pocketOf[idx(x, y, z)];
            if (p == WALL) return;
            double current = density[p];
            if (amount > 0 && current >= max) return;   // fork: at/above max, no-op
            double next = current + amount;
            if (next > max) next = max;
            next = sanitize(next);
            density[p] = next;
            if (next > maxDensity) maxDensity = next;
            noteActive();
        }

        private void noteActive() {
            if (maxDensity > RAD_EPSILON && !world.active.get()) world.active.set(true);
        }

        void decay(double retention) {
            if (!built || maxDensity <= RAD_EPSILON) { maxDensity = 0; return; }
            double max = 0;
            for (int i = 0; i < density.length; i++) {
                double d = sanitize(density[i] * retention);
                density[i] = d;
                if (d > max) max = d;

                // World block decay roll. The fork's postSweep effects: pockets holding >= 5 RAD have a
                // 1-in-100 chance per executed decay step to be queued for surface destruction (the
                // hardcoded fork threshold; RadiationConfig.worldRadThreshold is unused in the NT path
                // there too). Runs on a pool worker. It only queues a numeric key, with no MC access.
                // The fork also rolled fogRad/fogCh rad-fog spawns here; the port's fog is RadiationFog (1.7
                // cadence, read-only), so this numeric pass stays free of MC access.
                if (d >= 5.0D && RadiationConfig.worldRadEffects
                        && ThreadLocalRandom.current().nextInt(100) == 0) {
                    world.queueDestruction(cx, sy, cz, i);
                }
            }
            maxDensity = max;
        }

        void backUp(long epoch) {
            if (density == null) return;
            if (backup == null || backup.length != density.length) backup = new double[density.length];
            System.arraycopy(density, 0, backup, 0, density.length);
            backupEpoch = epoch;
        }

        void restore(long epoch) {
            if (backupEpoch != epoch) return;
            density = backup.clone();
            recomputeMax();
        }

        void recomputeMax() {
            double max = 0;
            if (density != null) for (double d : density) if (d > max) max = d;
            maxDensity = max;
            noteActive();
        }

        static final int SECTION_BLOCKS = 4096;
    }
}
