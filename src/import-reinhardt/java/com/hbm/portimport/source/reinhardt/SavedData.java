package com.hbm.portimport.source.reinhardt;

import com.hbm.handler.pollution.PollutionHandler;
import com.hbm.handler.pollution.PollutionType;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.steps.SavedDataStep;
import com.hbm.portimport.toolkit.ChunkRadiation;
import com.hbm.portimport.toolkit.PortStack;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.saveddata.AnnihilatorSavedData;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.TomSaveData;
import com.hbm.saveddata.satellites.Satellite;
import com.hbm.saveddata.satellites.SatelliteDeathRay;
import com.hbm.saveddata.satellites.SatelliteHorizons;
import com.hbm.saveddata.satellites.SatellitePrecisionLaser;
import com.hbm.saveddata.satellites.SatelliteType;
import java.math.BigInteger;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;

/**
 * The port's saved data. Each file is parked whole by the step first; these handlers record what Continuum keeps as
 * live work, which is written through Continuum's own saved data once the levels exist, so the files are always in
 * Continuum's shape. Radiation is the port's per-chunk value, set on every section of the chunk as 1.7's chunk
 * radiation covered the whole column.
 */
final class SavedData {
    static final String RADIATION = "radiation", POLLUTION = "pollution", IMPACT = "impact", SATELLITES = "satellites",
            ANNIHILATOR = "annihilator";
    private static final String NS = ReinhardtSource.NAMESPACE + "_";
    private static final String SPACE_MOD = "ntmspace";

    private SavedData() {}

    static Map<String, SavedDataStep.Handler<TableCtx>> handlers() {
        Map<String, SavedDataStep.Handler<TableCtx>> out = new HashMap<>();
        out.put(NS + "radiation", (ctx, dim, folder, content) -> {
            for (Tag t : content.getCompound("data").getList("chunks", Tag.TAG_COMPOUND)) {
                CompoundTag chunk = (CompoundTag) t;
                ChunkPos pos = new ChunkPos(chunk.getLong("chunk"));
                CompoundTag record = record(dim, new BlockPos(pos.getMiddleBlockX(), 0, pos.getMiddleBlockZ()));
                record.putDouble("density", chunk.getDouble("radiation"));
                ctx.add(RADIATION, record);
            }
        });
        out.put(NS + "pollution", (ctx, dim, folder, content) -> {
            for (Tag t : content.getCompound("data").getList("regions", Tag.TAG_COMPOUND)) {
                CompoundTag region = (CompoundTag) t;
                // 64-block regions in both, as 1.7's
                CompoundTag record = record(dim, new BlockPos((region.getInt("x") << 6) + 32, 0, (region.getInt("z") << 6) + 32));
                for (PollutionType type : PollutionType.values()) {
                    String key = type.name().toLowerCase(Locale.ROOT);
                    if (region.getDouble(key) != 0D) record.putFloat(key, (float) region.getDouble(key));
                }
                ctx.add(POLLUTION, record);
            }
        });
        out.put(NS + "impact", (ctx, dim, folder, content) -> {
            CompoundTag record = content.getCompound("data").copy();
            record.putString("dim", dim);
            ctx.add(IMPACT, record);
        });
        out.put(NS + "satellites", (ctx, dim, folder, content) -> {
            // NTM: Space's kinds, while an import runs without it on purpose, wait for the run that has it
            boolean defer = ctx instanceof ReinhardtCtx reinhardt && reinhardt.deferred(SPACE_MOD);
            CompoundTag aside = defer ? deferredSatellites(ctx) : new CompoundTag();
            for (Tag t : content.getCompound("data").getList("satellites", Tag.TAG_COMPOUND)) {
                CompoundTag sat = ((CompoundTag) t).copy();
                sat.putString("dim", dim);
                if (defer && SatelliteType.byName(sat.getString("kind")) == null) aside.put(dim + " " + sat.getInt("frequency"), sat);
                else ctx.add(SATELLITES, sat);
            }
            if (!aside.isEmpty()) AtomicNbt.write(aside, deferredFile(ctx));
        });
        // one record per Continuum counter holding its whole amount, so a redone record sets the same value
        out.put(NS + "annihilator", (ctx, dim, folder, content) -> {
            for (Tag t : content.getCompound("data").getList("pools", Tag.TAG_COMPOUND)) {
                CompoundTag pool = (CompoundTag) t;
                Map<String, BigInteger> amounts = new LinkedHashMap<>();
                for (Tag e : pool.getList("entries", Tag.TAG_COMPOUND)) {
                    CompoundTag entry = (CompoundTag) e;
                    String key = annihilatorKey(ctx, entry.getString("key"));
                    if (key.isEmpty()) ctx.park("annihilator", dim + " " + pool.getString("name"), entry.getString("key"), entry);
                    else amounts.merge(key, new BigInteger(1, entry.getByteArray("amount")), BigInteger::add);
                }
                amounts.forEach((key, amount) -> {
                    CompoundTag record = new CompoundTag();
                    record.putString("dim", dim);
                    record.putString("pool", pool.getString("name"));
                    record.putString("key", key);
                    record.putString("amount", amount.toString());
                    ctx.add(ANNIHILATOR, record);
                });
            }
        });
        return out;
    }

