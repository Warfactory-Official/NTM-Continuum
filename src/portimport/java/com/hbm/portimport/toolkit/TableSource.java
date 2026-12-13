package com.hbm.portimport.toolkit;

import com.hbm.Constants;
import com.hbm.portimport.Env;
import com.hbm.portimport.Era;
import com.hbm.portimport.Source;
import com.hbm.portimport.engine.Ctx;
import com.hbm.portimport.engine.ImportState;
import com.hbm.portimport.engine.Step;
import com.hbm.portimport.steps.BackupStep;
import com.hbm.portimport.steps.LiveStep;
import com.hbm.portimport.steps.PlayerFilesStep;
import com.hbm.portimport.steps.PlayersStep;
import com.hbm.portimport.steps.RegionsStep;
import com.hbm.portimport.steps.SavedDataStep;
import com.hbm.portimport.target.Continuum;
import dev.golem.core.platform.Platform;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/**
 * A port converted mostly through its tables: found by its mod list or namespace, its chunks, entities, players, stats
 * and saved data converted by {@link TableChunks}, {@link TableCtx} and the {@link Tables}, its multiblocks rebuilt
 * from their cores. A port's source extends this and overrides the hooks its data needs.
 */
public abstract class TableSource implements Source<TableCtx> {
    /** Player data the loaders keep per mod, whose port keys are parked and removed. */
    private static final List<String> LOADER_DATA = List.of("neoforge:attachments", "NeoForgeData", "ForgeCaps", "ForgeData");
    private final String id;
    private final String displayName;
    private final String shortName;
    private final String modId;
    private final List<String> namespaces;
    private final String folder;
    private @Nullable LiveStep<TableCtx> live;
    private @Nullable Tables tables;
    private @Nullable List<Step<? super TableCtx>> steps;

