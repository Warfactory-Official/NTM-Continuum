package com.hbm.portimport.source.modernized;

import com.hbm.portimport.target.Continuum;
import com.hbm.portimport.toolkit.BlockTable;
import com.hbm.portimport.toolkit.IdTable;
import com.hbm.portimport.toolkit.PortStacks;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.util.SavedIds;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.ItemStack;

/**
 * Living and entity data: the port's radiation and lung values become Continuum's living props (Golem reads the
 * {@code HbmLivingProps} child once on load), its effects take Continuum's ids, and a port entity's own keys are renamed
 * where Continuum's entity has them and parked otherwise.
 */
final class Living {
    /** Read once by Continuum's living props on the entity's first load: see {@code HbmLivingProps.DATA}. */
    private static final String PROPS = "HbmLivingProps";
    /** Keys vanilla and Forge read on any entity; everything else a port entity saved is its own. */
    private static final Set<String> VANILLA = Set.of("id", "Pos", "Motion", "Rotation", "FallDistance", "Fire", "Air", "OnGround",
            "Invulnerable", "PortalCooldown", "UUID", "CustomName", "CustomNameVisible", "Silent", "NoGravity", "Glowing",
            "TicksFrozen", "HasVisualFire", "Tags", "Passengers", "ForgeCaps", "ForgeData", "NeoForgeData", "CanUpdate", "Health", "HurtTime",
            "HurtByTimestamp", "DeathTime", "AbsorptionAmount", "Attributes", "ActiveEffects", "attributes", "active_effects", "neoforge:attachments", "FallFlying", "Brain",
            "CanPickUpLoot", "PersistenceRequired", "ArmorItems", "HandItems", "ArmorDropChances", "HandDropChances", "Leash",
            "LeftHanded", "DeathLootTable", "DeathLootTableSeed", "NoAI", "Team", "ExplosionRadius", "Fuse", "ignited", "powered",
            "Time", "DropItem", "HurtEntities", "FallHurtMax", "FallHurtAmount", "BlockState", "TileEntityData", PROPS);
    /** Port entity key, Continuum key and type ({@link Spec#field}), by port entity id. */
    private static final Map<String, List<String[]>> RENAMES = new HashMap<>();
    private static final List<String> PLAYER_SCRATCH = List.of("hbm_power_armor_", "hbm_was_in_air", "hbm_max_fall", "hbm_smash",
            "hbm_hard_landing_occured", "hbm_fsb_", "hbm_has_geiger_device", "hbm_geiger_check_tick");

