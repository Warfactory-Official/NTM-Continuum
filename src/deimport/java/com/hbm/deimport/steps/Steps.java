package com.hbm.deimport.steps;

import com.hbm.deimport.engine.DeCtx;
import com.hbm.deimport.source.de7.ChunkConverter;
import com.hbm.deimport.source.de7.Players;
import com.hbm.deimport.source.de7.WorldTables;
import com.hbm.deimport.target.ContinuumTarget;
import com.hbm.delegacy.DeAddons;
import com.hbm.delegacy.de7.Tables;
import com.hbm.delegacy.de7.Walker;
import com.hbm.portimport.Era;
import com.hbm.portimport.engine.Ctx;
import com.hbm.portimport.engine.Dimensions;
import com.hbm.portimport.engine.Step;
import com.hbm.portimport.steps.BackupStep;
import com.hbm.portimport.steps.LiveStep;
import com.hbm.portimport.steps.PlayerFilesStep;
import com.hbm.portimport.steps.PlayersStep;
import com.hbm.portimport.steps.RegionsStep;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Every DE step in run order. A done step never runs again; a step added here later also runs in worlds already
 * imported, where it finds the leftovers and the backup. A DE addon's converter adds its own steps with {@link #add}.
 */
public final class Steps {
    /** The live phase, which the importer also drives tick by tick. */
    public static final LiveStep<DeCtx> LIVE = live();
    public static final List<Step<? super DeCtx>> ALL = List.of(
            new BackupStep<>(),
            new SubLevelsStep(),
            new AirshipPlotsStep(),
            regions(),
            players(),
            playerFiles(),
            new SavedDataStep(),
            new RadiationStep(),
            new RbmkDialsStep(),
            LIVE);
    private static final Map<String, List<Step<? super DeCtx>>> ADDED = new ConcurrentHashMap<>();

    private Steps() {}

    public static LiveStep<DeCtx> live() {
        return new LiveStep<>(List.of("stale", Ctx.CORES, "pads", "plotcells", "conductors", "radiation", "piles", "loot", "entities"), new Live());
    }

    public static RegionsStep<DeCtx> regions() {
        return new RegionsStep<>(new Chunks());
    }

    public static PlayersStep<DeCtx> players() {
        return new PlayersStep<>(ctx -> player(ctx, new Walker(ctx)));
    }

    /** Converts a DE player through a walker the caller keeps. */
    public static PlayersStep.Converter player(DeCtx ctx, Walker walker) {
        return (player, where) -> Players.convert(player, walker, ctx, where);
    }

    public static PlayerFilesStep<DeCtx> playerFiles() {
        return new PlayerFilesStep<>(new Renames());
    }

    /** Runs {@code step} right before the step named {@code before}, such as {@code regions}. */
    public static void add(String before, Step<? super DeCtx> step) {
        if (ALL.stream().noneMatch(s -> name(s).equals(before))) throw new IllegalArgumentException("no step " + before);
        ADDED.computeIfAbsent(before, b -> new CopyOnWriteArrayList<>()).add(step);
    }

    public static List<Step<? super DeCtx>> all() {
        List<Step<? super DeCtx>> out = new ArrayList<>();
        for (Step<? super DeCtx> step : ALL) {
            out.addAll(ADDED.getOrDefault(name(step), List.of()));
            out.add(step);
        }
        return out;
    }

    private static String name(Step<?> step) {
        return step.id().substring(0, step.id().indexOf('@'));
    }

    /** DE chunks carry its stamp; dimensions of addons left for later keep DE's shape. */
    private static final class Chunks implements RegionsStep.Chunks<DeCtx> {
        @Override
        public Map<String, Path> dimensions(DeCtx ctx) throws IOException {
            return Dimensions.without(Dimensions.all(ctx.world), ctx.deferredAddons);
        }

        @Override
        public UnaryOperator<CompoundTag> terrain(DeCtx ctx, String dim) {
            return new ChunkConverter(ctx, dim)::convert;
        }

        @Override
        public BiConsumer<ListTag, String> entities(DeCtx ctx, String dim) {
            return new Walker(ctx)::walkList;
        }
    }

    /** DE's renames: its own custom stats have no Continuum home. */
    private static final class Renames implements PlayerFilesStep.Renames<DeCtx> {
        @Override
        public boolean isSource(String id) {
            return DeAddons.isSource(id);
        }

        @Override
        public String advancement(String id) {
            return WorldTables.get().advancements.getOrDefault(id, DeAddons.rename(id));
        }

        @Override
        public @Nullable List<String> criteria(DeCtx ctx, String id) {
            return ctx.target.advancementCriteria(id);
        }

