package com.hbm.portimport.steps;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.engine.Ctx;
import com.hbm.portimport.engine.Step;
import com.hbm.portimport.engine.Unit;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/**
 * {@code advancements} and {@code stats} JSON files. A renamed advancement keeps its progress; one the port completed is
 * completed in Continuum even where the criteria are named differently. Stats follow the item, block and entity renames.
 */
public final class PlayerFilesStep<C extends Ctx> implements Step<C> {
    /** A stat or advancement with no Continuum home: kept in the leftovers. */
    public static final String PARK = "park";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** How a source renames what its players' files name. */
    public interface Renames<C extends Ctx> {
        /** Whether the port wrote this id; every other entry stays as it is. */
        boolean isSource(String id);

        /** Continuum's advancement for one of the port's, or {@link #PARK}. */
        String advancement(String id);

        /** The criteria of a Continuum advancement, or null if there is none. */
        @Nullable List<String> criteria(C ctx, String id);

        /** Continuum's id for a stat key of {@code group}, {@link #PARK}, or null to keep it as it is. */
        @Nullable String stat(String group, String key);
    }

    private final Renames<C> renames;

    public PlayerFilesStep(Renames<C> renames) {
        this.renames = renames;
    }

    @Override
    public String id() {
        return "playerfiles@1";
    }

    @Override
    public boolean applies(C ctx) {
        return Files.isDirectory(ctx.world.resolve("advancements")) || Files.isDirectory(ctx.world.resolve("stats"));
    }

    @Override
    public boolean run(C ctx, @Nullable MinecraftServer server) throws IOException {
        for (Path file : json(ctx.world.resolve("advancements"))) {
            if (ctx.journal.done(id(), ctx.world, file)) continue;
            JsonObject root = read(ctx, file);
            if (root != null) {
                Unit unit = ctx.begin("advancements " + file.getFileName());
                JsonObject converted = null;
                try {
                    converted = advancements(root, ctx, file.getFileName().toString());
                } catch (RuntimeException e) {
                    failed(ctx, unit, file, e);
                }
                if (converted != null) replace(ctx, unit, file, converted);
            }
            ctx.journal.mark(id(), ctx.world, file);
        }
        for (Path file : json(ctx.world.resolve("stats"))) {
            if (ctx.journal.done(id(), ctx.world, file)) continue;
            JsonObject root = read(ctx, file);
            if (root == null) {
                ctx.journal.mark(id(), ctx.world, file);
                continue;
            }
            Unit unit = ctx.begin("stats " + file.getFileName());
            try {
                stats(ctx, file, root);
            } catch (RuntimeException e) {
                failed(ctx, unit, file, e);
                ctx.journal.mark(id(), ctx.world, file);
                continue;
            }
            replace(ctx, unit, file, root);
            ctx.journal.mark(id(), ctx.world, file);
        }
        return true;
    }

    private void stats(C ctx, Path file, JsonObject root) {
        JsonObject stats = root.has("stats") && root.get("stats").isJsonObject() ? root.getAsJsonObject("stats") : null;
        if (stats == null) return;
        for (Map.Entry<String, JsonElement> group : stats.entrySet()) {
            if (!group.getValue().isJsonObject()) continue;
            rename(group.getValue().getAsJsonObject(), group.getKey(), ctx, "stats " + file.getFileName() + " " + group.getKey());
        }
    }

    /** A file whose JSON the conversion cannot take stays as it is, with its text parked. */
    private static void failed(Ctx ctx, Unit unit, Path file, RuntimeException e) throws IOException {
        ctx.abandon(unit);
        ctx.parking.park("player_file", ctx.world.relativize(file).toString(), "not converted: " + e,
                StringTag.valueOf(Files.readString(file, StandardCharsets.UTF_8)));
        ctx.report.line(ctx.world.relativize(file) + " was not converted (" + e + ") and was left as it is");
    }

    private JsonObject advancements(JsonObject root, C ctx, String where) {
        JsonObject out = new JsonObject();
        for (Map.Entry<String, JsonElement> e : root.entrySet()) {
            String id = e.getKey();
            if (!renames.isSource(id) || !e.getValue().isJsonObject()) {
                out.add(id, e.getValue());
                continue;
            }
            String target = renames.advancement(id);
            List<String> criteria = renames.criteria(ctx, target);
            if (target.equals(PARK) || criteria == null) {
                ctx.parking.park("advancement", where, id, StringTag.valueOf(e.getValue().toString()));
                continue;
            }
            JsonObject progress = e.getValue().getAsJsonObject();
            JsonObject deCriteria = progress.has("criteria") ? progress.getAsJsonObject("criteria") : new JsonObject();
            JsonObject newCriteria = new JsonObject();
            boolean done = progress.has("done") && progress.get("done").getAsBoolean();
            String date = deCriteria.entrySet().stream().map(c -> c.getValue().getAsString()).findFirst().orElse(null);
            for (String criterion : criteria) {
                if (deCriteria.has(criterion)) newCriteria.add(criterion, deCriteria.get(criterion));
                else if (done && date != null) newCriteria.addProperty(criterion, date);
            }
            JsonObject converted = new JsonObject();
            converted.add("criteria", newCriteria);
            converted.addProperty("done", newCriteria.size() == criteria.size() && !criteria.isEmpty());
            out.add(target, converted);
            ctx.report.count("advancements converted");
        }
        return out;
    }

    /**
     * Renames the port's keys; a key with no Continuum home is parked. Every key is read before any is written, so a
     * rename onto a key that is itself renamed moves each count once.
     */
    private void rename(JsonObject group, String name, C ctx, String where) {
        Map<String, Long> moved = new LinkedHashMap<>();
        for (String key : List.copyOf(group.keySet())) {
            if (!renames.isSource(key)) continue;
            String target = renames.stat(name, key);
            if (target == null) continue;
            JsonElement value = group.remove(key);
            if (target.equals(PARK) || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
                ctx.parking.park("stat", where, key, StringTag.valueOf(value.toString()));
                continue;
            }
            moved.merge(target, value.getAsLong(), Long::sum);
        }
        for (Map.Entry<String, Long> e : moved.entrySet()) {
            JsonElement existing = group.get(e.getKey());
            group.addProperty(e.getKey(), e.getValue() + (existing == null ? 0 : existing.getAsLong()));
        }
    }

    private static List<Path> json(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) return List.of();
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(p -> p.getFileName().toString().endsWith(".json")).toList();
        }
    }

    /** The file's object, or null for one vanilla could not read either: it stays as it is and its text is parked. */
    private static @Nullable JsonObject read(Ctx ctx, Path file) throws IOException {
        String text = Files.readString(file, StandardCharsets.UTF_8);
        try {
            return JsonParser.parseString(text).getAsJsonObject();
        } catch (RuntimeException e) {
            ctx.parking.park("player_file", ctx.world.relativize(file).toString(), "unreadable: " + e, StringTag.valueOf(text));
            ctx.report.line(ctx.world.relativize(file) + " cannot be read and was left as it is");
            return null;
        }
    }

    /** Commits the unit, then swaps the converted file in; a crash in between converts the original again. */
    private static void replace(Ctx ctx, Unit unit, Path file, JsonObject root) throws IOException {
        Path tmp = file.resolveSibling(file.getFileName() + ctx.names.scratch());
        AtomicNbt.writeSynced(GSON.toJson(root).getBytes(StandardCharsets.UTF_8), tmp);
        ctx.commit(unit);
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
