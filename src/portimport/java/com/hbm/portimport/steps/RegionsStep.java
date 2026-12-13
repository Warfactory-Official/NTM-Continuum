package com.hbm.portimport.steps;

import com.hbm.Constants;
import com.hbm.portimport.engine.Ctx;
import com.hbm.portimport.engine.Dimensions;
import com.hbm.portimport.engine.RegionIo;
import com.hbm.portimport.engine.Step;
import com.hbm.portimport.engine.Unit;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.UnaryOperator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;

/**
 * Terrain ({@code region/}) and entity ({@code entities/}) files of every dimension, one file per worker. The source's
 * terrain converter decides which chunks change (a chunk it returns null for stays as it is); entity files are
 * converted whole, once, through the journal.
 */
public final class RegionsStep<C extends Ctx> implements Step<C> {
    /** What a source does with one dimension's chunks. */
    public interface Chunks<C extends Ctx> {
        /** The dimensions to convert. */
        default Map<String, Path> dimensions(C ctx) throws IOException {
            return Dimensions.all(ctx.world);
        }

        /**
         * Converts one terrain chunk, or returns null to keep it; one converter per region file. It must return null for a
         * chunk it already converted: a crash before the journal line hands the swapped file to it again.
         */
        UnaryOperator<CompoundTag> terrain(C ctx, String dim);

        /** Converts the entities of one entity chunk in place; one converter per entity file. */
        BiConsumer<ListTag, String> entities(C ctx, String dim);
    }

    private final Chunks<C> chunks;

    public RegionsStep(Chunks<C> chunks) {
        this.chunks = chunks;
    }

    @Override
    public String id() {
        return "regions@1";
    }

    @Override
    public boolean applies(C ctx) {
        return true;
    }

    @Override
    public boolean run(C ctx, MinecraftServer server) throws IOException {
        convert(ctx, chunks.dimensions(ctx));
        return true;
    }

    /** Also for an addon's dimensions moved in after this step ran. */
    public void convert(C ctx, Map<String, Path> dims) throws IOException {
        List<Runnable> jobs = new ArrayList<>();
        for (Map.Entry<String, Path> dim : dims.entrySet()) {
            for (Path file : RegionIo.regionFiles(dim.getValue().resolve("region")))
                jobs.add(() -> terrain(ctx, dim.getKey(), file));
            for (Path file : RegionIo.regionFiles(dim.getValue().resolve("entities")))
                jobs.add(() -> entities(ctx, dim.getKey(), file));
        }
        AtomicInteger finished = new AtomicInteger();
        int total = jobs.size();
        try {
            jobs.parallelStream().forEach(job -> {
                job.run();
                int n = finished.incrementAndGet();
                if (n % 16 == 0 || n == total) Constants.LOG.info("{} import: {} of {} region files", ctx.source.shortName(), n, total);
            });
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
    }

    private void terrain(C ctx, String dim, Path file) {
        rewrite(ctx, "terrain " + dim + " " + file.getFileName(), dim + " " + file.getFileName(), file, chunks.terrain(ctx, dim));
    }

    /**
     * Entity chunks carry no source stamp, so each converted one is marked: a crash between the file swap and the journal
     * line converts the file again, and the marked chunks are passed over instead of converted twice.
     */
    private void entities(C ctx, String dim, Path file) {
        if (ctx.journal.done(id(), ctx.world, file)) return;
        BiConsumer<ListTag, String> converter = chunks.entities(ctx, dim);
        String where = dim + " entities " + file.getFileName();
        String done = ctx.names.converted();
        rewrite(ctx, "entities " + dim + " " + file.getFileName(), where, file, chunk -> {
            if (chunk.getBoolean(done)) return null;
            converter.accept(chunk.getList("Entities", Tag.TAG_COMPOUND), where);
            chunk.putBoolean(done, true);
            return chunk;
        });
        try {
            ctx.journal.mark(id(), ctx.world, file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Each chunk is a part of the file's unit: a run after a crash converts only the chunks the source's converter still
     * takes, and the records of those it passes over stay. A chunk whose conversion fails keeps none of what it recorded.
     */
    public static void rewrite(Ctx ctx, String unitName, String where, Path file, UnaryOperator<CompoundTag> convert) {
        Unit unit = ctx.begin(unitName);
        try {
            int changed = RegionIo.rewrite(file, ctx.names.scratch(), new RegionIo.Hooks() {
                @Override
                public @Nullable CompoundTag convert(ChunkPos pos, CompoundTag chunk) {
                    unit.part(pos.x + "," + pos.z);
                    CompoundTag out = convert.apply(chunk);
                    unit.endPart(out != null);
                    return out;
                }

                @Override
                public void damaged(ChunkPos pos, Tag data, String why) {
                    unit.part(pos.x + "," + pos.z);
                    ctx.parking.park("chunk", where + " chunk " + pos.x + "," + pos.z, why, data);
                    unit.endPart(true);
                    ctx.report.line("chunk " + pos.x + "," + pos.z + " in " + where + " " + why + "; kept in the leftovers");
                    ctx.report.count("chunks damaged");
                }

                @Override
                public void beforeSwap() throws IOException {
                    ctx.commit(unit);
                }
            });
            // a chunk kept as it was can still have parked something, with nothing in the file to swap
            if (changed == 0 && unit.touchedAny()) ctx.commit(unit);
            else if (changed == 0) ctx.abandon(unit);
        } catch (IOException e) {
            ctx.abandon(unit);
            if (Files.isRegularFile(file) && !RegionIo.opens(file)) {
                ctx.report.line(where + " cannot be opened and was left as it is: " + e);
                ctx.report.count("region files damaged");
                return;
            }
            throw new UncheckedIOException(e);
        }
    }
}
