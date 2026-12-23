package com.hbm.entity.effect;

import com.hbm.explosion.ExclusiveWork;
import java.util.UUID;
import com.hbm.util.Owners;
import dev.golem.core.world.Protection;
import com.hbm.Constants;
import com.hbm.blocks.ModTerrainBlocks;
import com.hbm.blocks.bomb.BlockVolcano;
import com.hbm.blocks.multiblock.BlockMultiblockCell;
import com.hbm.blocks.multiblock.BlockMultiblockCore;
import dev.golem.core.data.SynchedData;
import dev.golem.core.data.Tags;

import dev.golem.core.data.CompatEntity;
import dev.golem.core.world.Chunks;
import dev.golem.core.world.Compat;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ForkJoinPool;

import com.hbm.blocks.ModFalloutBlocks;
import com.hbm.blocks.generic.BlockFallout;
import com.hbm.config.BombConfig;
import com.hbm.config.FalloutConfig;
import com.hbm.config.FalloutConfig.FalloutEntry;
import com.hbm.config.GeneralConfig;
import com.hbm.mixin.FireBlockAccessor;
import com.hbm.util.ChunkCarver;
import com.hbm.world.biome.ModBiomes;
import dev.golem.core.world.Biomes;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import com.hbm.entity.logic.EntityChunkLoader;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import dev.golem.core.data.DataIn;
import dev.golem.core.data.DataOut;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jspecify.annotations.Nullable;

/**
 * The fallout sweep spawned when a nuclear crater completes, ported from 1.12.2's
 * {@code EntityFalloutRain}: it walks every chunk the fallout disc touches and "stomps" each column:
 * depositing the radioactive {@code fallout} ash layer (chance peaking at 70% of the scale),
 * petrifying/killing organics, converting terrain into the sellafite shade rings
 * ({@link FalloutConfig}), starting fires, and dropping now-unsupported soft blocks as falling blocks.
 * Invisible logic entity like {@code EntityNukeExplosionMK5} (NoopRenderer).
 *
 * <p><b>Threading (mirrors the fork):</b> the 1.12.2 entity scanned chunks off-thread on a ForkJoin pool
 * and applied block writes on the server thread within a {@code BombConfig.mk5} ms budget per tick.
 * Here {@link #tick} claims each chunk for background loading and harvests it with {@code getChunkNow}
 * on a later server tick, then hands the {@link LevelChunk} to the common pool, where {@link #scanChunk}
 * computes the column stomps using <b>chunk-confined reads only</b> (workers must never call {@code Level}
 * methods: the server chunk map is main-thread-guarded). The ordered write lists are applied back on the
 * server thread under the budget. A single-threaded sweep processes 1 to 3 chunks per tick and takes
 * minutes over a Fat Man's disc; the fork finishes in tens of seconds.
 *
 * <p>Not ported from the fork: the post-fallout thunderstorm. Biome coordinates are collected on the
 * worker; biome state is resolved and rewritten on the server thread.
 *
 * <p>The chunk lists survive save/reload via NBT ({@code chunks}/{@code outerChunks} int-pair arrays);
 * chunks leave the lists only once their writes are fully applied, so an interrupted sweep resumes
 * (in-flight scans are redone).
 */
public class EntityFalloutRain extends CompatEntity implements Owners.Carrier {

    protected static final int MAX_SOLID_DEPTH = 3;
    protected static final int MIN_ANGLE_STEPS = 18;
    protected static final int SPOKE_STEP_BLOCKS = 8;
    protected static final int MAX_CLAIM_WINDOW_PER_WORKER = 256;
    protected static final int MAX_SCAN_FAILURE_RETRIES = 3;

    protected int scale = 1;
    protected @Nullable UUID owner;
    protected Protection.@Nullable Gate claimGate;
    /** Lays this block in place of {@code hbm:fallout}; set before the rain is added, saved with it. */
    protected @Nullable Block layer;
    /** 1.7 {@code tickDelay}, initialised from {@code BombConfig.fDelay} and not saved (1.7 did not save it either). */
    protected final TickDelay tickDelay = new TickDelay(BombConfig.fDelay);

    /** 1.7 {@code EntityFalloutRain.onUpdate}'s {@code tickDelay} counter, alone so the GameTests can drive it. */
    public static final class TickDelay {
        private int delay;

        public TickDelay(int initial) {
            this.delay = initial;
        }

        /** One tick: true when this tick applies ({@code tickDelay == 0}); then reset to {@code fDelay}, and count down. */
        public boolean step(int fDelay) {
            boolean apply = delay == 0;
            if (apply) delay = fDelay;
            delay--;
            return apply;
        }
    }
    /** Radius 0, as upstream's {@code EntityExplosionChunkloading}: the sweep keeps its own chunk up so
     * it can keep resolving the rest of the disc even with no player nearby. */
    protected final EntityChunkLoader chunkLoader = new EntityChunkLoader(this, 0);

    /** Chunks fully inside the disc, then the boundary ring (whose columns are clamped to the radius). */
    protected LongArrayList chunksToProcess = new LongArrayList();
    protected LongArrayList outerChunksToProcess = new LongArrayList();
    protected boolean gathered = false;

    /** Chunks claimed by this sweep (requested or scanning), so they are handed out only once. */
    protected final LongOpenHashSet inFlight = new LongOpenHashSet();
    /**
     * Chunks asked for but not in memory yet (server thread only).
     *
     * <p>The disc reaches far past whatever a player had loaded, so most of its chunks must be read from
     * disk or generated. Asking for one and <em>waiting</em>, which is what {@code getChunk} does, puts
     * that whole cost on the server thread, one stall per chunk. These are requested instead and
     * collected when they arrive, so the generation runs on the chunk system's own workers.
     */
    protected final LongOpenHashSet claimedChunks =
            new LongOpenHashSet();
    /**
     * How many chunks currently need each claim, so a chunk wanted by two neighbours is held once and
     * released once.
     */
    protected final Long2IntOpenHashMap claimRefs =
            new Long2IntOpenHashMap();
    /** Chunks this sweep is holding, so they can all be dropped if it is removed mid-run. */
    protected final LongOpenHashSet heldChunks =
            new LongOpenHashSet();
    /** Scans handed to the pool and not yet applied. Bounds pool width; requests are counted separately. */
    protected int activeScans;
    /** Scan results awaiting application, produced by pool workers. */
    protected final ConcurrentLinkedQueue<ChunkScan> completedScans = new ConcurrentLinkedQueue<>();
    /** Server-thread retry counts; a permanently failing chunk must abort the sweep, not vanish. */
    protected final Long2IntOpenHashMap scanFailures =
            new Long2IntOpenHashMap();
    protected boolean failed;
    /** The scan currently being applied (may span ticks if the budget runs out mid-chunk). */
    protected ChunkScan applying;

