package com.hbm.explosion;

import com.hbm.Constants;
import com.hbm.config.BombConfig;
import com.hbm.config.GeneralConfig;
import com.hbm.interfaces.IExplosionRay;
import com.hbm.util.ChunkCarver;
import dev.golem.core.world.BlockStorage;
import dev.golem.core.world.Chunks;
import dev.golem.core.world.Compat;
import dev.golem.core.world.Protection;
import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinTask;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * The MK5 crater raytracer: 1.7's {@code ExplosionNukeRayBatched} spiral (2.5&pi;&middot;strength&sup2; rays,
 * each starting with {@code res = strength} and losing {@code pow(masqueradeResistance, 7.5 - fac)} per
 * sample), with the ray phase parallelized.
 *
 * <p><b>Phases:</b>
 * <ol>
 *   <li><b>Chunk acquisition</b> (server thread, time-sliced): seed resident chunks, then request only
 *       chunks reached by rays through bounded loading-only claims. Workers never call {@code Level}
 *       methods and the server thread never waits for generation.</li>
 *   <li><b>Rays</b> (ForkJoin common pool): a coordinator walks the generalized-spiral recurrence
 *       (inherently sequential: each longitude is a prefix sum) and hands direction batches to pool
 *       tasks; each batch marches its rays against the chunk cache into a <em>worker-local</em>
 *       per-chunk {@link BitSet} map, merged by the coordinator. Identical rays/hits to the old
 *       sequential loop, ÷cores wall-clock.</li>
 *   <li><b>Destruction</b> (server thread, time-sliced to the caller's ms budget): walk the bitsets
 *       nearest-chunk-first and clear the blocks, unchanged from the old code.</li>
 * </ol>
 *
 * <p><b>1.7, not 1.12.2:</b> 1.12.2 started rays at 0.3 &times; strength, attenuated by
 * {@code pow(res + 1, 3r / radius) - 1}, rated liquids 0.1 and sandstone 4, rewrote the r = 0 sample to
 * r = 1 (leaving a blind spot under the bomb) and put the spiral's pole on Z. None of that is 1.7, which
 * samples i = 0 .. radius - 1 along a vertical-pole spiral. 1.7 destroyed by re-marching from the origin
 * to each ray's last solid cell; the bitsets here mark the same cells (every solid sample while the ray
 * still had strength).
 *
 * <p>The bit-packing covers the level's real height rather than a fixed 0..255 column. Where the blast's column
 * keeps its blocks outside the chunk sections ({@link BlockStorage}, Earth Platform), rays and destruction go through
 * {@code Level} on the server thread, a tick budget at a time, and rays stop at unloaded blocks.
 * Not carried: the 1.12.2 {@code isWarDim} gate and DDA algorithms (neither is 1.7) and the mid-explosion
 * NBT save of in-flight state (a blast interrupted by a save restarts).
 */
public class ExplosionNukeRayBatched implements IExplosionRay {

    protected static final BlockState AIR = Blocks.AIR.defaultBlockState();
    /** Notify clients, skip neighbour shape updates, suppress drops, fast bulk clearing. */
    protected static final int CLEAR_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    /** Directions per pool task in the ray phase. */
    protected static final int RAY_BATCH = 4096;
    /** Maximum chunks being generated concurrently per common-pool worker. */
    protected static final int LOAD_WINDOW_PER_WORKER = 48;
    protected static final int MAX_LOAD_WINDOW = 512;

    /**
     * Destroyed blocks, as one bitset per chunk keyed by packed chunk position.
     *
     * <p>Long-keyed, not {@code ChunkPos}-keyed: {@link #setBit} runs once per destroyed block, millions
     * of times for a Fat Man, and a {@code ChunkPos} key allocates on every one of them.
     */
    protected final Long2ObjectOpenHashMap<BitSet> perChunk = new Long2ObjectOpenHashMap<>();
    protected long[] orderedChunks = new long[0];
    protected int orderedIndex = 0;
    protected volatile boolean isContained = true;
    protected final int posX;
    protected final int posY;
    protected final int posZ;
    protected final Level world;

    protected final int strength;
    protected final int radius;

    /** Inclusive column bounds for this level, used for both the y range test and the bit packing. */
    protected final int minY;
    protected final int maxY;
    /** Reads and writes through {@code Level} on the server thread instead of chunk sections. */
    protected final boolean viaLevel;

    /** The spiral recurrence's state: next point's angles and its 1-based number. */
    protected double gspX = Math.PI;
    protected double gspY = 0.0;
    protected int gspNum = 1;

    protected final int gspNumMax;

    protected volatile boolean isAusf3Complete = false;
    protected volatile boolean cancelled = false;
    protected UUID detonator;
    protected Protection.Gate gate = Protection.Gate.OPEN;

    // Prefetch state (server thread only)
    protected final AtomicReferenceArray<LevelChunk> chunkCache;
    protected final int chunkMinX, chunkMinZ, chunkSpan;

    /**
     * Rays stopped at an unloaded chunk, grouped by that chunk as
     * {@code (vx, vy, vz, strength, r, pass)} sextuples.
     *
     * <p>The strength and step index travel with the direction so a resumed ray continues from where it
     * stopped instead of re-walking its prefix. Every successful resume either terminates the finite ray
     * or advances it through at least one newly cached chunk.
     */
    protected final Long2ObjectOpenHashMap<DoubleArrayList> waitingRays =
            new Long2ObjectOpenHashMap<>();
    /** Resumed-ray batches whose required chunk is resident, awaiting a bounded worker slot. */
    protected final ArrayDeque<double[]> readyResumeBatches = new ArrayDeque<>();
    /** Resumed-ray workers currently running. Server thread owns the list. */
    protected final List<CompletableFuture<BatchResult>> resumeJobs = new ArrayList<>();

