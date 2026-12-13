package com.hbm.portimport.source.neo;

import com.hbm.portimport.engine.NbtDiff;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.portimport.target.Continuum;
import com.hbm.util.SavedIds;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

/**
 * The port's entity data as Continuum reads it: the living and player attachments as {@code hbm:living_props}, the
 * port's effects and attribute modifiers renamed, and each entity's own keys under Continuum's names. Every converted
 * entity is loaded and saved again by Continuum in the live phase, and what it does not keep is parked.
 */
final class NeoEntities {
    static final String LIVING = "hbmsntm:ntm_living_attachments";
    static final String PLAYER = "hbmsntm:ntm_player_attachments";
    /** Port attachment keys under Continuum's {@code living_props} names. */
    private static final Map<String, String> PROPS = Map.ofEntries(
            Map.entry("hfr_radiation", "rads"), Map.entry("hfr_digamma", "digamma"), Map.entry("hfr_asbestos", "asbestos"),
            Map.entry("hfr_blacklung", "blacklung"), Map.entry("hfr_contagion", "contagion"), Map.entry("hfr_oil", "oil"),
            Map.entry("hfr_fire", "fire"), Map.entry("hfr_phosphorus", "phosphorus"), Map.entry("hfr_balefire", "balefire"),
            Map.entry("hfr_blackfire", "blackfire"), Map.entry("shield", "shield"), Map.entry("maxShield", "maxShield"),
            Map.entry("reputation", "reputation"), Map.entry("enableBackpack", "enableBackpack"),
            Map.entry("enableHUD", "enableHUD"), Map.entry("enableMagnet", "enableMagnet"), Map.entry("ducked", "hasDucked"));
    /** Continuum reads these as doubles and ints; anything else becomes its default. */
    private static final Set<String> DOUBLES = Set.of("rads", "digamma");
    private static final Set<String> FLOATS = Set.of("shield", "maxShield");
    private static final Set<String> BOOLEANS = Set.of("enableBackpack", "enableHUD", "enableMagnet", "hasDucked");
    private static final Set<String> CHECK_IGNORED = Set.of("id", "Passengers");
    private static final String[] BOMBER_PAYLOAD = {"carpet", "napalm", "chlorine", "orange", "abomb", "stinger", "boxcar", "pc"};
    private static final String[] SOYUZ_SKIN = {"NORMAL", "LUNAR", "POST_WAR"};
    private static final int SOYUZ_SLOTS = 18;

    private NeoEntities() {}

    /** False when the entity was parked and must leave its list. */
    static boolean convert(NeoCtx ctx, CompoundTag entity, String id, String where) {
        living(ctx, entity, where);
        if (!ctx.tables.isSource(id)) return true;
        String path = id.substring("hbmsntm:".length());
        // vanilla's projectile bookkeeping; Continuum's missiles, bullets and debris are no vanilla projectiles
        entity.remove("HasBeenShot");
        entity.remove("LeftOwner");
        if (path.startsWith("missile_")) missile(entity, path);
        switch (path) {
            case "fallout_rain" -> renames(entity, "Scale", "scale", "Chunks", "chunks", "OuterChunks", "outerChunks");
            case "black_hole", "digamma_quasar" -> renames(entity, "Size", "size", "BreaksBlocks", "breaksBlocks");
            case "vortex" -> renames(entity, "Size", "size", "BreaksBlocks", "breaksBlocks", "ShrinkRate", "shrinkRate");
            case "raging_vortex" -> renames(entity, "Size", "size", "BreaksBlocks", "breaksBlocks", "VortexTimer", "vortexTimer");
            case "meteor" -> renames(entity, "Safe", "safe");
            case "shrapnel" -> renames(entity, "Type", "trail");
            case "rubble" -> rubble(ctx, entity, where);
            case "falling_block" -> fallingBlock(ctx, entity, where);
            case "bomber" -> {
                renames(entity, "BombStart", "bombStart", "BombStop", "bombStop", "BombRate", "bombRate", "Style", "style",
                        "TickCount", "ticksExisted", "Health", "health");
                if (entity.get("Type") instanceof NumericTag type && type.getAsInt() >= 0 && type.getAsInt() < BOMBER_PAYLOAD.length) {
                    entity.putString("payload", BOMBER_PAYLOAD[type.getAsInt()]);
                    entity.remove("Type");
                }
            }
            case "soyuz" -> {
                renames(entity, "TargetX", "targetX", "TargetZ", "targetZ", "Mode", "mode");
                soyuzPayload(ctx, entity, id, where);
                if (entity.get("Skin") instanceof NumericTag skin && skin.getAsInt() >= 0 && skin.getAsInt() < SOYUZ_SKIN.length) {
                    entity.putString("skin", SOYUZ_SKIN[skin.getAsInt()]);
                    entity.remove("Skin");
                }
            }
            case "tnt_primed_base" -> {
                // BlockId is the port server's raw block-state number, which no save records
                ctx.park("entity", where, id, entity);
                ctx.count("entities parked", 1);
                return false;
            }
            case "nuke_mk5" -> {
                // the port saves only the explosion's age, not its strength or radius, so it cannot go on
                ctx.park("entity", where, id, entity);
                ctx.count("entities parked", 1);
                return false;
            }
            default -> { }
        }
        return true;
    }

