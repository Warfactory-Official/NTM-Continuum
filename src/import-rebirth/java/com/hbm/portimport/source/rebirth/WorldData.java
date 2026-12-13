package com.hbm.portimport.source.rebirth;

import com.hbm.handler.pollution.PollutionSavedData;
import com.hbm.handler.pollution.PollutionType;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.portimport.toolkit.ChunkRadiation;
import com.hbm.saveddata.AnnihilatorSavedData;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.TomSaveData;
import com.hbm.saveddata.satellites.SatelliteType;
import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.engine.Dimensions;
import com.hbm.portimport.steps.SavedDataStep;
import com.hbm.portimport.toolkit.ItemTable;
import com.hbm.portimport.toolkit.TableCtx;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;

/**
 * Rebirth's saved data. Each file is parked whole by the step first; what Continuum keeps is recorded as live work and
 * written into Continuum's own saved data once the levels exist. {@code hbm_crater_radiation} (crater zones) has no
 * Continuum counterpart: a crater's radiation comes from its biome there, and the biomes convert.
 */
final class WorldData {
    static final String RADIATION = "radiation";
    static final String POLLUTION = "pollution";
    static final String SATELLITES = "satellites";
    static final String IMPACT = "impact";
    static final String ANNIHILATOR = "annihilator";
    static final List<String> KINDS = List.of(RADIATION, POLLUTION, SATELLITES, IMPACT, ANNIHILATOR);
    private static final Set<String> SATELLITE_BASE = Set.of("targetX", "targetZ", "tx", "posX", "posY", "posZ");

    private WorldData() {}

    static Map<String, SavedDataStep.Handler<TableCtx>> handlers() {
        return Map.of(
                "hbm_chunk_radiation", WorldData::chunkRadiation,
                "hbmpollution", WorldData::pollution,
                "hbm_pollution", new OldPollution(),
                "satellites", (ctx, dim, folder, content) -> record(ctx, SATELLITES, dim, content.getCompound("data")),
                "impactData", (ctx, dim, folder, content) -> record(ctx, IMPACT, dim, content.getCompound("data")),
                "annihilator", (ctx, dim, folder, content) -> record(ctx, ANNIHILATOR, dim, content.getCompound("data")));
    }

    private static void record(TableCtx ctx, String kind, String dim, CompoundTag data) {
        CompoundTag tag = data.copy();
        tag.putString("dim", dim);
        ctx.add(kind, tag);
    }

    /** One chunk's simple radiation, for {@link #live}. */
    static void chunk(TableCtx ctx, String dim, int cx, int cz, float value) {
        if (value <= 0) return;
        CompoundTag tag = new CompoundTag();
        tag.putString("dim", dim);
        tag.putInt("cx", cx);
        tag.putInt("cz", cz);
        tag.putFloat("value", value);
        ctx.add(RADIATION, tag);
    }

    /** One PRISM sub-chunk's radiation: {@code index} counts sections from the world's floor, as PRISM saves them. */
    static void section(TableCtx ctx, String dim, int cx, int cz, int index, float value) {
        if (value <= 0) return;
        CompoundTag tag = new CompoundTag();
        tag.putString("dim", dim);
        tag.putInt("cx", cx);
        tag.putInt("cz", cz);
        tag.putInt("index", index);
        tag.putFloat("value", value);
        ctx.add(RADIATION, tag);
    }

    /** A chunk Rebirth saved under PRISM: the {@code .dat}, simple mode's store, is not read for it. */
    static void prismChunk(TableCtx ctx, String dim, int cx, int cz) {
        CompoundTag tag = new CompoundTag();
        tag.putString("dim", dim);
        tag.putInt("cx", cx);
        tag.putInt("cz", cz);
        tag.putBoolean("prism", true);
        ctx.add(RADIATION, tag);
    }

    /** The chunks a dimension's {@code hbm_chunk_radiation.dat} holds and whether Rebirth still reads chunks' own values. */
    record RadiationStore(Set<Long> chunks, boolean suppressed) {
        boolean covers(int cx, int cz) {
            return suppressed || chunks.contains(ChunkPos.asLong(cx, cz));
        }
    }