    /** Doubles per parked ray: direction (3), accumulated strength, stopped step, and pass number. */
    protected static final int PARK_STRIDE = 6;
    /** Chunk keys with waiters that have not been claimed yet. */
    protected final LongOpenHashSet missedChunks =
            new LongOpenHashSet();
    /** Requested chunks that have not reached FULL/resident state yet. */
    protected final LongOpenHashSet awaitingChunks =
            new LongOpenHashSet();
    /** Loading-only claims retained until their chunks are no longer needed by this blast. */
    protected final LongOpenHashSet heldChunks =
            new LongOpenHashSet();
    protected int maxRayPasses = 1;
    protected int residentChunksSeeded = 0;
    protected int chunksLoadedOnDemand = 0;
    protected int peakAwaitingChunks = 0;
    protected int peakHeldChunks = 0;
    protected int chunkWaitTicks = 0;
    protected long chunkWaitStartedAt = 0;
    protected long chunkWaitWallMs = 0;

    protected CompletableFuture<Void> rayJob;
    protected boolean initialRayComplete;
    protected final AtomicLong resumedRayCpuNanos = new AtomicLong();
    protected volatile boolean failed;
    protected int rayPipelineTicks;
    /** Immutable attenuation tables, copy-on-write published to all ray workers. */
    protected volatile AttenuationTable[] attenuationTables = new AttenuationTable[0];
    /** Test seam: force resident chunks through the waiter path without unloading the world. */
    protected boolean deferAlternateResidentChunksForTest;

    // Instrumentation: where the wall-clock actually goes
    protected final long createdAt = System.currentTimeMillis();
    protected long prefetchMs;
    protected long rayWallMs;
    protected long rayPhaseWallMs;
    protected long rayStartedAt;
    protected long destructionMs;
    protected int blocksDestroyed;
    protected int destructionTicks;

    public ExplosionNukeRayBatched(Level world, int x, int y, int z, int strength, int radius) {
        if (radius <= 0) throw new IllegalArgumentException("Nuclear crater radius must be positive");
        this.world = world;
        this.posX = x;
        this.posY = y;
        this.posZ = z;
        this.strength = strength;
        this.radius = radius;
        this.viaLevel = !BlockStorage.inSections(world, x, z);
        // No ray reaches past the radius, so a level path's bitsets need only that band of its much taller range.
        this.minY = viaLevel ? Math.max(BlockStorage.minY(world, x, z), y - radius - 1) : world.getMinY();
        this.maxY = viaLevel ? Math.min(BlockStorage.maxY(world, x, z), y + radius + 1) : world.getMaxY();

        // Total number of points on the spiral sphere.
        this.gspNumMax = (int) (2.5 * Math.PI * Math.pow(this.strength, 2));

        // Every chunk a ray of length radius+1 can touch.
        int chunkRadius = (radius >> 4) + 2;
        this.chunkMinX = (posX >> 4) - chunkRadius;
        this.chunkMinZ = (posZ >> 4) - chunkRadius;
        this.chunkSpan = chunkRadius * 2 + 1;
        this.chunkCache = new AtomicReferenceArray<>(chunkSpan * chunkSpan);
    }

    // Phases

    @Override
    public void update(int processTimeMs) {
        if (cancelled) return;
        if (failed) {
            cancel();
            return;
        }

        if (isAusf3Complete) {
            destructionTick(processTimeMs);
            return;
        }

        if (viaLevel) {
            levelRayTick(processTimeMs);
            return;
        }

        if (rayJob == null) {
            // Initial pass. Only chunks already resident are seeded, see seedResidentChunks.
            long t0 = System.currentTimeMillis();
            seedResidentChunks();
            prefetchMs += System.currentTimeMillis() - t0;
            rayStartedAt = System.currentTimeMillis();
            startInitialRayJob();
            return;
        }

        if (!initialRayComplete) {
            if (!rayJob.isDone()) return;
            try {
                rayJob.join();
            } catch (Exception e) {
                Constants.LOG.error("[NUKE] initial crater ray phase failed; aborting this blast", e);
                fail();
                return;
            }
            initialRayComplete = true;
        }

        if (!harvestResumeJobs()) return;
        long t0 = System.currentTimeMillis();
        resolveMissesTick(processTimeMs);
        prefetchMs += System.currentTimeMillis() - t0;
        submitReadyResumeJobs();

        rayPipelineTicks++;
        if (GeneralConfig.logDiagnostics() && rayPipelineTicks % 200 == 0) {
            Constants.LOG.info("[NUKE] ray pipeline waiting: {} waiter chunks, {} unclaimed misses, "
                            + "{} awaiting chunks, {} ready batches, {} running batches, max pass {}",
                    waitingRays.size(), missedChunks.size(), awaitingChunks.size(),
                    readyResumeBatches.size(), resumeJobs.size(), maxRayPasses);
        }

        if (resumeJobs.isEmpty() && readyResumeBatches.isEmpty() && waitingRays.isEmpty()
                && missedChunks.isEmpty() && awaitingChunks.isEmpty()) {
            finishRayPhase();
        }
    }

    /**
     * Seeds {@link #chunkCache} with the chunks that are <b>already in memory</b>, and nothing else.
     *
     * <p>Walking the whole blast square with {@code world.getChunk} would load and, past the edge of what
     * is loaded, <b>generate</b> up to 625 chunks for a Fat Man on the server thread before a single block
     * is destroyed, and the cost is unbounded when terrain has to be generated. Neither 1.12.2 nor the fork
     * does this: they touch chunks as rays reach them.
     *
     * <p>{@code getChunkNow} never loads or generates, so this is a few hundred map lookups. Chunks the
     * rays need but nobody has loaded are discovered during the march and fetched by
     * {@link #resolveMissesTick}.
     */
    protected void seedResidentChunks() {
        if (!(world instanceof ServerLevel server)) return;
        int total = chunkSpan * chunkSpan;
        for (int i = 0; i < total; i++) {
            int cx = chunkMinX + i % chunkSpan;
            int cz = chunkMinZ + i / chunkSpan;
            LevelChunk chunk = server.getChunkSource().getChunkNow(cx, cz);
            if (chunk != null) {
                if (deferAlternateResidentChunksForTest && (((cx - chunkMinX) + (cz - chunkMinZ)) & 1) == 0) {
                    continue;
                }
                claimChunk(server, ChunkPos.pack(cx, cz));
                cacheChunk(ChunkPos.pack(cx, cz), chunk);
                residentChunksSeeded++;
            }
        }
    }

