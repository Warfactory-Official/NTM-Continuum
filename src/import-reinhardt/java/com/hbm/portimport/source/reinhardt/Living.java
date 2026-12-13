package com.hbm.portimport.source.reinhardt;

import com.hbm.portimport.toolkit.IdTable;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;

/**
 * The port's living data on Continuum's {@code hbm:living_props}: the port keeps 1.7's player and living values in
 * NeoForge attachments ({@code reinhardtshbm:living_radiation}, ...) and persistent-data keys; Continuum keeps them in one
 * attachment under 1.7's names. Port effects take Continuum's. What Continuum has no place for is parked.
 */
final class Living {
    static final String PROPS = "hbm:living_props";
    private static final String ATTACHMENTS = "neoforge:attachments";
    private static final String NS = ReinhardtSource.NAMESPACE + ":";
    /** Port attachment, its key, Continuum's key and tag type (d double, i int, f float, l long, b boolean). */
    private static final Map<String, List<String[]>> KEYS = Map.of(
            "living_radiation", List.of(new String[]{"radiation", "rads", "d"}, new String[]{"radiation_buffer", "radBuf", "d"},
                    new String[]{"digamma", "digamma", "d"}, new String[]{"neutron", "neutrons", "d"},
                    new String[]{"environment_radiation", "envRads", "d"}),
            "living_hazards", List.of(new String[]{"asbestos", "asbestos", "i"}, new String[]{"black_lung", "blacklung", "i"},
                    new String[]{"fire", "fire", "i"}, new String[]{"black_fire", "blackfire", "i"}, new String[]{"balefire", "balefire", "i"}),
            "player_shield", List.of(new String[]{"shield", "shield", "f"}, new String[]{"max_shield", "maxShield", "f"}),
            "legacy_mob_spawn_state", List.of(new String[]{"fbiMark", "fbiMark", "l"}, new String[]{"radMark", "radMark", "b"},
                    new String[]{"hasDucked", "hasDucked", "b"}));
    /** Attachments holding one value. */
    private static final Map<String, String[]> SINGLE = Map.of(
            "player_reputation", new String[]{"reputation", "i"},
            "mku_contagion", new String[]{"contagion", "i"},
            "player_armor_state", new String[]{"enableMagnet", "b"});
    /** Recomputed every tick from the chunk the entity stands in. */
    private static final List<String> DERIVED = List.of("chunk_radiation");

    private Living() {}

    /** One living entity's or player's tag, in place. */
    static void convert(ReinhardtCtx ctx, CompoundTag entity, String where, boolean player) {
        CompoundTag attachments = entity.getCompound(ATTACHMENTS);
        CompoundTag props = attachments.getCompound(PROPS);
        boolean changed = false;
        for (String key : List.copyOf(attachments.getAllKeys())) {
            if (!key.startsWith(NS)) continue;
            String name = key.substring(NS.length());
            Tag value = attachments.get(key);
            CompoundTag left = new CompoundTag();
            if (KEYS.containsKey(name) && value instanceof CompoundTag compound) {
                CompoundTag rest = compound.copy();
                for (String[] k : KEYS.get(name)) {
                    if (!(rest.get(k[0]) instanceof NumericTag number)) continue;
                    props.put(k[1], typed(number, k[2]));
                    rest.remove(k[0]);
                }
                DERIVED.forEach(rest::remove);
                if (!rest.isEmpty()) left = rest;
            } else if (SINGLE.containsKey(name) && value instanceof NumericTag number) {
                props.put(SINGLE.get(name)[0], typed(number, SINGLE.get(name)[1]));
            } else {
                left.put(key, value.copy());
            }
            if (!left.isEmpty()) ctx.park("living_data", where, key, left);
            attachments.remove(key);
            changed = true;
        }
        CompoundTag persistent = entity.getCompound("NeoForgeData");
        if (persistent.get(NS.replace(':', '_') + "oil_ticks") instanceof NumericTag oil) {
            props.putInt("oil", oil.getAsInt());
            persistent.remove(NS.replace(':', '_') + "oil_ticks");
            changed = true;
        }
        // 1.7 keeps the dash and the creeper's defused state in memory only
        for (String key : List.of("reinhardtshbm_dash_cooldown", "reinhardtshbm_dash_stamina", "hbm_defused", "hfr_defused")) {
            if (!persistent.contains(key)) continue;
            ctx.park("living_data", where + " NeoForgeData", key, persistent.get(key).copy());
            persistent.remove(key);
        }
        if (persistent.isEmpty()) entity.remove("NeoForgeData");
        if (changed && !props.isEmpty()) {
            attachments.put(PROPS, props);
            entity.put(ATTACHMENTS, attachments);
        }
        if (attachments.isEmpty()) entity.remove(ATTACHMENTS);
        effects(ctx, entity, where);
    }

    private static Tag typed(NumericTag value, String type) {
        return switch (type) {
            case "i" -> IntTag.valueOf(value.getAsInt());
            case "f" -> FloatTag.valueOf(value.getAsFloat());
            case "l" -> LongTag.valueOf(value.getAsLong());
            case "b" -> ByteTag.valueOf(value.getAsByte() != 0);
            default -> DoubleTag.valueOf(value.getAsDouble());
        };
    }

    /** Port effects take Continuum's ids; one Continuum lacks is parked. */
    private static void effects(ReinhardtCtx ctx, CompoundTag entity, String where) {
        if (!entity.contains("active_effects", Tag.TAG_LIST)) return;
        ListTag effects = entity.getList("active_effects", Tag.TAG_COMPOUND);
        for (int i = effects.size() - 1; i >= 0; i--) {
            CompoundTag effect = effects.getCompound(i);
            String id = effect.getString("id");
            if (!ctx.tables.isSource(id)) continue;
            String to = ReinhardtTables.effects().get(id);
            if (to == null || to.equals(IdTable.PARK)) {
                ctx.park("effect", where, id, effect.copy());
                effects.remove(i);
                continue;
            }
            effect.putString("id", to);
            ctx.report.count("effects converted");
        }
    }
}