    static RadiationStore radiationStore(TableCtx ctx, String dim) {
        return ((RebirthCtx) ctx).radiationStores.computeIfAbsent(dim, d -> {
            try {
                Path folder = Dimensions.all(ctx.world).get(d);
                Path file = folder == null ? null : folder.resolve("data").resolve("hbm_chunk_radiation.dat");
                if (file == null || !Files.isRegularFile(file)) return new RadiationStore(Set.of(), false);
                CompoundTag data = AtomicNbt.readCompressed(file).getCompound("data");
                Set<Long> chunks = new HashSet<>();
                for (Tag t : data.getList("entries", Tag.TAG_COMPOUND))
                    if (((CompoundTag) t).getFloat("radiation") != 0) chunks.add(((CompoundTag) t).getLong("chunk"));
                return new RadiationStore(chunks, data.getBoolean("legacyChunkImportsSuppressed"));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    /** The {@code .dat}'s values, except for chunks saved under PRISM, which Rebirth reads from their own data. */
    private static void chunkRadiation(TableCtx ctx, String dim, Path folder, CompoundTag content) {
        Set<Long> prism = new HashSet<>();
        for (CompoundTag r : ctx.list(RADIATION))
            if (r.getBoolean("prism") && r.getString("dim").equals(dim)) prism.add(ChunkPos.asLong(r.getInt("cx"), r.getInt("cz")));
        for (Tag t : content.getCompound("data").getList("entries", Tag.TAG_COMPOUND)) {
            CompoundTag e = (CompoundTag) t;
            long pos = e.getLong("chunk");
            if (prism.contains(pos)) {
                ctx.report.count("radiation Rebirth no longer reads dropped");
                continue;
            }
            chunk(ctx, dim, ChunkPos.getX(pos), ChunkPos.getZ(pos), e.getFloat("radiation"));
        }
    }

    /**
     * Older Rebirth builds' {@code hbm_pollution}, which Rebirth reads while {@code hbmpollution} holds nothing, under
     * {@code data} or at the root. Below 1.20.5 Continuum saves its own pollution under the same name, by type name in a
     * {@code pollution} map: that file is not the port's.
     */
    private static final class OldPollution implements SavedDataStep.Handler<TableCtx> {
        @Override
        public void convert(TableCtx ctx, String dim, Path folder, CompoundTag content) {
            if (content.contains("entries", Tag.TAG_LIST) && !content.getCompound("data").contains("entries")) {
                CompoundTag data = new CompoundTag();
                data.put("entries", content.get("entries"));
                content = content.copy();
                content.put("data", data);
            }
            pollution(ctx, dim, folder, content);
        }

        @Override
        public boolean claims(Path folder, CompoundTag content) {
            Path primary = folder.resolve("data/hbmpollution.dat");
            try {
                if (Files.exists(primary) && !entries(AtomicNbt.readCompressed(primary)).isEmpty()) return false;
            } catch (IOException e) {
                // an unreadable primary file is parked by its own handler; Rebirth would fall back to this one
            }
            ListTag entries = entries(content);
            if (entries.isEmpty()) return false;
            CompoundTag first = entries.getCompound(0);
            return !first.contains("pollution") && List.of("soot", "poison", "heavymetal", "fallout").stream().anyMatch(first::contains);
        }

        private static ListTag entries(CompoundTag content) {
            ListTag entries = content.getCompound("data").getList("entries", Tag.TAG_COMPOUND);
            return entries.isEmpty() ? content.getList("entries", Tag.TAG_COMPOUND) : entries;
        }
    }

    private static void pollution(TableCtx ctx, String dim, Path folder, CompoundTag content) {
        for (Tag t : content.getCompound("data").getList("entries", Tag.TAG_COMPOUND)) {
            CompoundTag e = ((CompoundTag) t).copy();
            e.putString("dim", dim);
            ctx.add(POLLUTION, e);
        }
    }

    static void live(TableCtx ctx, ServerLevel level, String kind, CompoundTag record) {
        switch (kind) {
            case RADIATION -> radiation(ctx, level, record);
            case POLLUTION -> {
                PollutionSavedData data = PollutionSavedData.get(level);
                ChunkPos region = new ChunkPos(record.getInt("chunkX"), record.getInt("chunkZ"));
                PollutionSavedData.PollutionData values = data.pollution.computeIfAbsent(region, k -> new PollutionSavedData.PollutionData());
                for (PollutionType type : PollutionType.VALUES) {
                    float value = record.getFloat(type.name().toLowerCase(Locale.ROOT));
                    values.pollution[type.ordinal()] = Math.max(values.pollution[type.ordinal()], value);
                }
                data.setDirty();
                ctx.report.count("pollution regions converted");
            }
            case IMPACT -> {
                TomSaveData data = TomSaveData.get(level);
                data.dust = Math.max(data.dust, record.getFloat("dust"));
                data.fire = Math.max(data.fire, record.getFloat("fire"));
                data.impact |= record.getBoolean("impact");
                data.setDirty();
                ctx.report.count("impact data converted");
            }
            case SATELLITES -> satellites(ctx, level, record);
            case ANNIHILATOR -> annihilator(ctx, level, record);
            default -> throw new IllegalStateException(kind);
        }
    }

    /** A simple-mode value covers its whole chunk, a PRISM value its section; every pocket there takes it. */
    private static void radiation(TableCtx ctx, ServerLevel level, CompoundTag record) {
        // a PRISM chunk's marker only kept the .dat off it
        if (record.getBoolean("prism")) return;
        int cx = record.getInt("cx"), cz = record.getInt("cz");
        float value = record.getFloat("value");
        level.getChunk(cx, cz);
        if (record.contains("index")) {
            int index = record.getInt("index");
            if (index < 0 || index >= level.getSectionsCount()) {
                ctx.park("radiation", level.dimension().location() + " chunk " + cx + "," + cz, "section index " + index + " outside the world", record);
                return;
            }
            ChunkRadiation.section(level, cx, level.getMinSection() + index, cz, value, true);
        } else {
            ChunkRadiation.chunk(level, cx, cz, value, true);
        }
        ctx.report.count("radiation chunks converted");
    }

    /** 1.7's {@code satCount}/{@code sat_id_<i>}/{@code sat_data_<i>}/{@code sat_freq_<i>}, 1.7 type ids. */
    private static void satellites(TableCtx ctx, ServerLevel level, CompoundTag record) {
        SatelliteSavedData data = SatelliteSavedData.get(level);
        List<SatelliteType> types = SatelliteType.values();
        int count = record.getInt("satCount");
        for (int i = 0; i < count; i++) {
            int id = record.getInt("sat_id_" + i);
            int freq = record.getInt("sat_freq_" + i);
            CompoundTag state = record.getCompound("sat_data_" + i);
            if (id < 0 || id >= types.size()) {
                ctx.park("satellite", "frequency " + freq, Integer.toString(id), state);
                continue;
            }
            CompoundTag sat = new CompoundTag();
            CompoundTag entry = new CompoundTag();
            entry.putInt("freq", freq);
            for (String key : state.getAllKeys()) {
                if (SATELLITE_BASE.contains(key)) entry.put(key, state.get(key).copy());
                else sat.put(key, state.get(key).copy());
            }
            sat.putString("type", types.get(id).name());
            entry.put("sat", sat);
            ListTag sats = new ListTag();
            sats.add(entry);
            CompoundTag wrapped = new CompoundTag();
            wrapped.put("sats", sats);
            SatelliteSavedData parsed = SatelliteSavedData.CODEC.parse(NbtOps.INSTANCE, wrapped).result().orElse(null);
            if (parsed == null || parsed.getSatFromFreq(freq) == null) {
                ctx.park("satellite", "frequency " + freq, types.get(id).name(), state);
                continue;
            }
            if (data.getSatFromFreq(freq) == null) data.put(freq, parsed.getSatFromFreq(freq));
            ctx.report.count("satellites converted");
        }
    }

    /**
     * Pools of 1.7 keys (0 item, 1 item with metadata, 2 fluid, 3 tag; amounts as big-integer bytes). Rebirth counts every
     * stack under both 0 and 1, so key 1 repeats key 0's total and is skipped. Item entries follow the item table's count
     * rule (every {@code takes} port items are {@code gives} Continuum items, the rest parked); entries that end up as one
     * Continuum item are summed.
     */
    private static void annihilator(TableCtx ctx, ServerLevel level, CompoundTag record) {
        ListTag pools = new ListTag();
        for (Tag p : record.getList("pools", Tag.TAG_COMPOUND)) {
            CompoundTag pool = (CompoundTag) p;
            Map<String, BigInteger> amounts = new LinkedHashMap<>();
            for (Tag e : pool.getList("pool", Tag.TAG_COMPOUND)) {
                CompoundTag entry = (CompoundTag) e;
                int key = entry.getByte("key");
                if (key == 1) {
                    ctx.report.count("annihilator item+metadata entries skipped");
                    continue;
                }
                BigInteger amount = amount(entry.get("amount"));
                String id = switch (key) {
                    case 0 -> {
                        ItemTable.Row row = itemRow(ctx, entry.getString("item"));
                        if (row == null) yield ctx.tables.isSource(entry.getString("item")) ? null : entry.getString("item");
                        BigInteger takes = BigInteger.valueOf(row.takes());
                        BigInteger rest = amount.mod(takes);
                        if (rest.signum() > 0) {
                            CompoundTag left = entry.copy();
                            left.putString("amount", rest.toString());
                            ctx.park("annihilator", pool.getString("poolname"), "remainder of " + entry.getString("item"), left);
                        }
                        amount = amount.divide(takes).multiply(BigInteger.valueOf(row.gives()));
                        yield row.target();
                    }
                    case 2 -> {
                        FluidType fluid = Machines.fluid(entry.get("fluid"), null, ctx);
                        yield fluid == null ? null : fluid.getName();
                    }
                    case 3 -> entry.getString("dict");
                    default -> null;
                };
                if (id == null) {
                    ctx.park("annihilator", pool.getString("poolname"), Integer.toString(key), entry);
                    continue;
                }
                amounts.merge(key + "|" + id, amount, BigInteger::add);
            }
            ListTag entries = new ListTag();
            amounts.forEach((keyed, amount) -> {
                CompoundTag out = new CompoundTag();
                out.putByte("key", Byte.parseByte(keyed.substring(0, keyed.indexOf('|'))));
                out.putString("id", keyed.substring(keyed.indexOf('|') + 1));
                out.putString("amount", amount.toString());
                entries.add(out);
            });
            CompoundTag out = new CompoundTag();
            out.putString("poolname", pool.getString("poolname"));
            out.put("pool", entries);
            pools.add(out);
        }
        CompoundTag wrapped = new CompoundTag();
        wrapped.put("pools", pools);
        AnnihilatorSavedData parsed = AnnihilatorSavedData.CODEC.parse(NbtOps.INSTANCE, wrapped).result().orElse(null);
        if (parsed == null) {
            ctx.park("annihilator", "pools", "unreadable", record);
            return;
        }
        AnnihilatorSavedData data = AnnihilatorSavedData.getData(level);
        parsed.pools.forEach((name, pool) -> {
            AnnihilatorSavedData.AnnihilatorPool live = data.grabPool(name);
            pool.items.forEach((key, value) -> live.items.merge(key, value, BigInteger::max));
        });
        data.setDirty();
        ctx.report.count("annihilator pools converted", parsed.pools.size());
    }

    /** The item row a port item id stands for whatever its data; null for another mod's id or a parked one. */
    private static @Nullable ItemTable.Row itemRow(TableCtx ctx, String id) {
        for (ItemTable.Row row : ctx.tables.items.rows().getOrDefault(id, List.of()))
            if (row.match().isEmpty() && !row.parks()) return row;
        return null;
    }

    private static BigInteger amount(Tag tag) {
        if (tag instanceof ByteArrayTag bytes) return bytes.getAsByteArray().length == 0 ? BigInteger.ZERO : new BigInteger(bytes.getAsByteArray());
        if (tag instanceof NumericTag n) return BigInteger.valueOf(n.getAsLong());
        return tag == null ? BigInteger.ZERO : new BigInteger(tag.getAsString());
    }
}