    static {
        List<String[]> missile = List.of(new String[]{"TargetX", "tX", "i"}, new String[]{"TargetZ", "tZ", "i"},
                new String[]{"StartX", "sX", "i"}, new String[]{"StartZ", "sZ", "i"}, new String[]{"Velocity", "veloc", "d"},
                new String[]{"AccelXZ", "accel", "d"}, new String[]{"DecelY", "decel", "d"});
        for (String id : List.of("abm", "bhole", "burst", "buster", "buster_strong", "cluster", "cluster_strong", "decoy", "doomsday",
                "doomsday_rusted", "drill", "emp", "emp_strong", "generic", "incendiary", "incendiary_strong", "inferno", "micro",
                "nuclear", "nuclear_cluster", "rain", "schrabidium", "shuttle", "stealth", "strong", "taint", "test", "volcano"))
            RENAMES.put("hbm_m:missile_" + id, missile);
        RENAMES.put("hbm_m:nuke_mk3", List.of(new String[]{"age", "age", "i"}, new String[]{"coefficient", "coefficient", "f"},
                new String[]{"coefficient2", "coefficient2", "f"}, new String[]{"destructionRange", "destructionRange", "i"},
                new String[]{"did", "did", "b"}, new String[]{"milliTime", "milliTime", "l"}, new String[]{"speed", "speed", "i"}));
        RENAMES.put("hbm_m:tom_blast", List.of(new String[]{"age", "age", "i"}, new String[]{"destructionRange", "destructionRange", "i"},
                new String[]{"did", "did", "b"}, new String[]{"speed", "speed", "i"}));
        List<String[]> blackHole = List.of(new String[]{"BreaksBlocks", "breaksBlocks", "b"}, new String[]{"Size", "size", "f"});
        RENAMES.put("hbm_m:black_hole", blackHole);
        RENAMES.put("hbm_m:digamma_quasar", blackHole);
        RENAMES.put("hbm_m:vortex", List.of(blackHole.get(0), blackHole.get(1), new String[]{"ShrinkRate", "shrinkRate", "f"}));
        RENAMES.put("hbm_m:raging_vortex", List.of(blackHole.get(0), blackHole.get(1), new String[]{"ShrinkRate", "shrinkRate", "f"},
                new String[]{"VortexTimer", "vortexTimer", "i"}));
        RENAMES.put("hbm_m:soyuz", List.of(new String[]{"targetX", "targetX", "i"}, new String[]{"targetZ", "targetZ", "i"},
                new String[]{"mode", "mode", "i"}));
        // both save chunk x, z pairs
        RENAMES.put("hbm_m:nuke_fallout_rain", List.of(new String[]{"Scale", "scale", "i"}, new String[]{"Chunks", "chunks", "I"},
                new String[]{"OuterChunks", "outerChunks", "I"}));
        RENAMES.put("hbm_m:cloud_fleija", List.<String[]>of(new String[]{"age", "age", "s"}));
        RENAMES.put("hbm_m:entity_mist", List.of(new String[]{"height", "height", "f"}, new String[]{"width", "width", "f"}));
    }

    private Living() {}

    /** The payload Continuum's bomber drops for each of the port's airstrike entities. */
    private static final Map<String, String> AIRSTRIKES = Map.of("hbm_m:airstrike", "CARPET", "hbm_m:airstrikenuke", "ABOMB",
            "hbm_m:airstrikeagent", "ORANGE");
    private static final int SOYUZ_SLOTS = 18;

    /** One saved entity, before its id is converted; passengers too. */
    static void entity(ModernizedCtx ctx, CompoundTag entity, String where) {
        props(ctx, entity, persistent(entity), "NTM_EXT_LIVING", where, false);
        effects(ctx, entity, where);
        String id = entity.getString("id");
        if (id.equals("hbm_m:falling_sellafit") || id.equals("minecraft:falling_block")) fallingBlock(ctx, entity, id, where);
        // keys written here in Continuum's shape, which the own-key pass leaves alone
        Set<String> written = new HashSet<>();
        if (id.equals("hbm_m:rubble") && rubble(ctx, entity, id, where)) written.add("blockState");
        if ((id.equals("hbm_m:soyuz") || id.equals("hbm_m:soyuz_capsule")) && payload(ctx, entity, id, where)) written.add("items");
        if (AIRSTRIKES.containsKey(id)) {
            entity.putString("payload", AIRSTRIKES.get(id));
            written.add("payload");
        }
        String to = ctx.tables.entities.get(id);
        if (ctx.tables.isSource(id) && to != null && !to.equals(IdTable.PARK)) ownKeys(ctx, entity, id, where, written);
        for (Tag t : entity.getList("Passengers", Tag.TAG_COMPOUND)) entity(ctx, (CompoundTag) t, where + " passenger");
    }

    private static CompoundTag persistent(CompoundTag entity) {
        return entity.getCompound(entity.contains("NeoForgeData", Tag.TAG_COMPOUND) ? "NeoForgeData" : "ForgeData");
    }

