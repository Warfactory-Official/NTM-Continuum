package com.hbm.portimport.steps;

import com.hbm.blocks.multiblock.ImportedCells;
import com.hbm.portimport.Era;
import com.hbm.portimport.engine.Ctx;
import com.hbm.portimport.engine.Step;
import com.hbm.portimport.engine.Unit;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/**
 * Work that needs loaded levels, such as multiblock cells from Continuum's live footprints (so footprint fixes carry
 * over) with the core index filled. The source's {@link Handler} does each kind of record. Done in slices against a
 * deadline. Every record must be safe to do again, so a crash redoes them all: what a record parks replaces what it
 * parked before. The levels are saved before the records are dropped.
 */
public final class LiveStep<C extends Ctx> implements Step<C> {
    /** Does one record of one kind in its level. */
    public interface Handler<C extends Ctx> {
        void apply(C ctx, ServerLevel level, String kind, CompoundTag record, String id);

        /** The list a kind of work reads; a kind may share another's records. */
        default String listOf(String kind) {
            return kind;
        }

        /** Whether a record of this kind waits for its dimension to exist; false drops it with its list's own record. */
        default boolean waits(String kind) {
            return true;
        }

        /** The level a record's dimension names, also under a name it had before. */
        default @Nullable ServerLevel level(MinecraftServer server, String dim) {
            ResourceLocation id = ResourceLocation.tryParse(dim);
            return id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        }
    }

    private record Work(String kind, CompoundTag record, String id) {}

    private final List<String> order;
    private final Handler<C> handler;
    private @Nullable C ctx;
    private boolean done;
    private final Deque<Work> queue = new ArrayDeque<>();
    private final Map<String, List<CompoundTag>> waiting = new LinkedHashMap<>();
    private final TreeSet<String> missing = new TreeSet<>();
    private final Set<ServerLevel> touched = new HashSet<>();

    /** {@code order}: the kinds in the order they are done. */
    public LiveStep(List<String> order, Handler<C> handler) {
        this.order = order;
        this.handler = handler;
    }

    @Override
    public String id() {
        return "live@1";
    }

    @Override
    public Phase phase() {
        return Phase.LIVE;
    }

    @Override
    public boolean applies(C ctx) {
        for (String kind : ctx.kinds())
            if (!ctx.list(kind).isEmpty()) return true;
        return false;
    }

    @Override
    public boolean run(C ctx, @Nullable MinecraftServer server) throws IOException {
        slice(ctx, server, Long.MAX_VALUE);
        return true;
    }

    @Override
    public @Nullable String waitsFor(C ctx) {
        return missing.isEmpty() ? null : "dimension " + String.join(", ", missing);
    }

    /**
     * Works until {@code deadline} ({@link System#nanoTime}), one record at least; true once everything this start can
     * do is done.
     */
    public boolean slice(C ctx, MinecraftServer server, long deadline) throws IOException {
        if (this.ctx != ctx) start(ctx);
        if (done) return true;
        boolean first = true;
        while (!queue.isEmpty()) {
            // at least one record per slice, so a slow tick still makes progress
            if (!first && System.nanoTime() > deadline) {
                ctx.flushGlobal();
                return false;
            }
            first = false;
            Work work = queue.poll();
            String dim = work.record.getString("dim");
            ServerLevel level = dim.isEmpty() ? server.overworld() : handler.level(server, dim);
            if (level == null) {
                if (handler.waits(work.kind)) waiting.computeIfAbsent(work.kind, k -> new ArrayList<>()).add(work.record);
                missing.add(dim);
                continue;
            }
            touched.add(level);
            ctx.parking.during(work.id);
            try {
                handler.apply(ctx, level, work.kind, work.record, work.id);
            } catch (RuntimeException e) {
                // a record Continuum's own code throws on is kept and passed over, so the phase still finishes
                String where = work.kind + " " + dim + " " + BlockPos.of(work.record.getLong("pos")).toShortString();
                ctx.parking.park("live_record", where, e.toString(), work.record);
                ctx.report.line(where + " failed (" + e + "); kept in the leftovers");
                ctx.report.count("live records failed");
            } finally {
                ctx.parking.during(null);
            }
        }
        finish(ctx);
        return true;
    }

    /** Lets go of the run, its records and the levels it touched. */
    public void reset() {
        ctx = null;
        done = false;
        queue.clear();
        waiting.clear();
        missing.clear();
        touched.clear();
    }

    private void start(C ctx) {
        this.ctx = ctx;
        done = false;
        queue.clear();
        waiting.clear();
        missing.clear();
        touched.clear();
        Set<String> seen = new HashSet<>();
        for (String kind : order) {
            for (CompoundTag record : ctx.list(handler.listOf(kind))) {
                String id = id(kind, record);
                if (seen.add(id)) queue.add(new Work(kind, record, id));
            }
        }
    }

    /** The same id in every run: the record's kind and content, without the shard bookkeeping. */
    public static String id(String kind, CompoundTag record) {
        CompoundTag content = record.copy();
        content.remove("unit");
        content.remove(Unit.PART);
        return kind + "|" + content.getLong("pos") + "|" + Integer.toHexString(content.toString().hashCode());
    }

    /** Places a recorded core's cells from Continuum's footprint: the {@link Ctx#CORES} work every source can use. */
    public static void rebuild(Ctx ctx, ServerLevel level, CompoundTag record) {
        BlockPos pos = BlockPos.of(record.getLong("pos"));
        ImportedCells.Result result = ImportedCells.rebuild(level, pos);
        ctx.report.count("multiblocks rebuilt");
        ctx.report.count("multiblock cells placed", result.placed());
        ctx.report.count("multiblock cells blocked", result.blocked());
        if (result.blocked() > 0)
            ctx.report.line("multiblock " + record.getString("block") + " at " + pos.toShortString() + ": "
                    + result.blocked() + " cell(s) blocked by other blocks, left out");
    }

    /**
     * Everything this start could reach is done. Its levels are saved first: until then what the records placed exists
     * only in memory, and the records are about to be dropped. Waiting records are kept for a later start.
     */
    private void finish(C ctx) throws IOException {
        for (ServerLevel level : touched) level.save(null, true, false);
        // a loader may write saved data (the core index, the power graph) on its own IO thread
        Era.CURRENT.flushSavedData();
        touched.clear();
        ctx.finishLive(waiting);
        if (!waiting.isEmpty()) ctx.report.line("live work for dimension(s) " + missing + " waits until they exist");
        done = true;
    }
}