        @Override
        public @Nullable String stat(String group, String key) {
            Map<String, String> table = switch (group) {
                case "minecraft:mined" -> WorldTables.get().blocks;
                case "minecraft:killed", "minecraft:killed_by" -> Tables.get().entities;
                default -> Tables.get().items;
            };
            String rule = group.equals("minecraft:custom") ? PlayerFilesStep.PARK : table.getOrDefault(DeAddons.key(key), table.get(key));
            if (rule == null && !key.startsWith("hbm:")) rule = DeAddons.rename(key);
            if (rule == null) return null;
            return DeAddons.isTarget(rule) ? rule.split("\\[")[0] : PlayerFilesStep.PARK;
        }
    }

    /**
     * DE's live work: multiblock cells, its radiation set pocket by pocket, and its lazy loot rolled into Continuum
     * containers that keep none. A rolled container carries the record's id inside its chunk.
     */
    private static final class Live implements LiveStep.Handler<DeCtx> {
        @Override
        public void apply(DeCtx ctx, ServerLevel level, String kind, CompoundTag record, String id) {
            BlockPos pos = BlockPos.of(record.getLong("pos"));
            switch (kind) {
                case Ctx.CORES -> LiveStep.rebuild(ctx, level, record);
                case "plotcells" -> ctx.report.count("airship cells indexed", ContinuumTarget.indexCells(level, pos, record.getLongArray("cells")));
                case "stale" -> ctx.report.count("misplaced airship records removed", ContinuumTarget.dropStale(level, pos, record));
                case "pads" -> {
                    if (ContinuumTarget.settleRedstone(level, pos)) ctx.report.count("powered launch pads settled");
                }
                case "conductors" -> {
                    if (record.getBoolean("plot")) ContinuumTarget.joinPlotConductor(level, pos);
                    else ContinuumTarget.announceConductor(level, pos);
                    ctx.report.count("conductors joined");
                }
                case "radiation" -> ContinuumTarget.setRadiation(level, pos, record.getDouble("density"));
                case "piles" -> {
                    int[] box = record.getIntArray("box");
                    if (box.length == 6) ctx.report.count("pile blocks linked", ContinuumTarget.linkPile(level, pos, box));
                }
                case "loot" -> loot(ctx, level, record, pos, id);
                case "entities" -> entity(ctx, level, record);
                default -> throw new IllegalStateException(kind);
            }
        }

        @Override
        public String listOf(String kind) {
            return kind.equals("pads") ? Ctx.CORES : kind;
        }

        @Override
        public boolean waits(String kind) {
            return !kind.equals("pads");
        }

        /** A record an earlier run wrote under a DE addon's dimension name finds the level under its Continuum name. */
        @Override
        public @Nullable ServerLevel level(MinecraftServer server, String dim) {
            for (String name : new String[]{dim, DeAddons.rename(dim)}) {
                ResourceLocation id = ResourceLocation.tryParse(name);
                ServerLevel level = id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
                if (level != null) return level;
            }
            return null;
        }

        private static void loot(DeCtx ctx, ServerLevel level, CompoundTag record, BlockPos pos, String id) {
            LootTable table = level.getServer().reloadableRegistries().getLootTable(
                    ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.parse(record.getString("table"))));
            BlockEntity be = level.getBlockEntity(pos);
            if (table == LootTable.EMPTY || !(be instanceof Container container)) {
                ctx.parking.park("loot_table", record.getString("dim") + " " + pos.toShortString(), record.getString("table"), record);
                return;
            }
            CompoundTag data = Era.CURRENT.persistentData(be);
            if (id.equals(data.getString(ctx.names.liveMark()))) return;
            table.fill(container, new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                    .create(LootContextParamSets.CHEST), record.getLong("seed"));
            data.putString(ctx.names.liveMark(), id);
            container.setChanged();
            ctx.report.count("loot tables rolled");
        }

        private static void entity(DeCtx ctx, ServerLevel overworld, CompoundTag record) {
            CompoundTag nbt = record.getCompound("nbt");
            Map<String, Tag> lost = ContinuumTarget.entityLost(overworld, nbt, record.getBoolean("player"));
            if (lost == null) {
                ctx.report.count("entities unchecked");
                return;
            }
            for (Map.Entry<String, Tag> field : lost.entrySet())
                ctx.parking.park("entity_field", record.getString("where") + " " + field.getKey(), nbt.getString("id"), field.getValue());
            ctx.report.count("entity fields parked", lost.size());
            ctx.report.count("entities checked");
        }
    }
}
