package com.hbm.portimport.steps;

import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.engine.Ctx;
import com.hbm.portimport.engine.Dimensions;
import com.hbm.portimport.engine.Step;
import com.hbm.portimport.engine.Unit;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.stream.Stream;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/**
 * The port's saved-data files ({@code <dim>/data/<name>.dat}) in every dimension, each once through the journal. Each
 * file is parked whole first, then its handler writes what Continuum keeps of it; a file with no handler stays parked.
 * The port's files stay where they are: Continuum reads none of their names.
 */
public final class SavedDataStep<C extends Ctx> implements Step<C> {
    /** Converts one of the port's files into Continuum's saved data in {@code folder}, the dimension's folder. */
    public interface Handler<C extends Ctx> {
        void convert(C ctx, String dim, Path folder, CompoundTag content) throws IOException;

        /** Whether a file of this name is the port's at all; one that is not is left alone, neither parked nor journaled. */
        default boolean claims(Path folder, CompoundTag content) {
            return true;
        }
    }

    private final List<String> prefixes;
    private final Map<String, Handler<C>> handlers;
    private final BiPredicate<C, String> converts;

    /** {@code prefixes}: the port's file names start with one of these; {@code handlers}: by file name without {@code .dat}. */
    public SavedDataStep(List<String> prefixes, Map<String, Handler<C>> handlers) {
        this(prefixes, handlers, (ctx, dim) -> true);
    }

    /** {@code converts}: false for a dimension left in the port's shape, whose files stay unjournaled for a later step. */
    public SavedDataStep(List<String> prefixes, Map<String, Handler<C>> handlers, BiPredicate<C, String> converts) {
        this.prefixes = prefixes;
        this.handlers = handlers;
        this.converts = converts;
    }

    @Override
    public String id() {
        return "saveddata@1";
    }

    @Override
    public boolean applies(C ctx) {
        return !prefixes.isEmpty() || !handlers.isEmpty();
    }

    @Override
    public boolean run(C ctx, @Nullable MinecraftServer server) throws IOException {
        Map<String, Path> dims = Dimensions.withData(ctx.world);
        dims.keySet().removeIf(dim -> !converts.test(ctx, dim));
        convert(ctx, dims, id());
        return true;
    }

    /** The files of {@code dims} (id to folder), each journaled under {@code step}; also for a step that moved them. */
    public void convert(C ctx, Map<String, Path> dims, String step) throws IOException {
        for (Map.Entry<String, Path> dim : dims.entrySet()) {
            Path data = dim.getValue().resolve("data");
            if (!Files.isDirectory(data)) continue;
            List<Path> files;
            try (Stream<Path> list = Files.list(data)) {
                files = list.filter(p -> claims(p.getFileName().toString())).sorted().toList();
            }
            for (Path file : files) {
                if (ctx.journal.done(step, ctx.world, file)) continue;
                String name = file.getFileName().toString();
                name = name.substring(0, name.length() - ".dat".length());
                String where = dim.getKey() + " " + name;
                Handler<C> handler = handlers.get(name);
                if (handler != null && !claimed(handler, dim.getValue(), file)) continue;
                Unit unit = ctx.begin("saved data " + where);
                try {
                    CompoundTag content = AtomicNbt.readCompressed(file);
                    ctx.parking.park("saved_data", where, name, content);
                    if (handler != null) handler.convert(ctx, dim.getKey(), dim.getValue(), content);
                    ctx.report.count(handler == null ? "saved data parked" : "saved data converted");
                } catch (IOException | RuntimeException e) {
                    // kept whole as its bytes; the file stays where it is
                    ctx.abandon(unit);
                    unit = ctx.begin("saved data " + where);
                    ctx.parking.park("saved_data", where, "unreadable: " + e, new ByteArrayTag(Files.readAllBytes(file)));
                    ctx.report.line(where + " could not be converted (" + e + ") and was kept in the leftovers");
                }
                ctx.commit(unit);
                ctx.journal.mark(step, ctx.world, file);
            }
        }
    }

    private static <C extends Ctx> boolean claimed(Handler<C> handler, Path folder, Path file) {
        try {
            return handler.claims(folder, AtomicNbt.readCompressed(file));
        } catch (IOException | RuntimeException e) {
            // an unreadable file is the port's: the conversion parks its bytes
            return true;
        }
    }

    private boolean claims(String file) {
        if (!file.endsWith(".dat")) return false;
        String name = file.substring(0, file.length() - ".dat".length());
        if (handlers.containsKey(name)) return true;
        for (String prefix : prefixes) if (name.startsWith(prefix)) return true;
        return false;
    }
}