    // Instrumentation: where the sweep's wall-clock goes
    protected final long createdAt = System.currentTimeMillis();
    protected long chunkResolveMs;
    protected long applyMs;
    protected int chunksResolved;
    protected int chunksRequested;
    protected int writesApplied;
    protected int writesFallout, writesFire, writesOther, writesFalling, cellsNotified;
    protected int fallingMarkersApplied, duplicateStateWritesRemoved, duplicateFallingMarkersRemoved;
    protected long msFallout, msFire, msOther, msFalling, msNotify;
    protected long msPlace, msNeighbours, msShapes;
    protected int borderCells, borderCellsMissingNeighbour;
    protected int chunkWaitPolls, centreApplyParks, neighbourhoodParks;
    /** Set by applyWrites when it stepped aside for a neighbourhood rather than running out of budget. */
    protected boolean lastApplyParked;
    /** Peak simultaneous loading-only claims. */
    protected int peakClaims;
    protected int peakUnresolvedRequests;
    protected final int scanParallelism = Math.max(1, ForkJoinPool.commonPool().getParallelism());
    protected final int claimWindowPerWorker = Math.max(1,
            Math.min(MAX_CLAIM_WINDOW_PER_WORKER, BombConfig.falloutClaimWindow));
    protected final int maxUnresolvedRequests = scanParallelism * claimWindowPerWorker;
    /** Wall clock between consecutive sweep ticks: how long the REST of the server tick took. */
    protected long lastTickAt, maxTickGapMs, sumTickGapMs;
    protected int tickGaps;
    protected long msBorderMissing;
    protected int sweepTicks;
    protected boolean logged;

    public EntityFalloutRain(EntityType<?> type, Level level) {
        super(type, level);
    }

    public void setScale(int scale) {        this.scale = Math.max(scale, 1);
    }

    /**
     * Lays {@code layer} in place of {@code hbm:fallout}; set before the rain is added, saved with it.
     */
    public EntityFalloutRain falloutLayer(Block layer) {
        this.layer = layer;
        return this;
    }

    protected Block layer() {
        return layer != null ? layer : ModFalloutBlocks.fallout.get();
    }

    public int getScale() {
        return scale;
    }

    /** Claims the source chunk before the completed MK5 blast releases its own ticket. */
    public void startChunkLoading() {
        chunkLoader.tick();
    }

    public boolean isChunkLoading() {
        return chunkLoader.isLoading();
    }

    /** Diagnostics for the real-world loading pipeline and its GameTest. */
    public int getChunksRequested() {
        return chunksRequested;
    }

    public int getPeakUnresolvedRequests() {
        return peakUnresolvedRequests;
    }

    public int getMaxUnresolvedRequests() {
        return maxUnresolvedRequests;
    }

    /** Diagnostics seam: the state writes one column's stomp emits (last write per position wins). */
    public static Map<BlockPos, BlockState> stompColumnForTest(ServerLevel level, int x, int z,
                                                                        double distPercent, RandomSource rand) {
        ChunkScan scan = new ChunkScan(ChunkPos.pack(x >> 4, z >> 4));
        stompColumn(scan, level.getChunk(x >> 4, z >> 4), x, z, distPercent, rand, ModFalloutBlocks.fallout.get());
        Map<BlockPos, BlockState> writes = new LinkedHashMap<>();
        for (BlockWrite write : scan.stateWrites) writes.put(BlockPos.of(write.pos()), write.state());
        return writes;
    }

    /** Diagnostics seam proving the references' separate last-state/first-falling position maps. */
    public static boolean writeDeduplicationContractForTest(BlockState first, BlockState last) {
        ChunkScan scan = new ChunkScan(0L);
        long pos = BlockPos.asLong(1, 2, 3);
        scan.addFallingMarker(pos, first);
        scan.addFallingMarker(pos, last);
        scan.addStateWrite(pos, first);
        scan.addStateWrite(pos, last);
        return scan.stateWrites.size() == 1
                && scan.stateWrites.get(0).pos() == pos
                && scan.stateWrites.get(0).state() == last
                && scan.fallingWrites.size() == 1
                && scan.fallingWrites.get(0).pos() == pos
                && scan.fallingWrites.get(0).state() == first
                && scan.duplicateStateWrites == 1
                && scan.duplicateFallingMarkers == 1;
    }

    @Override
    protected void defineData(SynchedData data) {
        // No synced data. Server-driven and invisible (there is no renderer for a scale value).
    }

