package com.hbm.portimport.source.reinhardt;

import com.hbm.entity.projectile.EntityRBMKDebris.DebrisType;
import com.hbm.portimport.toolkit.IdTable;
import com.hbm.util.SavedIds;
import java.util.List;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;

/** Entity data beyond the id: living data on every living entity, the port's or vanilla's. */
final class Entities {
    private Entities() {}

    static void convert(ReinhardtCtx ctx, CompoundTag entity, String where) {
        if (entity.contains("Health") || entity.contains("neoforge:attachments", Tag.TAG_COMPOUND) || entity.contains("NeoForgeData", Tag.TAG_COMPOUND))
            Living.convert(ctx, entity, where, false);
        offers(ctx, entity, where);
        held(ctx, entity, where);
        numbers(ctx, entity, where);
        // an empty stack the port wrote as {}, which Continuum's stack codec refuses
        if (entity.get("Item") instanceof CompoundTag item && item.isEmpty()) entity.remove("Item");
    }

    /** Values the port's entities save as 1.7 numbers, which Continuum saves by name. */
    private static void numbers(ReinhardtCtx ctx, CompoundTag entity, String where) {
        String id = entity.getString("id");
        if (!id.startsWith(ReinhardtSource.NAMESPACE + ":")) return;
        switch (id.substring(ReinhardtSource.NAMESPACE.length() + 1)) {
            case "entity_mist" -> {
                // the port's mist kind is derived from its fluid in Continuum, whose "type" is the fluid
                if (entity.getInt("type") != 0) ctx.park("entity_data", where, "mist type", entity.get("type").copy());
                entity.remove("type");
                fluid(ctx, entity, "fluid_id", "type");
            }
            case "entity_disperser_canister" -> fluid(ctx, entity, "fluid", "fluid");
            case "entity_rbmk_debris" -> {
                DebrisType[] types = DebrisType.values();
                int i = entity.getInt("debtype");
                if (i >= 0 && i < types.length) SavedIds.putEnum(entity, "debtype", types[i]);
            }
            default -> {}
        }
    }

    private static void fluid(ReinhardtCtx ctx, CompoundTag entity, String from, String to) {
        if (!(entity.get(from) instanceof NumericTag id)) return;
        // -1: an empty canister
        if (id.getAsInt() < 0) {
            entity.remove(from);
            return;
        }
        String fluid = ctx.tables.fluids.byId(ctx.portVersion, id.getAsInt());
        entity.remove(from);
        if (fluid != null && !fluid.equals(IdTable.PARK)) entity.putString(to, fluid);
        else ctx.park("entity_data", where(entity), "fluid id " + id.getAsInt(), id.copy());
    }

    private static String where(CompoundTag entity) {
        return entity.getString("id") + " " + entity.getList("Pos", Tag.TAG_DOUBLE);
    }

    /** Kept on any entity although a fresh one leaves them out: set only when the entity has them. */
    private static final Set<String> OPTIONAL = Set.of("id", "UUID", "Pos", "Motion", "Rotation", "Passengers", "CustomName",
            "CustomNameVisible", "Tags", "Glowing", "Silent", "NoGravity", "NoAI", "HasVisualFire", "active_effects", "neoforge:attachments",
            "NeoForgeData", "leash", "Leash", "HandItems", "ArmorItems", "HandDropChances", "ArmorDropChances", "PersistenceRequired",
            "body_armor_item", "body_armor_drop_chance", "DeathLootTable", "DeathLootTableSeed", "Owner", "Item", "data");

    /**
     * A port entity under Continuum's id keeps only the keys Continuum's entity saves; the rest is parked with its
     * place, as Continuum's entity would drop it on load.
     */
    static void trim(ReinhardtCtx ctx, String portId, CompoundTag entity, String where) {
        Set<String> keeps = ReinhardtTables.entityKeys().get(entity.getString("id"));
        if (keeps == null) return;
        CompoundTag dropped = new CompoundTag();
        for (String key : List.copyOf(entity.getAllKeys())) {
            if (keeps.contains(key) || OPTIONAL.contains(key)) continue;
            dropped.put(key, entity.get(key));
            entity.remove(key);
        }
        if (!dropped.isEmpty()) {
            ctx.park("entity_data", where, portId, dropped);
            ctx.report.count("entity values parked");
        }
    }

    /** Stacks the port's entities keep under their own keys ({@code grenade}, {@code Missile}, ...). */
    private static void held(ReinhardtCtx ctx, CompoundTag entity, String where) {
        for (String key : List.copyOf(entity.getAllKeys())) {
            if (!(entity.get(key) instanceof CompoundTag child) || !child.contains("id", Tag.TAG_STRING) || !child.contains("count")) continue;
            if (!ctx.tables.isSource(child.getString("id"))) continue;
            CompoundTag out = ctx.stack(child, where + " " + key);
            if (out == null) entity.remove(key);
            else entity.put(key, out);
        }
    }

    /** A trader's offers; one whose stack was parked is parked whole, as a trade missing a side is no trade. */
    private static void offers(ReinhardtCtx ctx, CompoundTag entity, String where) {
        ListTag recipes = entity.getCompound("Offers").getList("Recipes", Tag.TAG_COMPOUND);
        for (int i = recipes.size() - 1; i >= 0; i--) {
            CompoundTag offer = recipes.getCompound(i);
            CompoundTag original = offer.copy();
            for (String key : List.of("buy", "buyB", "sell")) {
                if (!offer.contains(key, Tag.TAG_COMPOUND)) continue;
                CompoundTag out = ctx.stack(offer.getCompound(key), where + " offer " + key);
                if (out == null) {
                    ctx.park("trade", where, key, original);
                    recipes.remove(i);
                    break;
                }
                offer.put(key, out);
            }
        }
    }
}