    /** Satellites set aside for an addon this import began without, by dimension and frequency. */
    static CompoundTag deferredSatellites(TableCtx ctx) {
        CompoundTag saved = AtomicNbt.read(deferredFile(ctx));
        return saved == null ? new CompoundTag() : saved;
    }

    static Path deferredFile(TableCtx ctx) {
        return ctx.world.resolve("data").resolve(ctx.names.prefix() + "_deferred_satellites.dat");
    }

    static List<String> kinds() {
        return List.of(RADIATION, POLLUTION, IMPACT, SATELLITES, ANNIHILATOR);
    }

    private static CompoundTag record(String dim, BlockPos pos) {
        CompoundTag record = new CompoundTag();
        record.putString("dim", dim);
        record.putLong("pos", pos.asLong());
        return record;
    }

    /**
     * An annihilator counter's key for the live record: {@code i:<item>}, {@code f:<fluid>}, {@code t:<tag>}; empty
     * when nothing of Continuum's stands for it. The port writes {@code item:}, {@code variant:<item>#<variant>},
     * {@code fluid:} and {@code tag:} keys.
     */
    private static String annihilatorKey(TableCtx ctx, String key) {
        if (key.startsWith("fluid:")) {
            FluidType type = Machines.fluid(ctx, key.substring(6));
            return type == null ? "" : "f:" + type.getRegistryName();
        }
        if (key.startsWith("tag:")) return "t:" + key.substring(4);
        String item = key.startsWith("item:") ? key.substring(5) : key;
        String variant = null;
        if (item.startsWith("variant:")) {
            int hash = item.indexOf('#');
            variant = item.substring(hash + 1);
            item = item.substring("variant:".length(), hash);
        }
        if (!ctx.tables.isSource(item)) return "i:" + item;
        // the port counts a variant item under item:<id> for all variants and again under its variant: key
        if (variant == null && ctx.tables.items.rows().getOrDefault(item, List.of()).stream()
                .anyMatch(row -> row.match().containsKey("minecraft:custom_data.variant"))) return "";
        CompoundTag components = new CompoundTag();
        if (variant != null) {
            CompoundTag data = new CompoundTag();
            data.putString("variant", variant);
            components.put("minecraft:custom_data", data);
        }
        var row = ctx.tables.items.find(new PortStack(item, 1, null, components));
        return row == null || row.parks() ? "" : "i:" + row.target();
    }