    /**
     * The port's 18 payload slots ({@code Items} with Slot bytes) as Continuum's {@code items}. The port orbits slot 0 in
     * satellite mode and delivers nothing in cargo mode, where Continuum would land a capsule: only that slot is carried.
     */
    private static void soyuzPayload(NeoCtx ctx, CompoundTag entity, String id, String where) {
        ListTag items = entity.getList("Items", Tag.TAG_COMPOUND);
        entity.remove("Items");
        ListTag rest = new ListTag();
        CompoundTag payload = null;
        for (Tag t : items) {
            CompoundTag entry = (CompoundTag) t;
            if (entity.getInt("mode") == 0 && entry.getByte("Slot") == 0 && payload == null) {
                payload = ctx.stack(entry.copy(), where + " payload");
                if (payload != null) payload.remove("Slot");
            } else {
                rest.add(entry);
            }
        }
        if (!rest.isEmpty()) ctx.park("entity_field", where + " Items", id, rest);
        if (payload == null) return;
        ListTag out = new ListTag();
        out.add(payload);
        for (int i = 1; i < SOYUZ_SLOTS; i++) out.add(new CompoundTag());
        entity.put("items", out);
    }

    /** 1.7's missile keys, except the position ({@code po*}) and speed ({@code veloc}) Continuum names shorter. */
    private static void missile(CompoundTag entity, String path) {
        renames(entity, "posX", "poX", "posY", "poY", "posZ", "poZ", "velocity", "veloc", "Velocity", "veloc");
    }

    private static void rubble(NeoCtx ctx, CompoundTag entity, String where) {
        String block = entity.getString("Block");
        if (block.isEmpty()) return;
        CompoundTag state = blockState(ctx, block);
        if (state == null) return;
        SavedIds.putState(entity, "blockState", Continuum.state(state));
        entity.remove("Block");
    }

    private static void fallingBlock(NeoCtx ctx, CompoundTag entity, String where) {
        if (entity.contains("BlockState", Tag.TAG_COMPOUND)) {
            CompoundTag state = entity.getCompound("BlockState");
            if (ctx.tables.isSource(state.getString("Name"))) entity.put("BlockState", ctx.tables.blocks.convert(state).state());
        }
        if (entity.contains("TileEntityData", Tag.TAG_COMPOUND)) {
            CompoundTag be = entity.getCompound("TileEntityData");
            if (ctx.tables.isSource(be.getString("id"))) {
                ctx.park("entity_field", where + " TileEntityData", be.getString("id"), be);
                entity.remove("TileEntityData");
            } else {
                ctx.held(be, where + " TileEntityData");
            }
        }
    }

    /** A block named by id, the port's converted, as a saved state; null when nothing here takes it. */
    private static CompoundTag blockState(NeoCtx ctx, String id) {
        CompoundTag entry = new CompoundTag();
        entry.putString("Name", id);
        if (ctx.tables.isSource(id)) entry = ctx.tables.blocks.convert(entry).state();
        ResourceLocation rl = ResourceLocation.tryParse(entry.getString("Name"));
        if (rl == null || !BuiltInRegistries.BLOCK.containsKey(rl)) return null;
        return NbtUtils.writeBlockState(Continuum.state(entry));
    }

