package com.hbm.portimport.source.rebirth;

import com.hbm.portimport.toolkit.IdTable;
import com.hbm.portimport.toolkit.TableCtx;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;

/**
 * Rebirth keeps a living entity's HBM state in Forge's {@code ForgeData} ({@code HbmLivingProps}, a player's also
 * {@code HbmPlayerProps}) with 1.7's {@code hfr_*} keys; Continuum keeps one {@code hbm:living_props} record in Golem
 * Core's capability. Keys Continuum has no field for are parked.
 */
final class Living {
    /** Continuum's capability compound on 1.20.1 Forge and the record inside it. */
    static final String CAPS = "golemcore:entity_data";
    static final String PROPS = "hbm:living_props";
    private static final Map<String, String> DOUBLES = Map.of("hfr_radiation", "rads", "hfr_digamma", "digamma",
            "hfr_rad_env", "envRads", "hfr_rad_buf", "radBuf");
    private static final Map<String, String> INTS = Map.of("hfr_asbestos", "asbestos", "hfr_blacklung", "blacklung",
            "hfr_contagion", "contagion", "hfr_oil", "oil", "hfr_fire", "fire", "hfr_phosphorus", "phosphorus",
            "hfr_balefire", "balefire", "hfr_blackfire", "blackfire", "reputation", "reputation");
    private static final Map<String, String> FLOATS = Map.of("shield", "shield", "maxShield", "maxShield");
    private static final Map<String, String> FLAGS = Map.of("enableBackpack", "enableBackpack", "enableHUD", "enableHUD",
            "enableMagnet", "enableMagnet", "radMark", "radMark");
    /** Older builds' roots for the same records. */
    private static final List<String> LIVING_ROOTS = List.of("HbmLivingProps", "hbm_radiation");
    private static final List<String> PLAYER_ROOTS = List.of("HbmPlayerProps", "hbm_player_props");

    private Living() {}

    /** Moves the port's living (and player) props into Continuum's record and its port effects onto Continuum's. */
    static void convert(TableCtx ctx, CompoundTag entity, String where, boolean player) {
        effects(ctx, entity, where);
        if (!entity.contains("ForgeData", Tag.TAG_COMPOUND)) return;
        CompoundTag data = entity.getCompound("ForgeData");
        CompoundTag props = null;
        for (String root : player ? concat(LIVING_ROOTS, PLAYER_ROOTS) : LIVING_ROOTS) {
            if (!data.contains(root, Tag.TAG_COMPOUND)) continue;
            if (props == null) props = record(entity);
            CompoundTag from = data.getCompound(root);
            data.remove(root);
            CompoundTag rest = from.copy();
            take(rest, props);
            contamination(rest, props);
            if (!rest.isEmpty()) ctx.park("living_props", where + " ForgeData." + root, root, rest);
        }
        if (data.contains("hbm_fsb_next_step_sound_distance")) {
            ctx.park("living_props", where + " ForgeData", "hbm_fsb_next_step_sound_distance", data.get("hbm_fsb_next_step_sound_distance"));
            data.remove("hbm_fsb_next_step_sound_distance");
        }
        if (data.isEmpty()) entity.remove("ForgeData");
        if (props != null) ctx.report.count("living props converted");
    }

    private static List<String> concat(List<String> a, List<String> b) {
        return Stream.concat(a.stream(), b.stream()).toList();
    }

    /** Continuum's record on this entity, created empty in 1.7's defaults when the port saved none. */
    private static CompoundTag record(CompoundTag entity) {
        CompoundTag caps = entity.getCompound("ForgeCaps");
        CompoundTag store = caps.getCompound(CAPS);
        CompoundTag props = store.getCompound(PROPS);
        if (props.isEmpty()) props.putString("fmt", "v1");
        store.put(PROPS, props);
        caps.put(CAPS, store);
        entity.put("ForgeCaps", caps);
        return props;
    }

    private static void take(CompoundTag from, CompoundTag props) {
        for (String key : List.copyOf(from.getAllKeys())) {
            if (!(from.get(key) instanceof NumericTag n)) continue;
            String to;
            if ((to = DOUBLES.get(key)) != null) props.putDouble(to, n.getAsDouble());
            else if ((to = INTS.get(key)) != null) props.putInt(to, n.getAsInt());
            else if ((to = FLOATS.get(key)) != null) props.putFloat(to, n.getAsFloat());
            else if ((to = FLAGS.get(key)) != null) props.putBoolean(to, n.getAsByte() != 0);
            else continue;
            from.remove(key);
        }
        // runtime state 1.7 never saved in Continuum's record: the ladder flag
        from.remove("isOnLadder");
    }

    /** Rebirth's {@code cont_<i>} compounds and their count, as Continuum's {@code cont} list. */
    private static void contamination(CompoundTag from, CompoundTag props) {
        ListTag list = props.getList("cont", Tag.TAG_COMPOUND);
        int count = from.getInt("hfr_cont_count");
        for (int i = 0; from.contains("cont_" + i, Tag.TAG_COMPOUND) || i < count; i++) {
            if (!from.contains("cont_" + i, Tag.TAG_COMPOUND)) continue;
            CompoundTag c = from.getCompound("cont_" + i);
            CompoundTag out = new CompoundTag();
            out.putDouble("maxRad", c.getDouble("maxRad"));
            out.putInt("maxTime", c.getInt("maxTime"));
            out.putInt("time", c.getInt("time"));
            out.putBoolean("ignoreArmor", c.getBoolean("ignoreArmor"));
            list.add(out);
            from.remove("cont_" + i);
        }
        from.remove("hfr_cont_count");
        if (from.contains("hfr_contamination", Tag.TAG_LIST)) {
            for (Tag t : from.getList("hfr_contamination", Tag.TAG_COMPOUND)) {
                CompoundTag c = (CompoundTag) t;
                CompoundTag out = new CompoundTag();
                out.putDouble("maxRad", c.getDouble("maxRad"));
                out.putInt("maxTime", c.getInt("maxTime"));
                out.putInt("time", c.getInt("time"));
                out.putBoolean("ignoreArmor", c.getBoolean("ignoreArmor"));
                list.add(out);
            }
            from.remove("hfr_contamination");
        }
        if (!list.isEmpty()) props.put("cont", list);
    }

    /** Port effects take Continuum's id where it has one; the rest stay for the caller to park. */
    static void effects(TableCtx ctx, CompoundTag entity, String where) {
        for (String key : List.of("ActiveEffects", "active_effects")) {
            if (!entity.contains(key, Tag.TAG_LIST)) continue;
            for (Tag t : entity.getList(key, Tag.TAG_COMPOUND)) {
                CompoundTag effect = (CompoundTag) t;
                String id = effect.getString("forge:id");
                if (!ctx.tables.isSource(id)) continue;
                String to = RebirthSource.EFFECTS.get(id);
                if (to == null || to.equals(IdTable.PARK)) continue;
                effect.putString("forge:id", to);
                ctx.report.count("effects converted");
            }
        }
    }
}
