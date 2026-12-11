package com.hbm.portimport.source.neo;

import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.satellites.Satellite;
import com.hbm.saveddata.satellites.SatelliteDeathRay;
import com.hbm.saveddata.satellites.SatelliteType;
import java.nio.file.Path;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/**
 * The port's {@code satellites.dat}: per satellite {@code SatId_i} (0 laser, 1 radar), {@code SatData_i} and
 * {@code SatFreq_i}. The port saves the data compound under {@code SatData_i} and the frequency under {@code SatFreq_i}
 * but loads them the other way round, so a file saved after one reload holds them swapped; both orders are read.
 * 128A spelled the keys {@code satCount}, {@code sat_id_i}, {@code sat_data_i} and {@code sat_freq_i}.
 * Each satellite joins Continuum's own satellites in the live phase, under the same frequency.
 */
final class NeoSatellites {
    /** The port's satellite numbers (its {@code Satellite.satellites} list) as Continuum's types. */
    private static final String[] TYPES = {"laser", "radar"};

    private NeoSatellites() {}

    static void convert(TableCtx ctx, String dim, Path folder, CompoundTag content) {
        CompoundTag data = content.contains("data", Tag.TAG_COMPOUND) ? content.getCompound("data") : content;
        boolean old = !data.contains("SatellitesCount") && data.contains("satCount");
        int count = data.getInt(old ? "satCount" : "SatellitesCount");
        for (int i = 0; i < count; i++) {
            int id = data.getInt((old ? "sat_id_" : "SatId_") + i);
            Tag a = data.get((old ? "sat_data_" : "SatData_") + i), b = data.get((old ? "sat_freq_" : "SatFreq_") + i);
            Integer freq = a instanceof CompoundTag ? number(b) : number(a);
            CompoundTag sat = a instanceof CompoundTag c ? c : b instanceof CompoundTag c ? c : new CompoundTag();
            String where = dim + " satellite " + i;
            if (freq == null || id < 0 || id >= TYPES.length) {
                CompoundTag kept = new CompoundTag();
                kept.putInt("SatId", id);
                if (a != null) kept.put("SatData", a.copy());
                if (b != null) kept.put("SatFreq", b.copy());
                ctx.park("satellite", where, "unknown satellite " + id, kept);
                continue;
            }
            CompoundTag record = new CompoundTag();
            record.putString("dim", dim);
            record.putString("type", TYPES[id]);
            record.putInt("freq", freq);
            record.put("data", sat.copy());
            ctx.add(NeoSource.SATELLITES, record);
        }
        ctx.count("satellites found", count);
    }

    private static @Nullable Integer number(@Nullable Tag tag) {
        return tag instanceof NumericTag n ? n.getAsInt() : null;
    }

    static void apply(TableCtx ctx, ServerLevel level, CompoundTag record) {
        SatelliteSavedData data = SatelliteSavedData.get(level);
        int freq = record.getInt("freq");
        String where = record.getString("dim") + " freq " + freq;
        SatelliteType type = SatelliteType.byName(record.getString("type"));
        if (type == null) {
            ctx.park("satellite", where, record.getString("type"), record);
            return;
        }
        Satellite existing = data.sats.get(freq);
        if (existing != null) {
            // done once already by an earlier start, or Continuum has its own satellite there
            if (existing.type() != type) ctx.park("satellite", where, "frequency taken by " + existing.type().name(), record);
            return;
        }
        Satellite sat = type.create();
        CompoundTag neo = record.getCompound("data");
        // LastOP is the port's wall clock in ms with a 10 s cooldown, long over by now: the ray starts charged
        if (sat instanceof SatelliteDeathRay) neo.remove("LastOP");
        if (!neo.isEmpty()) ctx.park("satellite_state", where, record.getString("type"), neo);
        data.put(freq, sat);
        ctx.count("satellites converted", 1);
    }
}