    @Override
    protected boolean onHurt(DamageSource source, float damage) {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server)) return;

        if (failed) {
            discard();
            return;
        }

        chunkLoader.tick();

        if (!gathered && chunksToProcess.isEmpty() && outerChunksToProcess.isEmpty()) {
            gatherChunks();
        }
        gathered = true;

        // Force the lazy transform table to build on the server thread: its unsynchronized first
        // build must not race between pool workers.
        FalloutConfig.entries();

        dispatchScans(server);
        // 1.7 6.04_falloutDelay: the mk5 apply burst runs when tickDelay reaches 0, then it is reset to fDelay and
        // decremented in the same tick, i.e. the first burst on tick fDelay + 1 and then one every fDelay ticks (every
        // fourth tick at the default 4). Ported as written, including its oddity: with fDelay 0
        // the counter goes negative after the first burst and the sweep never applies again. Loading and scanning
        // (port-only, off the server thread) keep running every tick; only the block writes wait.
        if (tickDelay.step(BombConfig.fDelay)) ExclusiveWork.run(this, () -> applyScans(server));

        sweepTicks++;
        // The sweep can time its own work but not the server's. The gap between its ticks is the rest of
        // the tick, and its shape says what that is: flat means a steady per-tick load (simulation of held
        // chunks, ash and fire ticks), spiky means bursts (chunk generation landing).
        long now = System.currentTimeMillis();
        if (lastTickAt != 0) {
            long gap = now - lastTickAt;
            sumTickGapMs += gap;
            tickGaps++;
            if (gap > maxTickGapMs) maxTickGapMs = gap;
        }
        lastTickAt = now;

        if (chunksToProcess.isEmpty() && outerChunksToProcess.isEmpty()
                && inFlight.isEmpty() && completedScans.isEmpty() && applying == null
                && claimedChunks.isEmpty()) {
            logSummary();
            discard();
        }
    }

    /**
     * Keeps the worker pool fed <b>without ever blocking the server thread on a chunk</b>.
     *
     * <p>Chunks already in memory go straight to the pool. Anything else is <em>claimed</em> with a
     * loading-only ticket (a registration, nothing more) and picked up on a later tick once the chunk
     * system has produced it. Claims are dropped as their chunks are consumed, so the window rolls across
     * the disc.
     *
     * <p>The request depth is scan workers times the per-entity, 1..256-clamped snapshot of
     * {@code BombConfig.falloutClaimWindow}: deep enough to hide generation latency, shallow enough not to
     * flood worldgen.
     *
     * <p>Neither {@code server.getChunk} (a synchronous load-and-generate) nor
     * {@code ServerChunkCache.getChunkFuture(..., create = true)} may be used. The future looks
     * non-blocking, but from the server thread it runs {@code mainThreadProcessor.managedBlock(future::isDone)}
     * and waits like {@code getChunk}, about 19 ms per generated chunk. {@code ntm-next}'s {@code ChunkUtil}
     * says the same: <i>"Ticket only; never getChunkFuture - blocks server thread"</i>.
     */
    protected void dispatchScans(ServerLevel server) {
        int maxInFlight = scanParallelism;
        int maxClaimed = maxUnresolvedRequests;

        // 1. Claimed chunks that have arrived since last tick.
        if (!claimedChunks.isEmpty()) {
            var iterator = claimedChunks.iterator();
            while (iterator.hasNext() && activeScans < maxInFlight) {
                long packed = iterator.nextLong();
                LevelChunk chunk = server.getChunkSource()
                        .getChunkNow(ChunkPos.getX(packed), ChunkPos.getZ(packed));
                if (chunk == null) {
                    chunkWaitPolls++;
                    continue; // still being generated; look again next tick
                }
                iterator.remove();
                submitScan(packed, chunk, outerChunksToProcess.contains(packed));
            }
        }

        // 2. Resident chunks, then new claims.
        while (activeScans < maxInFlight || claimedChunks.size() < maxClaimed) {
            boolean outer = false;
            long packed = nextUndispatched(chunksToProcess);
            if (packed == Long.MIN_VALUE) {
                packed = nextUndispatched(outerChunksToProcess);
                outer = true;
            }
            if (packed == Long.MIN_VALUE) return;

            int cx = ChunkPos.getX(packed);
            int cz = ChunkPos.getZ(packed);
            LevelChunk resident = server.getChunkSource().getChunkNow(cx, cz);
            if (resident != null) {
                if (activeScans >= maxInFlight) return; // pool is full; leave it for next tick
                chunksResolved++;
                // Held even though this chunk is already here: the notify pass reads across its borders.
                claimWithNeighbours(cx, cz);
                submitScan(packed, resident, outer);
                continue;
            }

            if (claimedChunks.size() >= maxClaimed) return;
            long claimStart = System.currentTimeMillis();
            claimWithNeighbours(cx, cz);
            chunkResolveMs += System.currentTimeMillis() - claimStart;
            claimedChunks.add(packed);
            if (claimedChunks.size() > peakUnresolvedRequests) peakUnresolvedRequests = claimedChunks.size();
            chunksResolved++;
            chunksRequested++;
            // Claimed so nextUndispatched will not hand it out again while it loads.
            inFlight.add(packed);
        }
    }

    /**
     * Claims a chunk <b>and its eight neighbours</b>.
     *
     * <p>The neighbours are the point. The notify pass runs {@code updateNeighborsAt}, which reads the six
     * blocks around every converted cell through {@code Level.getBlockState}, and on a chunk border that
     * reads into the next chunk, where {@code getBlockState} <b>synchronously loads and generates</b> if
     * nobody has it. Claiming only the chunk being worked on would let any border cell trigger a
     * full chunk generation inside what looks like a block update.
     */
    protected void claimWithNeighbours(int chunkX, int chunkZ) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) claimOne(ChunkPos.pack(chunkX + dx, chunkZ + dz));
        }
    }

    protected void releaseWithNeighbours(int chunkX, int chunkZ) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) releaseOne(ChunkPos.pack(chunkX + dx, chunkZ + dz));
        }
    }

    protected void claimOne(long packed) {
        if (claimRefs.addTo(packed, 1) == 0) {
            heldChunks.add(packed);
            Chunks.claimForLoading((ServerLevel) level(),
                    ChunkPos.getX(packed), ChunkPos.getZ(packed));
            if (claimRefs.size() > peakClaims) peakClaims = claimRefs.size();
        }
    }

    protected void releaseOne(long packed) {
        if (claimRefs.addTo(packed, -1) - 1 <= 0) {
            claimRefs.remove(packed);
            if (heldChunks.remove(packed)) {
                Chunks.releaseForLoading((ServerLevel) level(),
                        ChunkPos.getX(packed), ChunkPos.getZ(packed));
            }
        }
    }

    /** Drops the claim on one chunk and its neighbours once the sweep is finished with it. */
    protected void dropClaim(long packed) {
        releaseWithNeighbours(ChunkPos.getX(packed), ChunkPos.getZ(packed));
    }

    /** Hands one resolved chunk to the pool. Server thread only. */
    protected void submitScan(long packed, LevelChunk chunk, boolean clamp) {
        inFlight.add(packed);
        activeScans++;
        double ex = getX(), ez = getZ();
        int sc = getScale();
        ChunkScan scan = new ChunkScan(packed);
        try {
            ForkJoinPool.commonPool().execute(() -> {
            try {
                scanChunk(scan, chunk, clamp, ex, ez, sc);
                scan.completed = true;
            } catch (Throwable e) {
                // The scan is published as failed, never as an empty successful scan.
                // Its local writes are discarded; the server thread decides whether to retry or abort.
                scan.failure = e;
            } finally {
                completedScans.add(scan);
            }
            });
        } catch (Throwable e) {
            // Rejection happens before the worker wrapper can publish a result. Publish the same
            // explicit failure here so activeScans/claims are released by the normal retry/abort path.
            scan.failure = e;
            completedScans.add(scan);
        }
    }

    /** Last-to-first like the old removeLong(size-1) processing order, skipping in-flight chunks. */
    protected long nextUndispatched(LongArrayList list) {
        for (int i = list.size() - 1; i >= 0; i--) {
            long packed = list.getLong(i);
            if (!inFlight.contains(packed)) return packed;
        }
        return Long.MIN_VALUE;
    }

    /** Applies completed scans' block writes on the server thread within the old mk5 ms budget. */
    protected void applyScans(ServerLevel server) {
        long applyStart = System.currentTimeMillis();
        try {
            applyScansTimed(server);
        } finally {
            applyMs += System.currentTimeMillis() - applyStart;
        }
    }

    /**
     * One line per sweep with the phase split. Same reasoning as the crater's: without it, "the fallout
     * is slow" cannot be told apart from "the chunk loading behind the fallout is slow".
     */
    protected void logSummary() {
        if (logged || !GeneralConfig.logDiagnostics()) return;
        logged = true;
        long total = System.currentTimeMillis() - createdAt;
        Constants.LOG.info("[FALLOUT] scale={} done in {} ms wall over {} ticks: chunks {} ms "
                        + "({} resolved, {} requested on demand), apply {} ms ({} writes, {} writes/ms)",
                getScale(), total, sweepTicks, chunkResolveMs, chunksResolved, chunksRequested,
                applyMs, writesApplied, applyMs > 0 ? writesApplied / applyMs : writesApplied);
        Constants.LOG.info("[FALLOUT]   writes: terrain {} in {} ms | ash {} in {} ms | "
                        + "fire {} in {} ms | falling-block fall calls {} from {} unique markers in {} ms",
                writesOther, msOther / 1_000_000L, writesFallout, msFallout / 1_000_000L,
                writesFire, msFire / 1_000_000L, writesFalling, fallingMarkersApplied,
                msFalling / 1_000_000L);
        Constants.LOG.info("[FALLOUT]   scan dedup: {} superseded state writes and {} duplicate "
                        + "falling markers removed before apply",
                duplicateStateWritesRemoved, duplicateFallingMarkersRemoved);
        Constants.LOG.info("[FALLOUT]   notify pass: {} cells in {} ms ({} cells/ms) = "
                        + "onPlace/removal {} ms + updateNeighborsAt {} ms [{}] + updateNeighbourShapes {} ms [{}]",
                cellsNotified, msNotify / 1_000_000L,
                msNotify > 1_000_000L ? cellsNotified / (msNotify / 1_000_000L) : cellsNotified,
                msPlace / 1_000_000L,
                msNeighbours / 1_000_000L, BombConfig.falloutNeighbourUpdates ? "on" : "OFF",
                msShapes / 1_000_000L, BombConfig.falloutShapeUpdates ? "on" : "OFF");
        Constants.LOG.info("[FALLOUT]   border cells: {} of them, {} with an unloaded neighbour "
                        + "chunk, costing {} ms of the neighbour pass",
                borderCells, borderCellsMissingNeighbour, msBorderMissing / 1_000_000L);
        Constants.LOG.info("[FALLOUT]   loading pipeline: {} scan workers x {} request window = "
                        + "{} unresolved requests max (+ up to {} active scans); peak {} unresolved/{} "
                        + "unique chunks; waits: {} chunk polls, "
                        + "{} centre apply parks, {} neighbourhood parks",
                scanParallelism, claimWindowPerWorker, maxUnresolvedRequests, scanParallelism,
                peakUnresolvedRequests, peakClaims, chunkWaitPolls, centreApplyParks, neighbourhoodParks);
        // Peak claims measures the memory/generation working set. Golem's loading-only tickets do not
        // make these chunks simulate.
        Constants.LOG.info("[FALLOUT]   server tick gap while sweeping: mean {} ms, worst {} ms "
                        + "over {} gaps — the sweep's own work was {} ms of it",
                tickGaps > 0 ? sumTickGapMs / tickGaps : 0, maxTickGapMs, tickGaps, applyMs + chunkResolveMs);
    }

    protected void applyScansTimed(ServerLevel server) {
        long deadline = System.nanoTime() + BombConfig.mk5 * 1_000_000L;
        // A chunk that parks waiting for its neighbourhood steps aside for the next one rather than
        // ending the tick. If every queued chunk is parked there is nothing else to do, so the number
        // of consecutive parks is bounded by how many are waiting.
        int parksThisTick = 0;
        while (true) {
            if (applying == null) applying = completedScans.poll();
            if (applying == null) return;

            if (!applying.completed) {
                long failedChunk = applying.chunkPos;
                int attempts = scanFailures.addTo(failedChunk, 1) + 1;
                activeScans--;
                inFlight.remove(failedChunk);
                dropClaim(failedChunk);
                Throwable failure = applying.failure;
                applying = null;
                if (attempts <= MAX_SCAN_FAILURE_RETRIES) {
                    Constants.LOG.error("[FALLOUT] chunk scan failed for [{}, {}]; retry {}/{}",
                            ChunkPos.getX(failedChunk), ChunkPos.getZ(failedChunk), attempts,
                            MAX_SCAN_FAILURE_RETRIES, failure);
                } else {
                    Constants.LOG.error("[FALLOUT] chunk scan failed {} times for [{}, {}]; aborting sweep",
                            attempts, ChunkPos.getX(failedChunk), ChunkPos.getZ(failedChunk), failure);
                    failed = true;
                    discard();
                    return;
                }
                continue;
            }

            lastApplyParked = false;
            if (!applyWrites(server, applying, deadline)) {
                if (!lastApplyParked) return; // budget exhausted mid-chunk
                completedScans.add(applying);
                applying = null;
                if (++parksThisTick > completedScans.size() || System.nanoTime() >= deadline) return;
                continue;
            }

            long packed = applying.chunkPos;
            duplicateStateWritesRemoved += applying.duplicateStateWrites;
            duplicateFallingMarkersRemoved += applying.duplicateFallingMarkers;
            activeScans--;
            inFlight.remove(packed);
            dropClaim(packed);
            chunksToProcess.rem(packed);
            outerChunksToProcess.rem(packed);
            scanFailures.remove(packed);
            applying = null;
        }
    }

    /**
     * One chunk's final state writes and separately captured first-wins falling entries, plus the state
     * the two-pass apply carries between ticks.
     *
     * <p>Two passes, like both references: every cell is written into the chunk's sections first, and
     * only then is each changed cell's neighbourhood notified. That ordering matters: the notify pass
     * runs {@code updateNeighbourShapes}, and the shapes it should see are the finished ones.
     */
    protected static final class ChunkScan {
        final long chunkPos;
        final List<BlockWrite> stateWrites = new ArrayList<>();
        final List<FallingWrite> fallingWrites = new ArrayList<>();
        final Long2IntOpenHashMap stateWriteIndices =
                new Long2IntOpenHashMap();
        final Long2IntOpenHashMap fallingWriteIndices =
                new Long2IntOpenHashMap();
        final List<BiomeWrite> biomes = new ArrayList<>();
        int duplicateStateWrites;
        int duplicateFallingMarkers;
        boolean completed;
        Throwable failure;
        int stateAppliedUpTo = 0;
        int fallingAppliedUpTo = 0;

        /** Cells the write pass actually changed, and what they were, for the notify pass. */
        final LongArrayList changedPos = new LongArrayList();
        final List<BlockState> changedOld = new ArrayList<>();
        int notifiedUpTo = 0;
        boolean[] touched;
        boolean stateWritesDone = false;
        boolean fallingWritesDone = false;
        boolean biomesDone = false;
        boolean biomesChanged = false;
        ChunkScan(long chunkPos) {
            this.chunkPos = chunkPos;
            stateWriteIndices.defaultReturnValue(-1);
            fallingWriteIndices.defaultReturnValue(-1);
        }

        void addStateWrite(long pos, BlockState state) {
            int existing = stateWriteIndices.get(pos);
            if (existing >= 0) {
                stateWrites.set(existing, new BlockWrite(pos, state));
                duplicateStateWrites++;
                return;
            }
            stateWriteIndices.put(pos, stateWrites.size());
            stateWrites.add(new BlockWrite(pos, state));
        }

        void addFallingMarker(long pos, BlockState capturedState) {
            if (fallingWriteIndices.get(pos) >= 0) {
                duplicateFallingMarkers++;
                return;
            }
            fallingWriteIndices.put(pos, fallingWrites.size());
            fallingWrites.add(new FallingWrite(pos, capturedState));
        }

        void clearWrites() {
            stateWrites.clear();
            fallingWrites.clear();
            stateWriteIndices.clear();
            fallingWriteIndices.clear();
            duplicateStateWrites = 0;
            duplicateFallingMarkers = 0;
        }
    }

    protected record BlockWrite(long pos, BlockState state) {}

    protected record FallingWrite(long pos, BlockState state) {}

    protected record BiomeWrite(int x, int z, double distancePercent, int scale) {}

    /**
     * Applies one chunk's writes, <b>through its sections</b>, and repairs the chunk once at the end.
     *
     * <p>Returns true when the chunk is completely finished; false when the tick's budget ran out
     * part-way, in which case the next tick resumes from where it stopped.
     *
     * <p><b>Why not {@code Level.setBlock} per write.</b> Per block it pays a chunk lookup, four heightmap
     * updates, a POI lookup pair, a chunk-holder change mark, and a light-engine {@code checkBlock} that
     * allocates a task and submits it to the chunk task dispatcher. That is per-<em>chunk</em> work done a
     * million times: a doomsday warhead does 932,217 terrain conversions, and a real blast ran at 37 µs each.
     *
     * <p>So the writes go straight into the sections and the chunk is repaired once, the same split the
     * crater uses ({@link ChunkCarver}) and both references use for this sweep ({@code ChunkUtil.applyAndSwap}
     * plus a per-chunk notify pass). The per-block neighbour and shape notification is kept, because both
     * references keep it and it makes unsupported blocks pop and attached blocks react.
     *
     * <p>Two cases still take the slow path, as in the references: anything involving a block entity (a raw
     * section write would orphan it and leave its POI record behind) and the falling-block markers, which
     * are entity spawns rather than writes.
     */
    protected boolean applyWrites(ServerLevel server, ChunkScan scan, long deadline) {
        int cx = ChunkPos.getX(scan.chunkPos);
        int cz = ChunkPos.getZ(scan.chunkPos);
        LevelChunk chunk = server.getChunkSource().getChunkNow(cx, cz);
        if (chunk == null) {
            centreApplyParks++;
            lastApplyParked = true;
            return false;
        }

        if (scan.touched == null) {
            scan.touched = new boolean[chunk.getSections().length];
            dropClaimed(server, scan, cx, cz);
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        if (!scan.stateWritesDone && !writePass(server, chunk, scan, pos, deadline)) return false;

        if (!scan.biomesDone) {
            scan.biomesChanged = applyBiomeWrites(server, chunk, scan.biomes);
            scan.biomesDone = true;
        }

        // Park rather than read through a chunk nobody has.
        //
        // The notify pass runs updateNeighborsAt, which reads the six blocks around each cell; on a chunk
        // border one of those is in the next chunk, and Level.getBlockState there does not fail, it
        // *generates* synchronously on this thread (about 220 ms a cell). The 3x3 claim above asks for the
        // neighbourhood, but asking is not arriving, so the pass does not begin until it is resident. Both
        // references do the same: their workers park on a missing chunk instead of touching it.
        if (!neighbourhoodResident(server, cx, cz)) {
            neighbourhoodParks++;
            lastApplyParked = true;
            return false;
        }
        return notifyPass(server, chunk, scan, pos, deadline, cx, cz);
    }

    /** Removes writes the claim provider denies, once per chunk before its first write. */
    protected void dropClaimed(ServerLevel server, ChunkScan scan, int cx, int cz) {
        if (claimGate == null) {
            claimGate = Protection.gate(server, Protection.Source.ofPlayer(owner), Protection.Cause.RADIATION_BLOCK_CONVERSION);
        }
        Protection.Coverage coverage = claimGate.coverage(cx, cz);
        if (coverage == Protection.Coverage.OPEN) return;
        if (coverage == Protection.Coverage.CLOSED) {
            scan.stateWrites.clear();
            scan.fallingWrites.clear();
            scan.biomes.clear();
            return;
        }
        scan.biomes.clear();
        scan.stateWrites.removeIf(write -> !claimGate.mayAlter(
                BlockPos.getX(write.pos()), BlockPos.getY(write.pos()), BlockPos.getZ(write.pos())));
        scan.fallingWrites.removeIf(write -> !claimGate.mayAlter(
                BlockPos.getX(write.pos()), BlockPos.getY(write.pos()), BlockPos.getZ(write.pos())));
    }

    /** True when all eight neighbours of a chunk are in memory, so a border read cannot generate one. */
    protected boolean neighbourhoodResident(ServerLevel server, int chunkX, int chunkZ) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                if (server.getChunkSource().getChunkNow(chunkX + dx, chunkZ + dz) == null) return false;
            }
        }
        return true;
    }

    /** Pass one: the section writes. Records what changed so pass two can notify it. */
    protected boolean writePass(ServerLevel server, LevelChunk chunk, ChunkScan scan,
                              BlockPos.MutableBlockPos pos, long deadline) {
        List<BlockWrite> writes = scan.stateWrites;
        LevelChunkSection[] sections = chunk.getSections();

        for (int i = scan.stateAppliedUpTo; i < writes.size(); i++) {
            if ((i & 63) == 0 && System.nanoTime() >= deadline) {
                scan.stateAppliedUpTo = i;
                return false;
            }
            BlockWrite write = writes.get(i);
            writesApplied++;
            long packed = write.pos();
            int x = BlockPos.getX(packed), y = BlockPos.getY(packed), z = BlockPos.getZ(packed);
            pos.set(x, y, z);
            long kindStart = System.nanoTime();
            BlockState newState = write.state();

            int index = server.getSectionIndex(y);
            if (index < 0 || index >= sections.length) continue;
            LevelChunkSection section = sections[index];
            BlockState oldState = section.getBlockState(x & 15, y & 15, z & 15);
            if (oldState == newState) continue;

            if (oldState.hasBlockEntity() || newState.hasBlockEntity()) {
                // Slow path on purpose: block-entity lifecycle and POI have to stay vanilla's business.
                server.setBlock(pos, newState, Block.UPDATE_ALL);
            } else {
                section.setBlockState(x & 15, y & 15, z & 15, newState, false);
                scan.touched[index] = true;
                scan.changedPos.add(packed);
                scan.changedOld.add(oldState);
            }

            long spent = System.nanoTime() - kindStart;
            if (newState.is(layer())) {
                writesFallout++;
                msFallout += spent;
            } else if (newState.is(Blocks.FIRE)) {
                writesFire++;
                msFire += spent;
            } else {
                writesOther++;
                msOther += spent;
            }
        }

        scan.stateAppliedUpTo = writes.size();
        scan.stateWritesDone = true;
        return true;
    }

    /** Reference ordering: all state writes and their notifications complete before falling entries. */
    protected boolean fallingPass(ServerLevel server, LevelChunk chunk, ChunkScan scan,
                                BlockPos.MutableBlockPos pos, long deadline) {
        float stonebrickRes = Blocks.STONE_BRICKS.getExplosionResistance();
        for (int i = scan.fallingAppliedUpTo; i < scan.fallingWrites.size(); i++) {
            if ((i & 63) == 0 && System.nanoTime() >= deadline) {
                scan.fallingAppliedUpTo = i;
                return false;
            }
            FallingWrite write = scan.fallingWrites.get(i);
            writesApplied++;
            fallingMarkersApplied++;
            long packed = write.pos();
            pos.set(BlockPos.getX(packed), BlockPos.getY(packed), BlockPos.getZ(packed));
            long kindStart = System.nanoTime();
            BlockState now = chunk.getBlockState(pos);
            BlockState captured = write.state();
            // The references retain the first captured state and remove only if the same block still owns
            // the source position when falling begins.
            if (now.is(captured.getBlock())) {
                float hardness = now.getDestroySpeed(server, pos);
                if (hardness >= 0.0F && hardness <= stonebrickRes) {
                    FallingBlockEntity falling = FallingBlockEntity.fall(server, pos.immutable(), captured);
                    falling.dropItem = false;
                    writesFalling++;
                }
            }
            msFalling += System.nanoTime() - kindStart;
        }
        scan.fallingAppliedUpTo = scan.fallingWrites.size();
        scan.fallingWritesDone = true;
        return true;
    }

    /**
     * Pass two: everything vanilla would have done around each changed cell, then one repair for the
     * whole chunk.
     *
     * <p>{@code onPlace} is called by hand here, because a section write skips it and setBlockState would
     * have run it. {@link com.hbm.blocks.generic.BlockFallout} does not need it (1.7's ash has no tick),
     * but other placed blocks keep their vanilla placement behaviour.
     */
    protected boolean notifyPass(ServerLevel server, LevelChunk chunk, ChunkScan scan,
                               BlockPos.MutableBlockPos pos, long deadline, int cx, int cz) {
        for (int i = scan.notifiedUpTo; i < scan.changedPos.size(); i++) {
            if ((i & 63) == 0 && System.nanoTime() >= deadline) {
                scan.notifiedUpTo = i;
                return false;
            }
            long notifyStart = System.nanoTime();
            long packed = scan.changedPos.getLong(i);
            pos.set(BlockPos.getX(packed), BlockPos.getY(packed), BlockPos.getZ(packed));
            BlockState oldState = scan.changedOld.get(i);
            BlockState newState = chunk.getBlockState(pos);
            if (oldState == newState) continue;

            // The removal hook that UPDATE_NEIGHBORS would have run inside setBlockState, and onPlace,
            // which a section write skips.
            if (!oldState.is(newState.getBlock())) {
                Compat.affectNeighborsAfterRemoval(server, pos, oldState);
            }
            newState.onPlace(server, pos.immutable(), oldState, false);
            long afterPlace = System.nanoTime();
            msPlace += afterPlace - notifyStart;

            // Is this cell on a chunk border with a neighbour nobody has loaded? That is the case where
            // updateNeighborsAt's getBlockState turns into a synchronous chunk generation, and this
            // counts it so the claim above can be shown to be working.
            boolean missingNeighbour = false;
            int lx = pos.getX() & 15, lz = pos.getZ() & 15;
            if (lx == 0 || lx == 15 || lz == 0 || lz == 15) {
                borderCells++;
                int ncx = lx == 0 ? cx - 1 : (lx == 15 ? cx + 1 : cx);
                int ncz = lz == 0 ? cz - 1 : (lz == 15 ? cz + 1 : cz);
                missingNeighbour = (ncx != cx && server.getChunkSource().getChunkNow(ncx, cz) == null)
                        || (ncz != cz && server.getChunkSource().getChunkNow(cx, ncz) == null);
                if (missingNeighbour) borderCellsMissingNeighbour++;
            }

            if (BombConfig.falloutNeighbourUpdates) {
                Compat.updateNeighborsAt(server, pos, newState.getBlock());
            }
            long afterNeighbours = System.nanoTime();
            msNeighbours += afterNeighbours - afterPlace;
            if (missingNeighbour) msBorderMissing += afterNeighbours - afterPlace;

            if (BombConfig.falloutShapeUpdates) {
                newState.updateNeighbourShapes(server, pos, Block.UPDATE_CLIENTS);
            }
            msShapes += System.nanoTime() - afterNeighbours;

            cellsNotified++;
            msNotify += System.nanoTime() - notifyStart;
        }
        scan.notifiedUpTo = scan.changedPos.size();

        if (!scan.fallingWritesDone && !fallingPass(server, chunk, scan, pos, deadline)) return false;

        if (scan.changedPos.isEmpty() && scan.biomesChanged) {
            // No block write will produce a packet for this chunk, but clients still need the new biome
            // container. This is the same logical-main-thread handoff as the full repair path below.
            Compat.markUnsaved(chunk);
            Biomes.resend(server, chunk);
            return true;
        }

        ChunkCarver.repairAndResend(server, chunk, cx, cz, scan.touched);
        return true;
    }

    /**
     * The old {@code gatherChunks}: the boundary ring is sampled at {@code max(18, 20·scale/32)}
     * angles; the interior along the same spokes every 8 blocks. Dedup'd into inner/outer lists.
     */
    protected void gatherChunks() {
        int radius = getScale();
        int angleSteps = Math.max(MIN_ANGLE_STEPS, 20 * radius / 32);

        LongOpenHashSet outer = new LongOpenHashSet();
        LongOpenHashSet inner = new LongOpenHashSet();

        double px = getX();
        double pz = getZ();

        for (int step = 0; step <= angleSteps; step++) {
            double theta = step * (2.0 * Math.PI) / angleSteps;
            double cos = Math.cos(theta);
            double sin = Math.sin(theta);

            int cx = ((int) Math.floor(px + radius * cos)) >> 4;
            int cz = ((int) Math.floor(pz - radius * sin)) >> 4;
            outer.add(ChunkPos.pack(cx, cz));

            for (int d = 0; d <= radius; d += SPOKE_STEP_BLOCKS) {
                int ix = ((int) Math.floor(px + d * cos)) >> 4;
                int iz = ((int) Math.floor(pz - d * sin)) >> 4;
                long packed = ChunkPos.pack(ix, iz);
                if (!outer.contains(packed)) inner.add(packed);
            }
        }
        inner.removeAll(outer);

        chunksToProcess = new LongArrayList(inner);
        outerChunksToProcess = new LongArrayList(outer);
        // Nearest-first, so the fallout spreads outwards from the blast. A row-major order would work,
        // but the conversion would sweep across the landscape like a wipe.
        sortByDistance(chunksToProcess, getX(), getZ());
        sortByDistance(outerChunksToProcess, getX(), getZ());
    }

    /**
     * Sorts a chunk list <b>furthest first</b>, because {@link #nextUndispatched} hands work out from the
     * end of the list, so the sweep converts nearest-first and the fallout spreads outwards.
     */
    protected static void sortByDistance(LongArrayList chunks, double centreX, double centreZ) {
        long[] raw = chunks.toLongArray();
        int cx = ((int) Math.floor(centreX)) >> 4;
        int cz = ((int) Math.floor(centreZ)) >> 4;
        long[] keys = new long[raw.length];
        for (int i = 0; i < raw.length; i++) {
            long dx = ChunkPos.getX(raw[i]) - cx;
            long dz = ChunkPos.getZ(raw[i]) - cz;
            // Descending: the largest squared distance sorts first, so the nearest ends up last.
            keys[i] = -(dx * dx + dz * dz);
        }
        Integer[] order = new Integer[raw.length];
        for (int i = 0; i < raw.length; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> Long.compare(keys[a], keys[b]));
        chunks.clear();
        for (int i : order) chunks.add(raw[i]);
    }

    // Worker side (pool threads)

    /**
     * Scans one chunk into an ordered write list. Runs on a pool thread: every read is confined to the
     * given {@link LevelChunk} (block states, the chunk-local heightmap, chunk-as-BlockGetter shape
     * queries), never {@code Level}/{@code ServerLevel}, whose chunk access is main-thread-guarded.
     * Biome decisions are deferred because biome containers are not worker-safe.
     */
    protected void scanChunk(ChunkScan scan, LevelChunk chunk, boolean clampToRadius, double ex, double ez, int scale) {
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        RandomSource rand = RandomSource.create();

        for (int x = minX; x < minX + 16; x++) {
            for (int z = minZ; z < minZ + 16; z++) {
                double distance = Math.hypot(x - ex, z - ez);
                if (clampToRadius && distance > scale) continue;
                double percent = distance * 100.0 / scale;
                if (scale >= 25) scan.biomes.add(new BiomeWrite(x, z, percent, scale));
                stompColumn(scan, chunk, x, z, percent, rand, layer());
            }
        }
    }

    /** Resolves original biome holders and mutates biome containers only from the server-thread apply phase. */
    protected static boolean applyBiomeWrites(ServerLevel server, LevelChunk chunk, List<BiomeWrite> writes) {
        if (writes.isEmpty()) return false;
        List<Biomes.Change> changes = new ArrayList<>(writes.size());
        for (BiomeWrite write : writes) {
            var original = chunk.getNoiseBiome(write.x() >> 2, 0, write.z() >> 2);
            ModBiomes.Type type = ModBiomes.changeFor(write.distancePercent(), write.scale(), original);
            if (type != null) {
                changes.add(new Biomes.Change(write.x(), write.z(), ModBiomes.holder(server.registryAccess(), type),
                        ModBiomes.preserve(type)));
            }
        }
        return Biomes.apply(chunk, changes);
    }

    /**
     * The old {@code stompColumn}: walk the column top-down, transforming at most
     * {@link #MAX_SOLID_DEPTH} solid blocks, depositing the fallout layer / fire on the way.
     * Emits writes instead of applying them.
     */
    protected static void stompColumn(ChunkScan scan, LevelChunk chunk, int x, int z, double distPercent,
                                      RandomSource rand, Block layer) {
        int solidDepth = 0;
        int bottomY = chunk.getMinY();
        int maxY = chunk.getMaxY();
        float stonebrickRes = Blocks.STONE_BRICKS.getExplosionResistance();
        List<FalloutEntry> entries = FalloutConfig.entries();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos posUp = new BlockPos.MutableBlockPos();

        // Start at the surface, not the sky top (chunk-local heightmap; +1 matches Level.getHeight).
        int top = Math.min(maxY, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15) + 1);
        // 1.7 wrote each change into the world at once, so the next (lower) cell saw the column as already
        // transformed: ash lands on the ground under a canopy the sweep just burned away. The scan only
        // emits writes, so it carries the cell it last processed forward instead of re-reading the chunk.
        int lastY = Integer.MIN_VALUE;
        BlockState lastEffective = null;
        // The column as the sweep has left it, for the cells above y that the collapse re-reads.
        BlockState[] effectiveAbove = new BlockState[MAX_SOLID_DEPTH + 1];
        int effectiveTopY = Integer.MIN_VALUE;
        for (int y = top; y >= bottomY; y--) {
            if (solidDepth >= MAX_SOLID_DEPTH) return;

            pos.set(x, y, z);
            BlockState state = chunk.getBlockState(pos);
            Block block = state.getBlock();
            if (state.isAir() || block == layer) continue;

            // 1.7 stomp:164-167: a volcano core turns into its radioactive twin (same behaviour) and the
            // column walk carries on below it without counting it
            if (block instanceof BlockVolcano volcano && !volcano.radioactive) {
                scan.addStateWrite(pos.asLong(),
                        ModTerrainBlocks.volcanoCore(volcano.mode.id(true)).defaultBlockState());
                continue;
            }

            // fallout ash layer on the surface; chance peaks (0.1) at 70% of the scale
            BlockState stateUp = null;
            int upY = y + 1;
            boolean ash = false;
            if (upY <= maxY) {
                stateUp = lastY == upY ? lastEffective : chunk.getBlockState(posUp.set(x, upY, z));
            }
            if (solidDepth == 0 && stateUp != null
                    && BlockFallout.canOccupy(stateUp) && BlockFallout.canSupport(state, chunk, pos)) {
                double d = distPercent / 100.0;
                double chance = 0.1 - Math.pow(d - 0.7, 2.0);
                ash = chance >= rand.nextDouble();
            }

            // fires on flammables inside 65%; 1.7 had already set the ash, so the cell was not air
            if (distPercent < 65 && ((FireBlockAccessor) Blocks.FIRE).hbm$getBurnOdds(state) > 0 && stateUp != null) {
                if (!ash && stateUp.isAir() && rand.nextInt(5) == 0) {
                    scan.addStateWrite(BlockPos.asLong(x, upY, z), Blocks.FIRE.defaultBlockState());
                }
            }

            // the transform table: first matching entry wins
            boolean transformed = false;
            BlockState effective = state;
            for (FalloutEntry entry : entries) {
                BlockState result = entry.eval(y, state, distPercent, rand, bottomY);
                if (result != null) {
                    scan.addStateWrite(pos.asLong(), result);
                    if (entry.isSolid()) solidDepth++;
                    transformed = true;
                    effective = result;
                    break;
                }
            }
            lastY = y;
            lastEffective = effective;
            // shift the remembered column down one cell
            if (effectiveTopY != y + 1) Arrays.fill(effectiveAbove, null);
            System.arraycopy(effectiveAbove, 0, effectiveAbove, 1, effectiveAbove.length - 1);
            effectiveAbove[0] = effective;
            effectiveTopY = y;
            boolean collapses = false;

            // 1.7 stomp:201-214: a soft block over air collapses, with the solid cells above it, as
            // falling blocks (no drops). 1.7 tests the ORIGINAL block's hardness (stone bricks' 6
            // resistance as the bar) and skips multiblock parts, then drops what is now in the world at
            // y .. y + depth, i.e. the transformed cells. The port had restricted this to untransformed cells.
            if (distPercent < 65 && y > bottomY && !(block instanceof BlockMultiblockCore)
                    && !(block instanceof BlockMultiblockCell)) {
                float hardnessHere = state.getDestroySpeed(chunk, pos);
                if (hardnessHere >= 0.0F && hardnessHere <= stonebrickRes) {
                    BlockState below = chunk.getBlockState(posUp.set(x, y - 1, z));
                    if (below.isAir()) {
                        for (int i = 0; i <= solidDepth; i++) {
                            int yy = y + i;
                            if (yy > maxY) break;
                            BlockPos p = new BlockPos(x, yy, z);
                            BlockState sAt = i < effectiveAbove.length && effectiveAbove[i] != null
                                    ? effectiveAbove[i] : chunk.getBlockState(p);
                            if (sAt.isAir()) continue;
                            float h = sAt.getDestroySpeed(chunk, p);
                            if (h >= 0.0F && h <= stonebrickRes) {
                                scan.addFallingMarker(p.asLong(), sAt);
                                if (i == 0) collapses = true;
                            }
                        }
                    }
                }
            }

            // The ash goes in last, against the support as the sweep leaves it. 1.7 set it first and let
            // onNeighborBlockChange silently remove it when the same pass burned the leaves / melted the snow
            // under it or dropped the sand; the end state is ash only on support that is still there.
            if (ash && !collapses && BlockFallout.canSupport(effective, chunk, pos)) {
                scan.addStateWrite(BlockPos.asLong(x, upY, z), layer.defaultBlockState());
            }

            // 1.7 {@code !eval && b.isNormalCube()}: an OPAQUE full cube that gives no redstone power. A full
            // collision shape alone also admits leaves (walkable in modern Minecraft, not a normal cube in 1.7), so
            // three leaves the falloff band had spared stopped the column above the logs under them
            if (!transformed && state.isCollisionShapeFullBlock(chunk, pos)
                    && Compat.isSolidRender(state, chunk, pos) && !state.isSignalSource()) solidDepth++;
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        chunkLoader.clearChunkLoader();
        claimedChunks.clear();
        claimRefs.clear();
        if (level() instanceof ServerLevel server) {
            for (LongIterator it = heldChunks.iterator(); it.hasNext(); ) {
                long packed = it.nextLong();
                Chunks.releaseForLoading(server,
                        ChunkPos.getX(packed), ChunkPos.getZ(packed));
            }
        }
        heldChunks.clear();
        super.remove(reason);
    }

    // NBT

    @Override
    protected void loadData(DataIn input) {
        chunkLoader.markRestoredFromNbt();
        setScale(input.getIntOr("scale", 1));
        layer = input.read("fallout_layer", BuiltInRegistries.BLOCK.byNameCodec()).orElse(null);
        chunksToProcess = fromPairs(input.getIntArray("chunks").orElse(new int[0]));
        outerChunksToProcess = fromPairs(input.getIntArray("outerChunks").orElse(new int[0]));
        gathered = input.getBooleanOr("gathered", !chunksToProcess.isEmpty() || !outerChunksToProcess.isEmpty());
        owner = Owners.load(input);
    }

    @Override
    public @Nullable UUID protectionOwner() {
        return owner;
    }

    @Override
    public void setProtectionOwner(@Nullable UUID owner) {
        this.owner = owner;
    }

    @Override
    protected void saveData(DataOut output) {
        output.putInt("scale", scale);
        if (layer != null) output.store("fallout_layer", BuiltInRegistries.BLOCK.byNameCodec(), layer);
        output.putIntArray("chunks", toPairs(chunksToProcess));
        output.putIntArray("outerChunks", toPairs(outerChunksToProcess));
        output.putBoolean("gathered", gathered);
        Owners.save(output, owner);
    }

    protected static LongArrayList fromPairs(int[] data) {
        LongArrayList list = new LongArrayList(data.length / 2);
        for (int i = 0; i + 1 < data.length; i += 2) list.add(ChunkPos.pack(data[i], data[i + 1]));
        return list;
    }

    protected static int[] toPairs(LongArrayList coords) {
        int[] data = new int[coords.size() * 2];
        int i = 0;
        for (LongIterator it = coords.iterator(); it.hasNext(); ) {
            long packed = it.nextLong();
            data[i++] = ChunkPos.getX(packed);
            data[i++] = ChunkPos.getZ(packed);
        }
        return data;
    }
}