    /**
     * Server-thread, time-sliced requesting of the chunks the last ray round asked for. Returns true
     * when every requested chunk is resident and in the cache.
     *
     * <p>No call here waits for generation. Loading-only tickets start bounded background work and
     * {@code getChunkNow} harvests completed chunks on later server ticks; a synchronous
     * {@code world.getChunk} would stall one tick for tens of seconds on a large blast.
     */
    /** Ticks with claimed chunks pending and none arriving before the server thread runs chunk work itself. */
    protected static final int STALL_TICKS = 40;
    protected int awaitingStallTicks;

    protected boolean resolveMissesTick(int processTimeMs) {
        if (!(world instanceof ServerLevel server)) return true;

        long deadline = System.nanoTime() + processTimeMs * 1_000_000L;

        // First harvest requests that completed since the previous tick.
        var awaiting = awaitingChunks.iterator();
        int harvested = 0;
        // A server with no idle time between ticks (1.20.1 GameTests) never runs the chunk system's own work, so
        // claims stall; run it within this tick's budget rather than waiting on a chunk, which can be endless.
        if (awaitingStallTicks >= STALL_TICKS) {
            if (awaitingStallTicks == STALL_TICKS) {
                Constants.LOG.warn("[NUKE] {} claimed chunks unanswered for {} ticks; running chunk work each tick",
                        awaitingChunks.size(), awaitingStallTicks);
            }
            Chunks.runPending(server, deadline);
        }
        while (awaiting.hasNext()) {
            long key = awaiting.nextLong();
            LevelChunk chunk = server.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key));
            if (chunk == null) continue;
            cacheChunk(key, chunk);
            awaiting.remove();
            chunksLoadedOnDemand++;
            queueWaitingRays(key);
            if ((++harvested & 63) == 0 && System.nanoTime() >= deadline) break;
        }

        // Keep a deep but bounded generation pipeline. Resident chunks free a slot immediately while
        // their loading-only claim remains held for later ray/destruction access.
        int loadWindow = Math.min(MAX_LOAD_WINDOW,
                Math.max(32, ForkJoinPool.commonPool().getParallelism() * LOAD_WINDOW_PER_WORKER));
        int handled = 0;
        while (awaitingChunks.size() < loadWindow && !missedChunks.isEmpty()) {
            long key = missedChunks.iterator().nextLong();
            missedChunks.remove(key);
            if (chunkCacheIndex(key) < 0) {
                Constants.LOG.error("[NUKE] ray requested chunk [{}, {}] outside cache square [{}, {}] span {}",
                        ChunkPos.getX(key), ChunkPos.getZ(key), chunkMinX, chunkMinZ, chunkSpan);
                fail();
                return false;
            }
            if (cachedChunk(key) != null) {
                queueWaitingRays(key);
                continue;
            }
            LevelChunk resident = server.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key));
            if (resident != null) {
                claimChunk(server, key);
                cacheChunk(key, resident);
                chunksLoadedOnDemand++;
                queueWaitingRays(key);
                continue;
            }
            claimChunk(server, key);
            awaitingChunks.add(key);
            if (awaitingChunks.size() > peakAwaitingChunks) peakAwaitingChunks = awaitingChunks.size();
            if ((++handled & 63) == 0 && System.nanoTime() >= deadline) break;
        }

        if (missedChunks.isEmpty() && awaitingChunks.isEmpty()) {
            if (chunkWaitStartedAt != 0) {
                chunkWaitWallMs += System.currentTimeMillis() - chunkWaitStartedAt;
                chunkWaitStartedAt = 0;
            }
            awaitingStallTicks = 0;
            return true;
        }
        // Once tripped, keep running chunk work until every claim has arrived.
        awaitingStallTicks = harvested > 0 && awaitingStallTicks < STALL_TICKS ? 0 : awaitingStallTicks + 1;
        if (chunkWaitStartedAt == 0) chunkWaitStartedAt = System.currentTimeMillis();
        chunkWaitTicks++;
        return false;
    }

    /** Starts the one generalized-spiral pass. Parked rays resume independently afterward. */
    protected void startInitialRayJob() {
        rayJob = CompletableFuture.runAsync(() -> {
            long t0 = System.currentTimeMillis();
            computeInitialRays();
            rayWallMs += System.currentTimeMillis() - t0;
        }, ForkJoinPool.commonPool());
    }

    protected void queueWaitingRays(long chunkKey) {
        DoubleArrayList waiting = waitingRays.remove(chunkKey);
        if (waiting == null || waiting.isEmpty()) return;
        double[] rays = waiting.toDoubleArray();
        int batchLength = RAY_BATCH * PARK_STRIDE;
        for (int off = 0; off < rays.length; off += batchLength) {
            int len = Math.min(batchLength, rays.length - off);
            readyResumeBatches.addLast(off == 0 && len == rays.length
                    ? rays : Arrays.copyOfRange(rays, off, off + len));
        }
    }

    protected void submitReadyResumeJobs() {
        int maxJobs = Math.max(1, ForkJoinPool.commonPool().getParallelism() * 2 + 1);
        while (resumeJobs.size() < maxJobs && !readyResumeBatches.isEmpty()) {
            double[] batch = readyResumeBatches.removeFirst();
            resumeJobs.add(CompletableFuture.supplyAsync(() -> {
                long t0 = System.nanoTime();
                try {
                    return marchResumed(batch, batch.length / PARK_STRIDE);
                } finally {
                    resumedRayCpuNanos.addAndGet(System.nanoTime() - t0);
                }
            }, ForkJoinPool.commonPool()));
        }
    }

    protected boolean harvestResumeJobs() {
        for (int i = resumeJobs.size() - 1; i >= 0; i--) {
            CompletableFuture<BatchResult> job = resumeJobs.get(i);
            if (!job.isDone()) continue;
            resumeJobs.remove(i);
            try {
                mergeResult(job.join());
            } catch (Exception e) {
                Constants.LOG.error("[NUKE] resumed crater ray batch failed; aborting this blast", e);
                fail();
                return false;
            }
        }
        return true;
    }

    /**
     * The ray-phase coordinator (runs on a pool thread): walks the gsp recurrence sequentially (the
     * longitude is a running prefix sum, so it cannot be split), batching directions for pool tasks and
     * merging their worker-local hit maps into {@link #perChunk}. Sets {@link #isAusf3Complete} last:
     * the volatile write publishes the maps to the server thread.
     */
    protected void computeInitialRays() {
        ForkJoinPool pool = ForkJoinPool.commonPool();
        int maxPending = pool.getParallelism() * 2 + 1;
        ArrayDeque<ForkJoinTask<BatchResult>> pending = new ArrayDeque<>();
        try {
            while (gspNum <= gspNumMax && !cancelled && !failed) {
                int count = Math.min(RAY_BATCH, gspNumMax - gspNum + 1);
                double[] dirs = new double[count * 3];
                nextDirections(dirs, count);

                double[] batch = dirs;
                int batchCount = count;
                pending.addLast(pool.submit(() -> marchBatch(batch, batchCount)));

                if (pending.size() >= maxPending) {
                    mergeResult(pending.removeFirst().join());
                }
            }

            while (!pending.isEmpty()) {
                mergeResult(pending.removeFirst().join());
            }
        } catch (RuntimeException | Error error) {
            markFailed();
            while (!pending.isEmpty()) {
                try {
                    pending.removeFirst().join();
                } catch (RuntimeException | Error ignored) {
                    // Drain every child; failed makes queued/running work stop cooperatively.
                }
            }
            throw error;
        }
    }

    /** Fills {@code dirs} with the spiral's next {@code count} directions as (x, y, z) triples. */
    protected void nextDirections(double[] dirs, int count) {
        for (int i = 0; i < count; i++) {
            // 1.7 getSpherical2cartesian: dx = sin X cos Y, dy = cos X, dz = sin X sin Y (the spiral's
            // pole is vertical; 1.12.2 put it on Z)
            // The spiral's last point has gspY = NaN (1 / sqrt(1 - hk^2) at hk = 1) and sin X = 0; 1.7
            // multiplied 0 * NaN = NaN and floored it to 0, so its last ray marched up the world's
            // x = 0, z = 0 column, however far away the bomb was. Here that ray stays vertical over the blast.
            double sinX = Math.sin(gspX);
            dirs[i * 3] = sinX == 0.0D ? 0.0D : sinX * Math.cos(gspY);
            dirs[i * 3 + 1] = Math.cos(gspX);
            dirs[i * 3 + 2] = sinX == 0.0D ? 0.0D : sinX * Math.sin(gspY);

            // Advance the recurrence (old generateGspUp).
            if (gspNum < gspNumMax) {
                int k = gspNum + 1;
                double hk = -1.0 + 2.0 * (k - 1.0) / (gspNumMax - 1.0);
                gspX = Math.acos(hk);
                gspY = (gspY + 3.6 / Math.sqrt(gspNumMax) / Math.sqrt(1.0 - hk * hk)) % (Math.PI * 2);
            } else {
                gspX = 0.0;
                gspY = 0.0;
            }
            gspNum++;
        }
    }

    /** The level path's ray phase: as many rays as fit in the tick budget, on the server thread. */
    protected void levelRayTick(int processTimeMs) {
        long start = System.currentTimeMillis();
        if (rayStartedAt == 0) rayStartedAt = start;
        Long2ObjectOpenHashMap<BitSet> hits = new Long2ObjectOpenHashMap<>();
        Long2ObjectOpenHashMap<DoubleArrayList> waiters = new Long2ObjectOpenHashMap<>();
        MutableBlockPos pos = new MutableBlockPos();
        int[] maxPass = {1};
        double[] dir = new double[3];
        while (gspNum <= gspNumMax && !cancelled && System.currentTimeMillis() < start + processTimeMs) {
            for (int i = 0; i < 64 && gspNum <= gspNumMax; i++) {
                nextDirections(dir, 1);
                marchOne(dir[0], dir[1], dir[2], strength, 0, 1, hits, waiters, maxPass, pos);
            }
        }
        mergeResult(new BatchResult(hits, waiters, maxPass[0]));
        rayWallMs += System.currentTimeMillis() - start;
        if (gspNum > gspNumMax) finishRayPhase();
    }

    /** One batch's findings: blocks to destroy and rays grouped by the chunk they need next. */
    protected record BatchResult(Long2ObjectOpenHashMap<BitSet> hits,
                               Long2ObjectOpenHashMap<DoubleArrayList> waiters,
                               int maxPass) {}

    protected record AttenuationTable(int resistanceBits, double[] values) {}

    protected synchronized void mergeResult(BatchResult result) {
        if (cancelled) return;
        for (Long2ObjectMap.Entry<BitSet> e : result.hits().long2ObjectEntrySet()) {
            perChunk.merge(e.getLongKey(), e.getValue(), (a, b) -> { a.or(b); return a; });
        }
        for (Long2ObjectMap.Entry<DoubleArrayList> e
                : result.waiters().long2ObjectEntrySet()) {
            long key = e.getLongKey();
            DoubleArrayList existing = waitingRays.get(key);
            if (existing == null) waitingRays.put(key, e.getValue());
            else existing.addAll(e.getValue());
            missedChunks.add(key);
        }
        if (result.maxPass() > maxRayPasses) maxRayPasses = result.maxPass();
    }

    protected synchronized void finishRayPhase() {
        if (isAusf3Complete) return;
        long t0 = System.currentTimeMillis();
        if (!viaLevel && world instanceof ServerLevel server) {
            // A chunk that was resident during ray tracing can otherwise unload before destruction.
            // Retain every hit chunk so the destruction phase also remains strictly non-blocking.
            for (long key : perChunk.keySet()) claimChunk(server, key);

            // Chunks traversed by rays but containing no hit never participate in destruction.
            var held = heldChunks.iterator();
            while (held.hasNext()) {
                long key = held.nextLong();
                if (perChunk.containsKey(key)) continue;
                held.remove();
                Chunks.releaseForLoading(server, ChunkPos.getX(key), ChunkPos.getZ(key));
            }
        }
        prefetchMs += System.currentTimeMillis() - t0;
        rayPhaseWallMs = System.currentTimeMillis() - rayStartedAt;
        orderChunks();
        isAusf3Complete = true;
        if (perChunk.isEmpty()) {
            releaseAllChunks();
            logSummary();
        }
    }

    protected void fail() {
        markFailed();
        cancel();
    }

    protected synchronized boolean markFailed() {
        if (failed) return false;
        failed = true;
        return true;
    }

    public boolean hasFailed() {
        return failed;
    }

    /** Forces half the resident cache through the event-driven resume path for full-hit-set tests. */
    public void deferAlternateResidentChunksForTest() {
        if (rayJob != null) throw new IllegalStateException("ray phase already started");
        deferAlternateResidentChunksForTest = true;
    }

    /** Whether ray tracing, but not necessarily destruction, has completed. */
    public boolean isRayPhaseComplete() {
        return isAusf3Complete;
    }

    /** Exact relative per-chunk bitset comparison used to prove scheduler equivalence. */
    public boolean hasSameHitsRelativeTo(ExplosionNukeRayBatched other) {
        if (!isAusf3Complete || !other.isAusf3Complete || perChunk.size() != other.perChunk.size()) return false;
        int thisX = posX >> 4, thisZ = posZ >> 4;
        int otherX = other.posX >> 4, otherZ = other.posZ >> 4;
        for (Long2ObjectMap.Entry<BitSet> entry : perChunk.long2ObjectEntrySet()) {
            int relativeX = ChunkPos.getX(entry.getLongKey()) - thisX;
            int relativeZ = ChunkPos.getZ(entry.getLongKey()) - thisZ;
            BitSet otherBits = other.perChunk.get(ChunkPos.pack(otherX + relativeX, otherZ + relativeZ));
            if (!entry.getValue().equals(otherBits)) return false;
        }
        return true;
    }

    protected int chunkCacheIndex(long key) {
        int localX = ChunkPos.getX(key) - chunkMinX;
        int localZ = ChunkPos.getZ(key) - chunkMinZ;
        if (localX < 0 || localX >= chunkSpan || localZ < 0 || localZ >= chunkSpan) return -1;
        return localZ * chunkSpan + localX;
    }

    protected LevelChunk cachedChunk(long key) {
        int index = chunkCacheIndex(key);
        return index < 0 ? null : chunkCache.get(index);
    }

    protected void cacheChunk(long key, LevelChunk chunk) {
        int index = chunkCacheIndex(key);
        if (index >= 0) chunkCache.set(index, chunk);
    }

    protected void claimChunk(ServerLevel server, long key) {
        if (!heldChunks.add(key)) return;
        Chunks.claimForLoading(server, ChunkPos.getX(key), ChunkPos.getZ(key));
        if (heldChunks.size() > peakHeldChunks) peakHeldChunks = heldChunks.size();
    }

    protected void releaseChunk(long key) {
        if (!(world instanceof ServerLevel server) || !heldChunks.remove(key)) return;
        Chunks.releaseForLoading(server, ChunkPos.getX(key), ChunkPos.getZ(key));
    }

    protected void releaseAllChunks() {
        if (world instanceof ServerLevel server) {
            for (long key : heldChunks) {
                Chunks.releaseForLoading(server, ChunkPos.getX(key), ChunkPos.getZ(key));
            }
        }
        heldChunks.clear();
        awaitingChunks.clear();
        missedChunks.clear();
        waitingRays.clear();
        readyResumeBatches.clear();
        resumeJobs.clear();
    }

    /** Nearest-chunk-first, so the crater opens from the middle outwards like the original. */
    protected void orderChunks() {
        int chunkX = posX >> 4;
        int chunkZ = posZ >> 4;
        long[] keys = perChunk.keySet().toLongArray();
        // Sort by (distance, index) packed into one long: no comparator object, no boxing.
        long[] sortKeys = new long[keys.length];
        for (int i = 0; i < keys.length; i++) {
            int dist = Math.abs(chunkX - ChunkPos.getX(keys[i])) + Math.abs(chunkZ - ChunkPos.getZ(keys[i]));
            sortKeys[i] = ((long) dist << 32) | i;
        }
        Arrays.sort(sortKeys);
        orderedChunks = new long[keys.length];
        for (int i = 0; i < keys.length; i++) orderedChunks[i] = keys[(int) sortKeys[i]];
        orderedIndex = 0;
    }

    /** Marches one batch of ray directions against the read-only chunk cache. Pool-thread only. */
    protected BatchResult marchBatch(double[] dirs, int count) {
        Long2ObjectOpenHashMap<BitSet> hits = new Long2ObjectOpenHashMap<>();
        Long2ObjectOpenHashMap<DoubleArrayList> waiters = new Long2ObjectOpenHashMap<>();
        MutableBlockPos pos = new MutableBlockPos();
        int[] maxPass = {1};

        for (int i = 0; i < count && !cancelled && !failed; i++) {
            // 1.7 collectTip: float res = strength
            marchOne(dirs[i * 3], dirs[i * 3 + 1], dirs[i * 3 + 2], strength, 0, 1,
                    hits, waiters, maxPass, pos);
        }
        return new BatchResult(hits, waiters, maxPass[0]);
    }

    /** Re-marches rays that parked, each resuming from its own stored strength and step. */
    protected BatchResult marchResumed(double[] rays, int count) {
        Long2ObjectOpenHashMap<BitSet> hits = new Long2ObjectOpenHashMap<>();
        Long2ObjectOpenHashMap<DoubleArrayList> waiters = new Long2ObjectOpenHashMap<>();
        MutableBlockPos pos = new MutableBlockPos();
        int[] maxPass = {1};

        for (int i = 0; i < count && !cancelled && !failed; i++) {
            int base = i * PARK_STRIDE;
            marchOne(rays[base], rays[base + 1], rays[base + 2],
                    (float) rays[base + 3], (int) rays[base + 4], (int) rays[base + 5],
                    hits, waiters, maxPass, pos);
        }
        return new BatchResult(hits, waiters, maxPass[0]);
    }

    /** One ray, from step {@code startR} with {@code startStrength} left. Pool-thread only. */
    protected void marchOne(double vx, double vy, double vz, float startStrength, int startR, int rayPass,
                           Long2ObjectOpenHashMap<BitSet> hits,
                           Long2ObjectOpenHashMap<DoubleArrayList> waiters,
                           int[] maxPass,
                           MutableBlockPos pos) {
        {
            float rayStrength = startStrength;
            // A ray crosses ~16 cells per chunk, so the lookup is the same one over and over. Holding the
            // last (key, chunk) turns a hash probe per sampled block into a long compare.
            long lastKey = Long.MIN_VALUE;
            LevelChunk lastChunk = null;
            int lastResistanceBits = 0;
            double[] lastAttenuation = null;

            // 1.7 collectTip: samples i = 0, 1, 2, ... and stops after i = length - 1 (its
            // "i + 1 >= this.length" break). 1.7 also cast each sample point to float before flooring,
            // which only moves samples far from the world origin (a float's step is 1/64 block beyond
            // 131,072); the port keeps doubles so a crater does not depend on where it was dropped.
            for (int r = startR; r < radius && !cancelled && !failed; r++) {

                int iY = (int) Math.floor(posY + (vy * r));
                if (iY < minY || iY > maxY) {
                    isContained = false;
                    break;
                }

                int iX = (int) Math.floor(posX + (vx * r));
                int iZ = (int) Math.floor(posZ + (vz * r));

                BlockState blockState;
                if (viaLevel) {
                    pos.set(iX, iY, iZ);
                    if (!world.isLoaded(pos)) {
                        isContained = false;
                        break;
                    }
                    blockState = world.getBlockState(pos);
                } else {
                    long chunkKey = ChunkPos.pack(iX >> 4, iZ >> 4);
                    LevelChunk chunk;
                    if (chunkKey == lastKey) {
                        chunk = lastChunk;
                    } else {
                        chunk = cachedChunk(chunkKey);
                        lastKey = chunkKey;
                        lastChunk = chunk;
                    }
                    if (chunk == null) {
                        if (chunkCacheIndex(chunkKey) < 0) {
                            if (markFailed()) {
                                Constants.LOG.error("[NUKE] ray at [{}, {}, {}] requested out-of-cache chunk [{}, {}] "
                                                + "from origin [{}, {}, {}], r={}, pass={}",
                                        iX, iY, iZ, iX >> 4, iZ >> 4, posX, posY, posZ, r, rayPass);
                            }
                            break;
                        }
                        // Nobody has this chunk in memory. Park the ray rather than treat unloaded terrain as
                        // vacuum (which is what the old code did, letting a blast punch through un-generated
                        // ground); the server thread loads it and resumes only this chunk's waiters.
                        int nextPass = rayPass + 1;
                        DoubleArrayList parked = waiters.computeIfAbsent(
                                chunkKey, ignored -> new DoubleArrayList());
                        parked.add(vx);
                        parked.add(vy);
                        parked.add(vz);
                        parked.add(rayStrength);
                        parked.add(r);
                        parked.add(nextPass);
                        if (nextPass > maxPass[0]) maxPass[0] = nextPass;
                        break;
                    }
                    blockState = chunk.getBlockState(pos.set(iX, iY, iZ));
                }

                boolean air = blockState.isAir();
                if (!air) {
                    // One resistance read, used for both the indestructible test and the attenuation.
                    float resistance = blockState.getBlock().getExplosionResistance();
                    if (resistance >= 2_000_000) break;

                    // 1.7: liquids are not attenuated at all (but are still destroyed)
                    if (!blockState.liquid()) {
                        float effectiveResistance = nukeResistance(blockState, resistance);
                        int resistanceBits = Float.floatToRawIntBits(effectiveResistance);
                        if (lastAttenuation == null || resistanceBits != lastResistanceBits) {
                            lastResistanceBits = resistanceBits;
                            lastAttenuation = attenuationTable(resistanceBits).values();
                        }
                        // float -= double, exactly 1.7's "res -= Math.pow(...)"
                        rayStrength -= lastAttenuation[r];
                    }
                }
                // Air is skipped above rather than run through the maths: its resistance is 0, so the
                // attenuation term is pow(0, k) = 0 exactly (k >= 0.5). Most cells a big blast samples
                // are air, and this is a Math.pow plus two virtual calls per cell.

                if (rayStrength > 0) {
                    if (!air) {
                        // All-air chunks don't need to be buffered at all.
                        setBit(hits, iX, iY, iZ);
                    }
                    if (r >= radius - 1) {
                        isContained = false;
                    }
                } else {
                    break;
                }
            }
        }
    }

    protected void setBit(Long2ObjectOpenHashMap<BitSet> map, int x, int y, int z) {
        long key = ChunkPos.pack(x >> 4, z >> 4);
        BitSet hitPositions = map.get(key);
        if (hitPositions == null) {
            hitPositions = new BitSet((maxY - minY + 1) << 8);
            map.put(key, hitPositions);
        }
        hitPositions.set(((maxY - y) << 8) + ((x & 15) << 4) + (z & 15));
    }

    /**
     * 1.7 {@code masqueradeResistance}: sandstone (all three 1.7 metas) counts as stone, obsidian as
     * three stones (vanilla obsidian resists 1200, and obsidian blast-bunkers would survive a direct
     * nuke). Liquids never reach this: 1.7 does not attenuate them.
     */
    public static float getNukeResistance(BlockState blockState) {
        return nukeResistance(blockState, blockState.getBlock().getExplosionResistance());
    }

    /** As above, for callers that already read the block's resistance and should not read it twice. */
    protected static float nukeResistance(BlockState blockState, float resistance) {
        Block b = blockState.getBlock();
        if (b == Blocks.SANDSTONE || b == Blocks.CHISELED_SANDSTONE || b == Blocks.CUT_SANDSTONE) {
            return Blocks.STONE.getExplosionResistance();
        }
        if (b == Blocks.OBSIDIAN) return Blocks.STONE.getExplosionResistance() * 3;
        return resistance;
    }

    protected AttenuationTable attenuationTable(int bits) {
        AttenuationTable[] tables = attenuationTables;
        for (AttenuationTable table : tables) {
            if (table.resistanceBits() == bits) return table;
        }
        return installAttenuationTable(bits);
    }

    /*
     * StrictMath, not Math: Math.pow is a JIT intrinsic whose last ulp differs between JDKs (17 on the
     * 1.20.1 nodes, 25 on 26.1), and a ray dies on a threshold, so ulps moved the r=64 benchmark's
     * destroyed count by 7% between nodes. fdlibm is bit-identical everywhere.
     */
    protected synchronized AttenuationTable installAttenuationTable(int resistanceBits) {
        for (AttenuationTable table : attenuationTables) {
            if (table.resistanceBits() == resistanceBits) return table;
        }
        float resistance = Float.intBitsToFloat(resistanceBits);
        AttenuationTable table = new AttenuationTable(resistanceBits,
                buildAttenuationTable(resistance, strength, radius));
        AttenuationTable[] expanded = Arrays.copyOf(attenuationTables, attenuationTables.length + 1);
        expanded[expanded.length - 1] = table;
        attenuationTables = expanded;
        return table;
    }

    /**
     * 1.7 collectTip's per-sample term, {@code Math.pow(masqueradeResistance(block), 7.5D - fac)} with
     * {@code fac = (100 - i / length * 100) * 0.07} and {@code length = ceil(strength)} (twice the radius
     * for an MK5, so the exponent runs 0.5 .. 4). Kept as doubles so {@code float -= double} rounds once,
     * as 1.7 did.
     */
    protected static double[] buildAttenuationTable(float resistance, int strength, int radius) {
        double[] values = new double[radius];
        int length = (int) Math.ceil(strength);
        for (int i = 0; i < radius; i++) {
            values[i] = StrictMath.pow(resistance, 7.5D - attenuationFactor(i, length));
        }
        return values;
    }

    protected static double attenuationFactor(int i, int length) {
        double fac = 100 - ((double) i) / ((double) length) * 100;
        fac *= 0.07D;
        return fac;
    }

    /** Pins cached attenuation to the exact 1.7 per-sample expression. */
    public static boolean attenuationTableContractForTest() {
        int radius = 500;
        int strength = radius * 2;
        float[] resistances = {0F, 0.5F, 6F, 18F, 1200F};
        int[] samples = {0, 1, 2, 17, 249, 499};
        for (float resistance : resistances) {
            double[] table = buildAttenuationTable(resistance, strength, radius);
            for (int i : samples) {
                double fac = 100 - ((double) i) / ((double) strength) * 100;
                fac *= 0.07D;
                double direct = StrictMath.pow(resistance, 7.5D - fac);
                if (Double.doubleToRawLongBits(table[i]) != Double.doubleToRawLongBits(direct)) return false;
            }
        }
        // 1.7's exponent for an MK5 (length = 2 * radius) starts at 0.5: stone's first sample costs sqrt(6)
        return Math.abs(attenuationFactor(0, strength) - 7.0D) < 1e-12
                && Math.abs(StrictMath.pow(6F, 7.5D - attenuationFactor(0, strength)) - Math.sqrt(6D)) < 1e-9;
    }


    // Lifecycle

    @Override
    public synchronized void cancel() {
        if (cancelled) return;
        cancelled = true;
        isAusf3Complete = true;
        orderedChunks = new long[0];
        orderedIndex = 0;
        perChunk.clear();
        // A half-carved chunk is left as it is: the blocks already cleared stay cleared, and the
        // per-chunk repair is skipped along with the rest of the blast. Dropping the reference is what
        // stops the next tick from calling finish() against a bitset that is no longer there.
        carver = null;
        List<CompletableFuture<?>> running = new ArrayList<>();
        if (rayJob != null && !rayJob.isDone()) running.add(rayJob);
        for (CompletableFuture<BatchResult> job : resumeJobs) if (!job.isDone()) running.add(job);
        if (!running.isEmpty() && world instanceof ServerLevel server) {
            CompletableFuture.allOf(running.toArray(CompletableFuture[]::new))
                    .whenComplete((ignored, error) -> server.getServer().execute(this::releaseAllChunks));
        } else {
            releaseAllChunks();
        }
    }

    @Override
    public boolean isComplete() {
        return isAusf3Complete && perChunk.isEmpty();
    }

    @Override
    public boolean isContained() {
        return isContained;
    }

    /** Diagnostics and deterministic benchmark assertion. */
    public int getBlocksDestroyed() {
        return blocksDestroyed;
    }

    @Override
    public void setDetonator(UUID detonator) {
        this.detonator = detonator;
    }

    // Destruction (server thread)

    public void destructionTick(int time) {
        long start = System.currentTimeMillis();
        gate = Protection.gate(world, Protection.Source.ofPlayer(detonator), Protection.Cause.EXPLOSION);
        destructionTicks++;
        while (System.currentTimeMillis() < start + time) {
            if (perChunk.isEmpty()) break;
            if (!processChunkBlocks(start, time)) break;
        }
        destructionMs += System.currentTimeMillis() - start;
        if (perChunk.isEmpty()) {
            releaseAllChunks();
            logSummary();
        }
    }

    protected boolean logged = false;

    /**
     * One line per blast, with the phase split. This is the only way to tell a slow crater apart from a
     * slow ray phase after the fact, and the numbers are what any performance change has to move.
     */
    protected void logSummary() {
        if (logged || !GeneralConfig.logDiagnostics()) return;
        logged = true;
        long total = System.currentTimeMillis() - createdAt;
        Constants.LOG.info("[NUKE] r={} done in {} ms wall: chunks {} ms server + {} ms async wait over {} ticks "
                        + "({} initially resident, {} loaded on demand, peak {} awaiting/{} held, {} max ray passes), "
                        + "rays {} ms initial + {} ms aggregate resumed worker time ({} ms phase wall), "
                        + "{} attenuation tables, destruction {} ms over {} ticks ({} blocks, {} blocks/ms)",
                radius, total, prefetchMs, chunkWaitWallMs, chunkWaitTicks,
                residentChunksSeeded, chunksLoadedOnDemand, peakAwaitingChunks, peakHeldChunks, maxRayPasses,
                rayWallMs, resumedRayCpuNanos.get() / 1_000_000L, rayPhaseWallMs,
                attenuationTables.length, destructionMs, destructionTicks,
                blocksDestroyed, destructionMs > 0 ? blocksDestroyed / destructionMs : blocksDestroyed);
    }

    protected BitSet hitArray;
    protected long destChunk;
    protected boolean needsNewHitArray = true;
    protected int index = 0;

    /**
     * The section carve for the chunk currently being cleared, or null between chunks.
     *
     * <p>Null also whenever the carve path is unavailable (see {@link #processChunkBlocks}); the
     * per-block loop below is then used instead, so this field is the only thing distinguishing the
     * two paths at runtime.
     */
    protected ChunkCarver carver;

    /**
     * Strips claim-denied blocks from the chunk's bitset the first time the chunk is reached; true when nothing is left
     * and the chunk was retired.
     */
    protected boolean retireIfProtected(long chunk) {
        if (gate.isOpen()) return false;
        int cx = ChunkPos.getX(chunk);
        int cz = ChunkPos.getZ(chunk);
        Protection.Coverage coverage = gate.coverage(cx, cz);
        if (coverage == Protection.Coverage.OPEN) return false;
        BitSet bits = perChunk.get(chunk);
        if (coverage == Protection.Coverage.CLOSED) {
            bits.clear();
        } else {
            int baseX = cx << 4;
            int baseZ = cz << 4;
            for (int i = bits.nextSetBit(0); i >= 0; i = bits.nextSetBit(i + 1)) {
                if (!gate.mayAlter(baseX + ((i >> 4) & 15), maxY - (i >> 8), baseZ + (i & 15))) bits.clear(i);
            }
        }
        if (!bits.isEmpty()) return false;
        perChunk.remove(chunk);
        releaseChunk(chunk);
        orderedIndex++;
        needsNewHitArray = true;
        return true;
    }

    protected boolean processChunkBlocks(long start, int time) {
        if (this.perChunk.isEmpty() || orderedIndex >= orderedChunks.length) return false;

        if (BombConfig.craterSectionCarve && !viaLevel && world instanceof ServerLevel server) {
            return carveChunk(server, start, time);
        }

        if (needsNewHitArray) {
            destChunk = orderedChunks[orderedIndex];
            if (!viaLevel && world instanceof ServerLevel server
                    && server.getChunkSource().getChunkNow(ChunkPos.getX(destChunk), ChunkPos.getZ(destChunk)) == null) {
                return false;
            }
            if (retireIfProtected(destChunk)) return true;
            hitArray = perChunk.get(destChunk);
            index = hitArray.nextSetBit(0);
            needsNewHitArray = false;
        }

        int chunkX = ChunkPos.getX(destChunk) << 4;
        int chunkZ = ChunkPos.getZ(destChunk) << 4;

        MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int blocksRemoved = 0;
        while (index > -1) {
            pos.set(((index >> 4) & 15) + chunkX, maxY - (index >> 8), (index & 15) + chunkZ);
            // setBlock(AIR), NOT removeBlock: removeBlock replaces a block with its fluid state's
            // legacy block (getFluidState(pos).createLegacyBlock()), so it leaves water/lava behind,
            // while 1.7's setBlockToAir cleared everything. Drops and neighbour cascades are suppressed
            // (a nuke clears millions of blocks). The removal hook 1.7's setBlock always ran is kept
            // (26.1 skips it without UPDATE_NEIGHBORS), so a multiblock still tears down when the rays
            // reach only some of its cells.
            if (world instanceof ServerLevel server) Compat.setBlockWithRemoval(server, pos, AIR, CLEAR_FLAGS);
            else world.setBlock(pos, AIR, CLEAR_FLAGS);
            index = hitArray.nextSetBit(index + 1);
            blocksRemoved++;
            blocksDestroyed++;
            if (blocksRemoved % 256 == 0 && System.currentTimeMillis() + 1 > start + time) {
                break;
            }
        }

        if (index < 0) {
            perChunk.remove(destChunk);
            releaseChunk(destChunk);
            orderedIndex++;
            needsNewHitArray = true;
        }
        return true;
    }

    /**
     * The fast destruction path: clear the chunk's blocks straight into its sections and repair the
     * per-chunk state once, instead of paying vanilla's per-block bookkeeping millions of times. See
     * {@link ChunkCarver} for what that bookkeeping is and why doing it per chunk is equivalent.
     *
     * <p>The chunk, not the tick, is the unit that has to complete: the heightmap, light and resend
     * pass in {@link ChunkCarver#finish()} only makes sense against a finished shape. The carve itself
     * is still time-sliced, so a single chunk may span several ticks; {@code finish()}
     * runs on the tick that exhausts its bitset.
     */
    protected boolean carveChunk(ServerLevel server, long start, int time) {
        if (carver == null) {
            destChunk = orderedChunks[orderedIndex];
            int cx = ChunkPos.getX(destChunk);
            int cz = ChunkPos.getZ(destChunk);
            LevelChunk chunk = server.getChunkSource().getChunkNow(cx, cz);
            if (chunk == null) return false;
            if (retireIfProtected(destChunk)) return true;
            carver = new ChunkCarver(server, chunk, perChunk.get(destChunk), cx, cz, maxY);
        }

        if (!carver.carveUntil(start + time)) return true;

        carver.finish();
        blocksDestroyed += carver.carved();
        carver = null;
        perChunk.remove(destChunk);
        releaseChunk(destChunk);
        orderedIndex++;
        return true;
    }

}
