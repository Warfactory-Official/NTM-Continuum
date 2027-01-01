package com.hbm.portimport.source.modernized;

import com.hbm.handler.pollution.PollutionSavedData;
import com.hbm.handler.pollution.PollutionSavedData.PollutionData;
import com.hbm.handler.pollution.PollutionType;
import com.hbm.portimport.Era;
import com.hbm.portimport.toolkit.ChunkRadiation;
import dev.golem.core.Ids;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.satellites.SatelliteHorizons;
import java.nio.file.Path;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/** The import's live work beyond the cores: chunk radiation, satellites and loot crates, each needing a loaded level. */
final class ModernizedLive {
    private ModernizedLive() {}

    static void apply(TableCtx ctx, ServerLevel level, String kind, CompoundTag record) {
        switch (kind) {
            case ModernizedSource.RADIATION -> radiation(ctx, level, record);
            case ModernizedSource.SATELLITES -> satellite(ctx, level, record);
            case ModernizedSource.LOOT -> loot(ctx, level, record);
            case ModernizedSource.POLLUTION -> pollution(ctx, level, record);
            default -> throw new IllegalStateException("no live work of kind " + kind);
        }
    }

    /** The port keeps one radiation value per chunk, everywhere in it; every pocket of the chunk takes it. */
    private static void radiation(TableCtx ctx, ServerLevel level, CompoundTag record) {
        ChunkRadiation.chunk(level, record.getInt("cx"), record.getInt("cz"), record.getFloat("rad"), false);
        ctx.report.count("chunk radiation set");
    }

    /**
     * Rolls a crate's pool into it, as the port would have when first opened. A crate still holding its table was never
     * opened and converts empty, so one with stacks was filled by an earlier run of this record.
     */
    private static void loot(TableCtx ctx, ServerLevel level, CompoundTag record) {
        BlockPos pos = BlockPos.of(record.getLong("pos"));
        if (!(level.getBlockEntity(pos) instanceof Container container)) {
            ctx.park("loot_table", level.dimension().location() + " " + pos.toShortString(), record.getString("table"), record);
            return;
        }
        if (!container.isEmpty()) {
            ctx.report.count("crates already filled from their loot table");
            return;
        }
        LootTable table = Era.CURRENT.lootTable(level.getServer(), Ids.parse(record.getString("table")));
        LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos)).create(LootContextParamSets.CHEST);
        table.fill(container, params, record.getLong("seed"));
        ctx.report.count("crates filled from their loot table");
    }

    static void pollution(TableCtx ctx, String dim, Path folder, CompoundTag content) {
        for (Tag entry : content.getCompound("data").getList("entries", Tag.TAG_COMPOUND)) {
            CompoundTag record = ((CompoundTag) entry).copy();
            record.putString("dim", dim);
            record.putLong("pos", BlockPos.asLong(record.getInt("chunkX") << 6, 0, record.getInt("chunkZ") << 6));
            ctx.add(ModernizedSource.POLLUTION, record);
        }
    }

    private static void pollution(TableCtx ctx, ServerLevel level, CompoundTag record) {
        PollutionSavedData saved = PollutionSavedData.get(level);
        ChunkPos region = new ChunkPos(record.getInt("chunkX"), record.getInt("chunkZ"));
        PollutionData cell = saved.pollution.computeIfAbsent(region, key -> new PollutionData());
        synchronized (cell) {
            for (PollutionType type : PollutionType.VALUES) {
                float amount = record.getFloat(type.name().toLowerCase(Locale.ROOT));
                if (Float.isFinite(amount)) cell.pollution[type.ordinal()] = Math.max(cell.pollution[type.ordinal()], amount);
            }
        }
        saved.setDirty();
        ctx.report.count("pollution regions converted");
    }

    private static void satellite(TableCtx ctx, ServerLevel level, CompoundTag record) {
        SatelliteHorizons gerald = new SatelliteHorizons();
        gerald.used = record.getBoolean("used");
        SatelliteSavedData.get(level).put(record.getInt("freq"), gerald);
        ctx.report.count("satellites converted");
    }

    /**
     * The port's satellite file: {@code satCount}, then per satellite its class index ({@code sat_id_<i>}, 0 being
     * Gerald, the port's only satellite), frequency and data. Gerald is 1.7's Horizons satellite.
     */
    static void satellites(TableCtx ctx, String dim, Path folder, CompoundTag content) {
        CompoundTag data = content.getCompound("data");
        int count = data.getInt("satCount");
        for (int i = 0; i < count; i++) {
            if (data.getInt("sat_id_" + i) != 0) {
                ctx.report.line("satellite " + i + " in " + dim + " is of an unknown port class " + data.getInt("sat_id_" + i) + "; kept in the leftovers");
                continue;
            }
            CompoundTag record = new CompoundTag();
            record.putString("dim", dim);
            record.putInt("freq", data.getInt("sat_freq_" + i));
            record.putBoolean("used", data.getCompound("sat_data_" + i).getBoolean("used"));
            record.putLong("pos", record.getInt("freq"));
            ctx.add(ModernizedSource.SATELLITES, record);
        }
    }
}