    private static void renames(CompoundTag tag, String... pairs) {
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            if (!tag.contains(pairs[i])) continue;
            tag.put(pairs[i + 1], tag.get(pairs[i]));
            tag.remove(pairs[i]);
        }
    }

    /**
     * The port's attachments, effects and digamma modifier on any living entity, player or mob. Contamination effects
     * were saved as {@code cont_N} with a count; Continuum keeps a list.
     */
    static void living(NeoCtx ctx, CompoundTag entity, String where) {
        CompoundTag attachments = entity.getCompound("neoforge:attachments");
        CompoundTag living = attachments.getCompound(LIVING);
        CompoundTag player = attachments.getCompound(PLAYER);
        if (!living.isEmpty() || !player.isEmpty()) {
            CompoundTag out = attachments.getCompound("hbm:living_props").copy();
            out.putString("fmt", "v1");
            CompoundTag rest = new CompoundTag();
            for (CompoundTag source : List.of(living, player)) {
                for (String key : source.getAllKeys()) {
                    String to = PROPS.get(key);
                    Tag value = source.get(key);
                    if (to == null || !(value instanceof NumericTag n)) {
                        // the port attaches its props to every living entity; a value left at zero says nothing
                        boolean unset = value instanceof NumericTag z && z.getAsDouble() == 0;
                        if (!unset && !key.startsWith("cont_") && !key.equals("hfr_cont_count") && !key.equals("ignoreArmor")) rest.put(key, value.copy());
                        continue;
                    }
                    if (DOUBLES.contains(to)) out.putDouble(to, n.getAsDouble());
                    else if (FLOATS.contains(to)) out.putFloat(to, n.getAsFloat());
                    else if (BOOLEANS.contains(to)) out.putBoolean(to, n.getAsByte() != 0);
                    else out.putInt(to, n.getAsInt());
                }
            }
            ListTag cont = new ListTag();
            int count = living.getInt("hfr_cont_count");
            for (int i = 0; i < count; i++) {
                CompoundTag effect = living.getCompound("cont_" + i);
                if (effect.isEmpty()) continue;
                CompoundTag c = new CompoundTag();
                c.putDouble("maxRad", effect.getDouble("maxRad"));
                c.putInt("maxTime", effect.getInt("maxTime"));
                c.putInt("time", effect.getInt("time"));
                // the port saves the flag beside the effects but reads it from inside each one, so none keeps it
                c.putBoolean("ignoreArmor", false);
                cont.add(c);
            }
            if (!cont.isEmpty()) out.put("cont", cont);
            for (String key : living.getAllKeys())
                if (key.startsWith("cont_") && !key.equals("hfr_cont_count") && intSuffix(key) >= count) rest.put(key, living.get(key).copy());
            if (!rest.isEmpty()) ctx.park("living_props", where, entity.getString("id"), rest);
            attachments.put("hbm:living_props", out);
            attachments.remove(LIVING);
            attachments.remove(PLAYER);
            entity.put("neoforge:attachments", attachments);
            ctx.count("living props converted", 1);
        }
        effects(ctx, entity, where);
        for (Tag t : entity.getList("attributes", Tag.TAG_COMPOUND)) {
            for (Tag m : ((CompoundTag) t).getList("modifiers", Tag.TAG_COMPOUND)) {
                CompoundTag modifier = (CompoundTag) m;
                if (modifier.getString("id").equals("hbmsntm:digamma")) modifier.putString("id", "hbm:digamma");
            }
        }
    }

    private static int intSuffix(String key) {
        try {
            return Integer.parseInt(key.substring(key.indexOf('_') + 1));
        } catch (NumberFormatException e) {
            // not one of the numbered effects
            return Integer.MAX_VALUE;
        }
    }

    /** The port's effects under Continuum's ids; one with none is parked. */
    private static void effects(NeoCtx ctx, CompoundTag entity, String where) {
        if (!entity.contains("active_effects", Tag.TAG_LIST)) return;
        ListTag effects = entity.getList("active_effects", Tag.TAG_COMPOUND);
        for (int i = effects.size() - 1; i >= 0; i--) {
            CompoundTag effect = effects.getCompound(i);
            String id = effect.getString("id");
            if (!ctx.tables.isSource(id)) continue;
            String to = ctx.effect(id);
            if (to == null) {
                ctx.park("effect", where, id, effect);
                effects.remove(i);
            } else {
                effect.putString("id", to);
                ctx.count("effects renamed", 1);
            }
        }
    }

    /** A converted entity with HBM data, checked against Continuum's own save once a level exists. */
    static void recordCheck(NeoCtx ctx, CompoundTag entity, String portId, String where) {
        String id = entity.getString("id");
        boolean hbm = id.startsWith("hbm:") || entity.getCompound("neoforge:attachments").contains("hbm:living_props");
        if (!hbm || !(ctx.tables.isSource(portId) || entity.getCompound("neoforge:attachments").contains("hbm:living_props"))) return;
        CompoundTag record = new CompoundTag();
        record.putString("dim", "minecraft:overworld");
        record.putString("where", where);
        record.put("nbt", entity.copy());
        ctx.add(NeoSource.ENTITIES, record);
    }

    /** Re-saves a converted entity through Continuum; what it did not keep is parked. */
    static void check(TableCtx ctx, ServerLevel level, CompoundTag record) {
        CompoundTag nbt = record.getCompound("nbt");
        boolean player = nbt.getString("id").isEmpty();
        CompoundTag probe = nbt;
        if (player) {
            probe = new CompoundTag();
            probe.putString("id", "minecraft:pig");
            probe.put("neoforge:attachments", nbt.getCompound("neoforge:attachments"));
        }
        Entity entity;
        try {
            entity = EntityType.create(probe.copy(), level).orElse(null);
        } catch (RuntimeException e) {
            // vanilla's chunk load catches the same failure and drops the entity
            entity = null;
        }
        Map<String, Tag> lost;
        if (entity == null) {
            lost = NbtDiff.everything(probe, CHECK_IGNORED);
        } else {
            try {
                lost = NbtDiff.lost(probe, entity.saveWithoutId(new CompoundTag()), CHECK_IGNORED);
            } catch (RuntimeException e) {
                // an entity whose save needs more world than a fresh probe has
                ctx.count("entities unchecked", 1);
                return;
            }
        }
        for (Map.Entry<String, Tag> field : lost.entrySet())
            ctx.park("entity_field", record.getString("where") + " " + field.getKey(), nbt.getString("id"), field.getValue());
        ctx.count("entities checked", 1);
        ctx.count("entity fields Continuum did not keep", lost.size());
    }
}