    protected TableSource(String id, String displayName, String shortName, String modId, List<String> namespaces, String folder) {
        this.id = id;
        this.displayName = displayName;
        this.shortName = shortName;
        this.modId = modId;
        this.namespaces = namespaces;
        this.folder = folder;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String displayName() {
        return displayName;
    }

    @Override
    public String shortName() {
        return shortName;
    }

    @Override
    public String modId() {
        return modId;
    }

    /**
     * The port opened a converted world again: once Continuum has saved it, level.dat no longer names the port, so the
     * loader's mismatch report naming it means the port saved the world since. Those saves are never converted.
     */
    @Override
    public @Nullable String warning(Path world, ImportState state, Env env, boolean reopened) {
        boolean converted = "done".equals(state.status()) || "partial".equals(state.status());
        String previous = reopened || !converted ? null : env.previousVersion(modId);
        if (previous == null) return null;
        return displayName + " " + previous + " opened this world after it was converted. What it saved since then is not converted; "
                + "the backup made by the import is next to the world.";
    }

    public synchronized Tables tables() {
        if (tables == null) {
            tables = new Tables(namespaces, folder);
            configure(tables);
        }
        return tables;
    }

    protected void configure(Tables tables) {}

    protected List<String> dataPrefixes() {
        return List.of();
    }

    /** Converters for the port's saved-data files, by file name without {@code .dat}. */
    protected Map<String, SavedDataStep.Handler<TableCtx>> savedData() {
        return Map.of();
    }

    protected TableChunks<TableCtx> chunks() {
        return new TableChunks<>();
    }

    @Override
    public Detection detect(Path world, Env env) throws IOException {
        return PortDetection.detect(world, env, modId, namespaces, dataPrefixes());
    }

    @Override
    public TableCtx context(Path world, @Nullable MinecraftServer server) throws IOException {
        return new TableCtx(this, world, liveOrder(), tables(), server);
    }

    /** Kinds of live work beyond the multiblock cores, done after them in this order by {@link #live(TableCtx, ServerLevel, String, CompoundTag)}. */
    protected List<String> liveKinds() {
        return List.of();
    }

    /** Does one record of a kind from {@link #liveKinds()} once its level is loaded; it must be safe to do again. */
    protected void live(TableCtx ctx, ServerLevel level, String kind, CompoundTag record) {
        throw new IllegalStateException("no live work of kind " + kind);
    }

    /** Every live kind in run order, the cores first: the kinds a port's context is made with. */
    protected final List<String> liveOrder() {
        List<String> order = new ArrayList<>();
        order.add(Ctx.CORES);
        order.addAll(liveKinds());
        return order;
    }

    @Override
    public void prepare(ImportState state, TableCtx ctx) throws IOException {
        ctx.portVersion = state.sourceVersion();
    }

    @Override
    public synchronized List<Step<? super TableCtx>> steps() {
        if (steps == null) steps = List.copyOf(buildSteps());
        return steps;
    }

    /** The steps in run order, asked once; a port adds its own by inserting into this list. */
    protected List<Step<? super TableCtx>> buildSteps() {
        return new ArrayList<>(List.of(
                new BackupStep<>(),
                new RegionsStep<>(chunks()),
                new PlayersStep<TableCtx>(ctx -> (player, where) -> player(ctx, player, where)),
                new PlayerFilesStep<>(new Renames()),
                new SavedDataStep<>(dataPrefixes(), savedData(), this::convertsDimension),
                live()));
    }

    /** Whether this import converts a dimension's saved data now; false leaves its files for a later step. */
    protected boolean convertsDimension(TableCtx ctx, String dim) {
        return true;
    }

    /** The level live work recorded under {@code dim} goes to, also under a name the dimension had in the port. */
    protected @Nullable ServerLevel liveLevel(MinecraftServer server, String dim) {
        ResourceLocation id = ResourceLocation.tryParse(dim);
        return id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
    }

    @Override
    public synchronized LiveStep<TableCtx> live() {
        if (live == null) live = new LiveStep<>(liveOrder(), new LiveStep.Handler<>() {
            @Override
            public void apply(TableCtx ctx, ServerLevel level, String kind, CompoundTag record, String id) {
                if (kind.equals(Ctx.CORES)) LiveStep.rebuild(ctx, level, record);
                else live(ctx, level, kind, record);
            }

            @Override
            public @Nullable ServerLevel level(MinecraftServer server, String dim) {
                return liveLevel(server, dim);
            }
        });
        return live;
    }

    /**
     * Every table row that is a plain rename: one row for the id, any data, nothing carried over. A rename into a mod
     * that is not loaded (NTM: Space) is left out: its stacks are parked when converted.
     */
    @Override
    public List<Alias> aliases() {
        List<Alias> out = new ArrayList<>();
        Tables t = tables();
        t.blocks.rows().forEach((from, rows) -> {
            BlockTable.Row row = rows.get(0);
            if (rows.size() == 1 && row.match().isEmpty() && row.state().isEmpty() && row.action() == BlockTable.Action.MAP)
                out.add(new Alias("block", from, row.target()));
        });
        t.items.rows().forEach((from, rows) -> {
            ItemTable.Row row = rows.get(0);
            if (rows.size() == 1 && row.match().isEmpty() && row.components().size() == 0 && row.gives() == row.takes() && !row.parks()) out.add(new Alias("item", from, row.target()));
        });
        t.entities.rows().forEach((from, to) -> {
            if (!from.equals("*") && !to.equals(IdTable.PARK)) out.add(new Alias("entity_type", from, to));
        });
        out.removeIf(alias -> !loaded(alias.to()));
        return out;
    }

    private static boolean loaded(String id) {
        String ns = id.substring(0, Math.max(0, id.indexOf(':')));
        return ns.equals("minecraft") || ns.equals(Constants.MOD_ID) || Platform.isModLoaded(ns);
    }

    /**
     * One player's tag: its stacks, and the port's keys in the loaders' per-mod data and its mob effects, which are
     * parked and removed. A port with more player data overrides this and calls it.
     */
    protected void player(TableCtx ctx, CompoundTag player, String where) {
        ctx.held(player, where);
        for (String key : LOADER_DATA) {
            if (!player.contains(key, Tag.TAG_COMPOUND)) continue;
            CompoundTag data = player.getCompound(key);
            for (String name : List.copyOf(data.getAllKeys())) {
                if (!ownKey(name)) continue;
                ctx.park("player_data", where + " " + key, name, data.get(name));
                data.remove(name);
            }
        }
        for (String key : List.of("active_effects", "ActiveEffects")) {
            if (!player.contains(key, Tag.TAG_LIST)) continue;
            ListTag effects = player.getList(key, Tag.TAG_COMPOUND);
            for (int i = effects.size() - 1; i >= 0; i--) {
                CompoundTag effect = effects.getCompound(i);
                String effectId = effect.contains("forge:id") ? effect.getString("forge:id") : effect.getString("id");
                if (!ctx.tables.isSource(effectId)) continue;
                ctx.park("effect", where, effectId, effect);
                effects.remove(i);
            }
        }
    }

    /** A loader-data key the port wrote: {@code <ns>:...} or {@code <ns>_...}. */
    private boolean ownKey(String key) {
        for (String ns : namespaces) if (key.startsWith(ns + ":") || key.startsWith(ns + "_")) return true;
        return false;
    }

    /** Advancements by the advancements table, stats by the block, entity and item tables. */
    private final class Renames implements PlayerFilesStep.Renames<TableCtx> {
        @Override
        public boolean isSource(String id) {
            return tables().isSource(id);
        }

        @Override
        public String advancement(String id) {
            String to = tables().advancements.get(id);
            return to == null ? PlayerFilesStep.PARK : to;
        }

        @Override
        public @Nullable List<String> criteria(TableCtx ctx, String id) {
            return ctx.server == null || id.equals(PlayerFilesStep.PARK) ? null : Era.CURRENT.advancementCriteria(ctx.server, id);
        }

        @Override
        public String stat(String group, String key) {
            String to = switch (group) {
                case "minecraft:mined" -> tables().blocks.targetOf(key);
                case "minecraft:killed", "minecraft:killed_by" -> tables().entities.get(key);
                default -> tables().items.targetOf(key);
            };
            boolean known = to != null && (Continuum.hasItem(to) || Continuum.hasBlock(to) || Continuum.hasEntity(to));
            return known ? to : PlayerFilesStep.PARK;
        }
    }
}
