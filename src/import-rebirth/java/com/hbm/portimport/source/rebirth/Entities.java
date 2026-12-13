package com.hbm.portimport.source.rebirth;

import com.hbm.entity.logic.EntityC130;
import com.hbm.entity.projectile.EntityRBMKDebris;
import com.hbm.entity.projectile.EntityZirnoxDebris;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ItemEnums;
import com.hbm.items.tool.ItemModMinecart.EnumCartBase;
import com.hbm.items.weapon.ItemAmmoArty;
import com.hbm.items.weapon.ItemGenericGrenade;
import com.hbm.items.weapon.grenade.ItemGrenadeUniversal;
import com.hbm.portimport.toolkit.BlockTable;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/**
 * Entity data beyond the id: stacks anywhere in it (cargo, payloads, a Soyuz's items), a carried block state by
 * Continuum's name, and the raw global block-state numbers Rebirth saves beside it, which mean nothing in another game.
 */
final class Entities {
    private Entities() {}

    static void convert(RebirthCtx ctx, CompoundTag entity, String where) {
        String id = entity.getString("id");
        for (String key : List.copyOf(entity.getAllKeys())) {
            if (key.equals("Passengers")) continue;
            ctx.nested(entity.get(key), where + " " + key);
        }
        if (entity.contains("BlockState", Tag.TAG_COMPOUND)) {
            CompoundTag state = entity.getCompound("BlockState");
            if (ctx.tables.isSource(state.getString("Name"))) {
                BlockTable.Result result = ctx.tables.blocks.convert(state);
                if (result.action() == BlockTable.Action.MAP || result.action() == BlockTable.Action.CORE) {
                    entity.put("BlockState", result.state());
                } else {
                    ctx.park("entity_block", where + " BlockState", state.getString("Name"), state.copy());
                    entity.remove("BlockState");
                }
            }
        }
        if (id.equals("hbm:entity_himars_rocket")) LegacyFields.himars(entity, ctx, "entity_field", where, RebirthSource.MOD + ":entity_himars");
        // Rebirth keeps 1.7's ordinals, in 1.7's order on both sides; Continuum saves the names
        if (id.equals("hbm:rbmk_debris")) LegacyFields.name(entity, "debtype", "debtype", EntityRBMKDebris.DebrisType.values(), ctx, "entity_field", where, id);
        if (id.equals("hbm:entity_zirnox_debris")) LegacyFields.name(entity, "debtype", "type", EntityZirnoxDebris.DebrisType.values(), ctx, "entity_field", where, id);
        if (id.equals("hbm:entity_artillery_shell")) LegacyFields.name(entity, "type", "type", ItemAmmoArty.ArtilleryShellType.values(), ctx, "entity_field", where, id);
        if (id.startsWith("hbm:entity_cart_")) LegacyFields.name(entity, "base", "base", EnumCartBase.values(), ctx, "entity_field", where, id);
        if (id.equals("hbm:c130")) LegacyFields.name(entity, "payload", "payload", EntityC130.C130PayloadType.values(), ctx, "entity_field", where, id);
        if (id.equals("hbm:entity_soyuz")) LegacyFields.name(entity, "skin", "skin", ItemEnums.SoyuzSkinType.VALUES, ctx, "entity_field", where, id);
        if (id.equals("hbm:entity_soyuz_capsule")) LegacyFields.name(entity, "soyuz", "soyuz", ItemEnums.SoyuzSkinType.VALUES, ctx, "entity_field", where, id);
        if (id.equals("hbm:entity_mist")) numericFluid(ctx, entity, "type", where, id);
        if (id.equals("hbm:disperser_canister")) numericFluid(ctx, entity, "fluid", where, id);
        if (id.equals("hbm:entity_delivery_drone")) droneFluid(ctx, entity, where, id);
        if (entity.get("blockState") instanceof NumericTag raw) {
            ctx.park("entity_field", where + " blockState", id, raw.copy());
            entity.remove("blockState");
        }
    }

    /** A 1.7 fluid number Rebirth saves, as Continuum's fluid name; a number with no fluid is parked. */
    private static void numericFluid(RebirthCtx ctx, CompoundTag entity, String key, String where, String id) {
        if (!(entity.get(key) instanceof NumericTag number)) return;
        FluidType type = Machines.fluid(number, null, ctx);
        entity.remove(key);
        if (type == null) ctx.park("entity_field", where + " " + key, id, number.copy());
        else Fluids.write(entity, key, type);
    }

    /** The drone's cargo, a Forge {@code {FluidName, Amount}}, as Continuum's {@code {type, amount}}; its {@code load} is the express flag. */
    private static void droneFluid(RebirthCtx ctx, CompoundTag entity, String where, String id) {
        if (entity.contains("load")) {
            entity.putBoolean("express", entity.getBoolean("load"));
            entity.remove("load");
        }
        if (!(entity.get("fluid") instanceof CompoundTag forge) || !forge.contains("FluidName")) return;
        entity.remove("fluid");
        int amount = forge.getInt("Amount");
        if (amount <= 0) return;
        String name = forge.getString("FluidName");
        FluidType type = Machines.fluid(StringTag.valueOf(name), null, ctx);
        if (type == null && Fluids.byRegistryNameExact(name) != Fluids.NONE) type = Fluids.byRegistryNameExact(name);
        if (type == null || type == Fluids.NONE) {
            ctx.park("entity_field", where + " fluid", id, forge);
            return;
        }
        CompoundTag fluid = new CompoundTag();
        Fluids.write(fluid, "type", type);
        fluid.putInt("amount", amount);
        entity.put("fluid", fluid);
    }

    /**
     * Rebirth's thrown grenade carries its item: a generic grenade becomes Continuum's bouncy grenade holding it, a
     * universal grenade the universal grenade entity. False when Continuum has neither for the item: the entity is parked.
     */
    static boolean thrown(RebirthCtx ctx, CompoundTag entity, String where) {
        ItemStack item = entity.get("Item") instanceof CompoundTag saved ? ctx.decode(saved) : null;
        if (item == null || !(item.getItem() instanceof ItemGenericGrenade || item.getItem() instanceof ItemGrenadeUniversal)) {
            ctx.park("entity", where, RebirthSource.MOD + ":entity_dynamite_stick", entity.copy());
            return false;
        }
        entity.put("grenade", entity.get("Item"));
        entity.remove("Item");
        if (item.getItem() instanceof ItemGrenadeUniversal) {
            entity.putString("id", "hbm:grenade_universal");
            // the universal grenade counts its fuze from the selectors, not a timer
            if (entity.getInt("timer") != 0) ctx.park("entity_field", where + " timer", RebirthSource.MOD + ":entity_dynamite_stick", entity.get("timer").copy());
            entity.remove("timer");
        }
        if (entity.getBoolean("stuck")) ctx.park("entity_field", where + " stuck", RebirthSource.MOD + ":entity_dynamite_stick", entity.get("stuck").copy());
        entity.remove("stuck");
        return true;
    }
}