    /** A player file or the host player in level.dat. */
    static void player(TableCtx table, CompoundTag player, String where) {
        ModernizedCtx ctx = (ModernizedCtx) table;
        CompoundTag data = persistent(player);
        props(ctx, player, data, "NTM_EXT_LIVING", where, true);
        if (data.contains("hbm_m_player_radiation", Tag.TAG_COMPOUND)) {
            CompoundTag props = player.getCompound(PROPS);
            props.putString("fmt", "v1");
            props.putDouble("rads", data.getCompound("hbm_m_player_radiation").getFloat("radiationLevel"));
            player.put(PROPS, props);
            data.remove("hbm_m_player_radiation");
            ctx.report.count("player radiation converted");
        }
        for (String key : List.copyOf(data.getAllKeys())) {
            for (String prefix : PLAYER_SCRATCH) {
                if (!key.startsWith(prefix)) continue;
                ctx.park("player_data", where + " persistent data", key, data.get(key));
                data.remove(key);
                break;
            }
        }
        effects(ctx, player, where);
    }

    /**
     * The port's {@code NTM_EXT_LIVING} values as Continuum's, by their 1.7 names. A player's radiation is in
     * {@code hbm_m_player_radiation} instead, so a player's {@code radiation} here is never read and is parked if set.
     */
    private static void props(ModernizedCtx ctx, CompoundTag entity, CompoundTag forgeData, String key, String where, boolean player) {
        if (!forgeData.contains(key, Tag.TAG_COMPOUND)) return;
        CompoundTag from = forgeData.getCompound(key);
        CompoundTag props = entity.getCompound(PROPS);
        props.putString("fmt", "v1");
        if (!player) props.putDouble("rads", from.getDouble("radiation"));
        props.putDouble("envRads", from.getDouble("radEnv"));
        props.putDouble("radBuf", from.getDouble("radBuf"));
        props.putDouble("digamma", from.getDouble("digamma"));
        props.putInt("asbestos", from.getInt("asbestos"));
        props.putInt("blacklung", from.getInt("blackLung"));
        entity.put(PROPS, props);
        CompoundTag rest = from.copy();
        for (String k : List.of("radiation", "radEnv", "radBuf", "digamma", "asbestos", "blackLung")) rest.remove(k);
        if (player && from.getDouble("radiation") != 0) rest.put("radiation", from.get("radiation").copy());
        if (!rest.isEmpty()) ctx.park("entity_data", where + " persistent data." + key, entity.getString("id"), rest);
        forgeData.remove(key);
        ctx.report.count("living props converted");
    }

    /** Port effects under Continuum's ids, in 1.20.1's {@code ActiveEffects} with Forge's {@code forge:id}. */
    private static void effects(ModernizedCtx ctx, CompoundTag entity, String where) {
        effects(ctx, entity.getList("ActiveEffects", Tag.TAG_COMPOUND), "forge:id", where);
        effects(ctx, entity.getList("active_effects", Tag.TAG_COMPOUND), "id", where);
    }

    private static void effects(ModernizedCtx ctx, ListTag effects, String key, String where) {
        for (int i = effects.size() - 1; i >= 0; i--) {
            CompoundTag effect = effects.getCompound(i);
            String id = effect.getString(key);
            if (!ctx.tables.isSource(id)) continue;
            String to = ModernizedSource.EFFECTS.get(id);
            MobEffect target = to == null || to.equals(IdTable.PARK) ? null : BuiltInRegistries.MOB_EFFECT.get(ResourceLocation.tryParse(to));
            if (target == null) {
                ctx.park("effect", where, id, effect);
                effects.remove(i);
                continue;
            }
            effect.putString(key, to);
            if (key.equals("forge:id")) effect.putInt("Id", BuiltInRegistries.MOB_EFFECT.getId(target));
            ctx.report.count("effects converted");
        }
    }

    /** A falling block's state by the block table; a block that does not map stays in the leftovers and the entity falls as air. */
    private static void fallingBlock(ModernizedCtx ctx, CompoundTag entity, String id, String where) {
        CompoundTag state = entity.getCompound("BlockState");
        if (!ctx.tables.isSource(state.getString("Name"))) return;
        BlockTable.Result result = ctx.tables.blocks.convert(state);
        if (result.action() != BlockTable.Action.MAP && result.action() != BlockTable.Action.CORE)
            ctx.park("entity_field", where + " BlockState", id, state.copy());
        entity.put("BlockState", result.state());
    }