    static void live(TableCtx ctx, ServerLevel level, String kind, CompoundTag record) {
        BlockPos pos = BlockPos.of(record.getLong("pos"));
        switch (kind) {
            case RADIATION -> {
                ChunkRadiation.chunk(level, pos.getX() >> 4, pos.getZ() >> 4, record.getDouble("density"), false);
                ctx.report.count("radiation chunks set");
            }
            case POLLUTION -> {
                for (PollutionType type : PollutionType.values()) {
                    String key = type.name().toLowerCase(Locale.ROOT);
                    if (record.contains(key)) PollutionHandler.setPollution(level, pos, type, record.getFloat(key));
                }
                ctx.report.count("pollution regions set");
            }
            case IMPACT -> {
                TomSaveData data = TomSaveData.get(level);
                data.dust = record.getFloat("dust");
                data.fire = record.getFloat("fire");
                data.impact = record.getBoolean("impact");
                data.setDirty();
                ctx.report.count("impact data set");
            }
            case SATELLITES -> satellite(ctx, level, record);
            case ANNIHILATOR -> annihilator(level, record);
            default -> {}
        }
    }

    private static void satellite(TableCtx ctx, ServerLevel level, CompoundTag record) {
        String where = record.getString("dim") + " frequency " + record.getInt("frequency");
        SatelliteType type = SatelliteType.byName(record.getString("kind"));
        // the port's space satellites are NTM: Space's, under its namespace
        if (type == null) type = SatelliteType.byName("ntmspace:" + record.getString("kind"));
        if (type == null) {
            ctx.park("satellite", where, record.getString("kind"), record);
            return;
        }
        SatelliteSavedData data = SatelliteSavedData.get(level);
        int freq = record.getInt("frequency");
        if (data.isFreqTaken(freq)) {
            ctx.park("satellite", where + " (frequency taken)", record.getString("kind"), record);
            return;
        }
        Satellite sat = type.create();
        sat.targetX = record.getInt("targetX");
        sat.targetZ = record.getInt("targetZ");
        sat.tx = record.getString("tx");
        CompoundTag rest = record.copy();
        for (String key : List.of("dim", "kind", "frequency", "targetX", "targetZ", "tx", "unit")) rest.remove(key);
        // a fired Horizons stays spent; a ray's cooldown is the same game ticks on both sides
        if (sat instanceof SatelliteHorizons horizons) {
            horizons.used = rest.getBoolean("used");
            rest.remove("used");
        }
        if (rest.contains("lastOperation") && (sat instanceof SatelliteDeathRay || sat instanceof SatellitePrecisionLaser)) {
            if (sat instanceof SatelliteDeathRay ray) ray.lastShot = rest.getLong("lastOperation");
            if (sat instanceof SatellitePrecisionLaser laser) laser.lastShot = rest.getLong("lastOperation");
            rest.remove("lastOperation");
        }
        data.put(freq, sat);
        data.setDirty();
        if (!isDefault(rest)) ctx.park("satellite_state", where, record.getString("kind"), rest);
        ctx.report.count("satellites converted");
    }

    /** A satellite's work state that holds nothing: all zero, -1 or empty. */
    private static boolean isDefault(CompoundTag state) {
        for (String key : state.getAllKeys()) {
            Tag t = state.get(key);
            if (t instanceof ListTag list && list.isEmpty()) continue;
            if (t instanceof NumericTag n && (n.getAsDouble() == 0D || n.getAsDouble() == -1D)) continue;
            return false;
        }
        return true;
    }

    private static void annihilator(ServerLevel level, CompoundTag record) {
        AnnihilatorSavedData data = AnnihilatorSavedData.getData(level);
        String key = record.getString("key");
        Object at = switch (key.substring(0, 2)) {
            case "i:" -> (Object) BuiltInRegistries.ITEM.get(ResourceLocation.parse(key.substring(2)));
            case "f:" -> (Object) Fluids.byRegistryName(key.substring(2));
            default -> (Object) key.substring(2);
        };
        if (at instanceof Item item && item == Items.AIR) return;
        data.grabPool(record.getString("pool")).items.merge(at, new BigInteger(record.getString("amount")), BigInteger::max);
        data.setDirty();
    }
}