    /** Rubble's block, saved by the port as a state compound and by Continuum as a state name. */
    private static boolean rubble(ModernizedCtx ctx, CompoundTag entity, String id, String where) {
        if (!entity.contains("BlockState", Tag.TAG_COMPOUND)) return false;
        CompoundTag state = entity.getCompound("BlockState");
        entity.remove("BlockState");
        if (ctx.tables.isSource(state.getString("Name"))) {
            BlockTable.Result result = ctx.tables.blocks.convert(state);
            if (result.action() != BlockTable.Action.MAP && result.action() != BlockTable.Action.CORE) {
                ctx.park("entity_field", where + " BlockState", id, state);
                return false;
            }
            state = result.state();
        }
        SavedIds.putState(entity, "blockState", Continuum.state(state));
        return true;
    }

    /**
     * The port's {@code payload} list ({@code Slot} ints, 18 slots): the rocket's as Continuum's 18 stacks by index, the
     * capsule's as {@code {slot, item}} entries. The port delivers cargo, so every slot is carried.
     */
    private static boolean payload(ModernizedCtx ctx, CompoundTag entity, String id, String where) {
        if (!entity.contains("payload", Tag.TAG_LIST)) return false;
        ListTag port = entity.getList("payload", Tag.TAG_COMPOUND);
        entity.remove("payload");
        CompoundTag[] slots = new CompoundTag[SOYUZ_SLOTS];
        for (Tag t : port) {
            CompoundTag saved = ((CompoundTag) t).copy();
            int slot = saved.getInt("Slot");
            saved.remove("Slot");
            if (slot < 0 || slot >= SOYUZ_SLOTS) {
                ctx.park("entity_field", where + " payload", id, t.copy());
                continue;
            }
            slots[slot] = ctx.stack(saved, where + " payload " + slot);
        }
        CompoundTag empty = PortStacks.save(ItemStack.EMPTY, ctx.registries);
        ListTag out = new ListTag();
        for (int i = 0; i < SOYUZ_SLOTS; i++) {
            if (id.equals("hbm_m:soyuz")) {
                out.add(slots[i] != null ? slots[i] : empty == null ? new CompoundTag() : empty.copy());
            } else if (slots[i] != null) {
                CompoundTag entry = new CompoundTag();
                entry.putByte("slot", (byte) i);
                entry.put("item", slots[i]);
                out.add(entry);
            }
        }
        entity.put("items", out);
        return true;
    }

    /** A port entity's own keys: renamed where Continuum's entity reads them, parked otherwise. */
    private static void ownKeys(ModernizedCtx ctx, CompoundTag entity, String id, String where, Set<String> written) {
        CompoundTag rest = new CompoundTag();
        Map<String, String[]> renames = new HashMap<>();
        for (String[] r : RENAMES.getOrDefault(id, List.of())) renames.put(r[0], r);
        for (String key : List.copyOf(entity.getAllKeys())) {
            if (VANILLA.contains(key) || written.contains(key)) continue;
            Tag value = entity.get(key);
            String[] rename = renames.get(key);
            Tag cast = rename == null ? null : rename[2].equals("I") ? value instanceof IntArrayTag ? value.copy() : null
                    : Spec.cast(value, (byte) rename[2].charAt(0));
            entity.remove(key);
            if (cast != null) entity.put(rename[1], cast);
            else rest.put(key, value);
        }
        if (!rest.isEmpty()) ctx.park("entity_data", where, id, rest);
        // Continuum's missile sets its motion from moX/moY/moZ after vanilla reads Motion; the port keeps it in Motion only
        ListTag motion = entity.getList("Motion", Tag.TAG_DOUBLE);
        if (id.startsWith("hbm_m:missile_") && motion.size() == 3) {
            entity.putDouble("moX", motion.getDouble(0));
            entity.putDouble("moY", motion.getDouble(1));
            entity.putDouble("moZ", motion.getDouble(2));
        }
    }
}
