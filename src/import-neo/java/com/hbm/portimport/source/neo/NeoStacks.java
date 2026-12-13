package com.hbm.portimport.source.neo;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.hbm.items.machine.ItemFluidTank;
import com.hbm.items.tool.ItemToolAbility;
import com.hbm.portimport.toolkit.ItemTable;
import com.hbm.portimport.toolkit.PortStack;
import com.hbm.portimport.toolkit.TableCtx;
import dev.golem.core.Ids;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.Item;

/**
 * The port's item data as Continuum keeps it. Fluids by number become fluid names, the 1.7-style keys in
 * {@code minecraft:custom_data} become Continuum's components, and any key left over is parked.
 */
final class NeoStacks {
    /** Items whose {@code hbmsntm:meta} is a FluidType number, not a subtype. */
    private static final Set<String> FLUID_META = Set.of("hbmsntm:fluid_tank_full", "hbmsntm:fluid_tank_lead_full",
            "hbmsntm:fluid_barrel_full", "hbmsntm:fluid_pack_full", "hbmsntm:fluid_icon", "hbmsntm:fluid_identifier_multi");
    private static final Set<String> SAT_CHIPS = Set.of("hbmsntm:satellite_laser", "hbmsntm:satellite_radar", "hbmsntm:satellite_interface");
    private static final Set<String> KEYS = Set.of("hbmsntm:key", "hbmsntm:key_fake", "hbmsntm:key_kit");

    private NeoStacks() {}

    static void components(PortStack stack, ItemTable.Row row, JsonObject out, TableCtx table, String where) {
        NeoCtx ctx = (NeoCtx) table;
        CompoundTag components = stack.components() == null ? new CompoundTag() : stack.components();
        CompoundTag data = components.getCompound("minecraft:custom_data").copy();
        CompoundTag extra = new CompoundTag();
        String id = stack.id();
        if (FLUID_META.contains(id)) fluidMeta(ctx, id, components.getInt(NeoCtx.META), row.target(), data, out, where);
        switch (id) {
            case "hbmsntm:battery_pack" -> take(data, "Charge", t -> out.addProperty("hbm:battery_charge", t.getAsLong()));
            case "hbmsntm:fluid_identifier_multi" -> identifier(ctx, data, out);
            case "hbmsntm:blowtorch", "hbmsntm:acetylene_torch" ->
                    torch(ctx, components.contains("minecraft:custom_data"), data, out, id.equals("hbmsntm:acetylene_torch"));
            case "hbmsntm:designator", "hbmsntm:designator_range" -> {
                take(data, "x", t -> out.addProperty("hbm:designator_x", t.getAsInt()));
                take(data, "z", t -> out.addProperty("hbm:designator_z", t.getAsInt()));
            }
            case "hbmsntm:detonator", "hbmsntm:detonator_deadman" -> {
                if (data.contains("x") && data.contains("y") && data.contains("z")) {
                    out.add("hbm:detonator_target", position(data.getInt("x"), data.getInt("y"), data.getInt("z")));
                    data.remove("x");
                    data.remove("y");
                    data.remove("z");
                }
            }
            case "hbmsntm:detonator_multi" -> multiDetonator(data, out);
            case "hbmsntm:blueprints" -> {
                if (data.get("pool") instanceof StringTag pool) {
                    out.addProperty("hbm:blueprint_pool", pool.getAsString());
                    data.remove("pool");
                }
            }
            case "hbmsntm:gun_debug" -> gun(data, extra);
            case "hbmsntm:no9" -> take(data, "isOn", t -> persistent(extra).putBoolean("isOn", t.getAsByte() != 0));
            case "hbmsntm:machine_fluid_tank" -> fluidTankItem(ctx, data, extra, where);
            case "hbmsntm:machine_refinery" -> refineryItem(ctx, data, extra, where);
            case "hbmsntm:machine_battery_redd" -> reddItem(data, out);
            default -> {
                if (SAT_CHIPS.contains(id)) take(data, "freq", t -> persistent(extra).putInt("freq", t.getAsInt()));
                if (KEYS.contains(id)) take(data, "pins", t -> out.addProperty("hbm:key_pins", t.getAsInt()));
            }
        }
        if (data.contains("ability") && data.contains("abilityPresets")
                && BuiltInRegistries.ITEM.get(Ids.parse(row.target())) instanceof ItemToolAbility) {
            // same layout and preset names on both sides; Continuum clamps presets its tool lacks on read
            CompoundTag config = new CompoundTag();
            config.put("ability", data.get("ability"));
            config.put("abilityPresets", data.get("abilityPresets"));
            extra.put("hbm:tool_ability", config);
            data.remove("ability");
            data.remove("abilityPresets");
        }
        CompoundTag mods = armorMods(ctx, data, where);
        if (mods != null) extra.put("hbm:armor_mods", mods.get("list"));
        if (!data.isEmpty()) {
            ctx.park("stack_data", where, id, data);
            ctx.count("stack data parked", 1);
        }
        ctx.extraComponents(extra);
    }

    /** Whether the stack's fluid number names no Continuum fluid: such a container is parked whole, not emptied. */
    static boolean unknownFluid(NeoCtx ctx, PortStack stack) {
        if (!FLUID_META.contains(stack.id()) || stack.id().equals("hbmsntm:fluid_identifier_multi") || stack.components() == null) return false;
        return ctx.fluid(stack.components().getInt(NeoCtx.META)) == null;
    }

    /** A fluid container's number as its Continuum fluid; full containers hold their whole capacity. */
    private static void fluidMeta(NeoCtx ctx, String id, int number, String target, CompoundTag data, JsonObject out, String where) {
        if (id.equals("hbmsntm:fluid_identifier_multi")) return;
        String fluid = ctx.fluid(number);
        if (fluid == null || fluid.equals("minecraft:empty")) return;
        out.addProperty("hbm:fluid", fluid);
        if (id.equals("hbmsntm:fluid_icon")) {
            take(data, "Fill", t -> out.addProperty("hbm:fluid_amount", t.getAsInt()));
            take(data, "Pressure", t -> out.addProperty("hbm:fluid_pressure", t.getAsInt()));
            return;
        }
        Item item = BuiltInRegistries.ITEM.get(Ids.parse(target));
        if (item instanceof ItemFluidTank tank) out.addProperty("hbm:fluid_amount", tank.capacity);
    }

    /**
     * The identifier's pair, by number, under 198A's keys or the older {@code Primary}/{@code Secondary}. A number with no
     * Continuum fluid stays in the data for the leftovers.
     */
    private static void identifier(NeoCtx ctx, CompoundTag data, JsonObject out) {
        String primary = null, secondary = null;
        for (String[] keys : new String[][]{{"Fluid1", "Fluid2"}, {"Primary", "Secondary"}}) {
            String first = data.contains(keys[0]) ? ctx.fluid(data.getInt(keys[0])) : null;
            String second = data.contains(keys[1]) ? ctx.fluid(data.getInt(keys[1])) : null;
            if (first != null) {
                primary = first;
                data.remove(keys[0]);
            }
            if (second != null) {
                secondary = second;
                data.remove(keys[1]);
            }
        }
        if (primary == null && secondary == null) return;
        JsonObject pair = new JsonObject();
        pair.addProperty("primary", primary == null ? "minecraft:empty" : primary);
        pair.addProperty("secondary", secondary == null ? "minecraft:empty" : secondary);
        out.add("hbm:fluid_identifier", pair);
    }

    /**
     * A torch keeps each fluid's fill under that fluid's number, or under its name, which the port reads first. The port
     * fills a torch only when it has no custom data at all; with custom data a missing key is empty, Continuum's full.
     */
    private static void torch(NeoCtx ctx, boolean hasData, CompoundTag data, JsonObject out, boolean acetylene) {
        Map<String, String> gases = acetylene
                ? Map.of("hbm:unsaturateds", "hbm:torch_unsaturateds", "hbm:oxygen", "hbm:torch_oxygen")
                : Map.of("hbm:gas", "hbm:fluid_amount");
        Map<String, String> names = acetylene ? Map.of("UNSATURATEDS", "hbm:unsaturateds", "OXYGEN", "hbm:oxygen") : Map.of("GAS", "hbm:gas");
        for (String key : List.copyOf(data.getAllKeys())) {
            int number;
            try {
                number = Integer.parseInt(key);
            } catch (NumberFormatException e) {
                // not a fluid number: a name key below, or left for the leftovers
                continue;
            }
            String fluid = ctx.fluid(number);
            String component = fluid == null ? null : gases.get(fluid);
            if (component == null) continue;
            if (!out.has(component)) out.addProperty(component, data.getInt(key));
            data.remove(key);
        }
        names.forEach((name, fluid) -> {
            if (!(data.get(name) instanceof NumericTag fill)) return;
            out.addProperty(gases.get(fluid), fill.getAsInt());
            data.remove(name);
        });
        if (hasData) gases.values().forEach(component -> {
            if (!out.has(component)) out.addProperty(component, 0);
        });
    }

    private static void multiDetonator(CompoundTag data, JsonObject out) {
        int[] xs = data.getIntArray("xValues"), ys = data.getIntArray("yValues"), zs = data.getIntArray("zValues");
        if (xs.length == 0 || xs.length != ys.length || xs.length != zs.length) return;
        JsonArray list = new JsonArray();
        for (int i = 0; i < xs.length; i++) list.add(position(xs[i], ys[i], zs[i]));
        out.add("hbm:detonator_positions", list);
        data.remove("xValues");
        data.remove("yValues");
        data.remove("zValues");
    }

    private static JsonArray position(int x, int y, int z) {
        JsonArray pos = new JsonArray();
        pos.add(x);
        pos.add(y);
        pos.add(z);
        return pos;
    }

    /** Wear, fire mode and magazine counts are a gun's lasting data; its state machine starts over. */
    private static void gun(CompoundTag data, CompoundTag extra) {
        CompoundTag kept = new CompoundTag();
        for (String key : List.copyOf(data.getAllKeys())) {
            if (key.startsWith("wear_") || key.startsWith("mode_") || key.startsWith("magcount")) {
                kept.put(key, data.get(key));
                data.remove(key);
            }
        }
        if (!kept.isEmpty()) extra.put("hbm:gun_data", kept);
    }

    /** The fluid tank item carries its tank as Continuum's tank block entity writes it into custom data. */
    private static void fluidTankItem(NeoCtx ctx, CompoundTag data, CompoundTag extra, String where) {
        CompoundTag persistent = data.getCompound("persistent");
        if (persistent.isEmpty()) return;
        data.remove("persistent");
        CompoundTag carried = new CompoundTag();
        if (!NeoBlockEntities.carriedTank(ctx, persistent, "Tank", carried, "tank", where + " hbmsntm:machine_fluid_tank persistent")) {
            CompoundTag rest = persistent.copy();
            for (String suffix : List.of("", "_max", "_type", "_p")) rest.remove("Tank" + suffix);
            ctx.park("stack_data", where, "hbmsntm:machine_fluid_tank persistent", rest);
            return;
        }
        carried.putShort("mode", persistent.getShort("Mode"));
        carried.putBoolean("exploded", persistent.getBoolean("HasExploded"));
        carried.putBoolean("onFire", persistent.getBoolean("OnFire"));
        extra.put("minecraft:custom_data", carried);
    }

    private static void refineryItem(NeoCtx ctx, CompoundTag data, CompoundTag extra, String where) {
        CompoundTag persistent = data.getCompound("persistent");
        if (persistent.isEmpty()) return;
        data.remove("persistent");
        CompoundTag carried = new CompoundTag();
        String[] tanks = {"input", "heavy", "naphtha", "light", "petroleum"};
        for (int i = 0; i < tanks.length; i++) NeoBlockEntities.carriedTank(ctx, persistent, tanks[i], carried, "tank" + i, where + " hbmsntm:machine_refinery persistent");
        carried.putBoolean("exploded", persistent.getBoolean("hasExploded"));
        carried.putBoolean("onFire", persistent.getBoolean("onFire"));
        CompoundTag rest = persistent.copy();
        for (String tank : tanks) for (String suffix : List.of("", "_max", "_type", "_p")) rest.remove(tank + suffix);
        for (String key : List.of("hasExploded", "onFire")) rest.remove(key);
        // the switch, output timer, sulfur and charge a refinery item carries are dropped at their defaults
        for (String key : List.copyOf(rest.getAllKeys())) if (rest.get(key) instanceof NumericTag n && n.getAsDouble() == 0) rest.remove(key);
        if (!rest.isEmpty()) ctx.park("stack_data", where, "hbmsntm:machine_refinery persistent", rest);
        extra.put("minecraft:custom_data", carried);
    }

    private static void reddItem(CompoundTag data, JsonObject out) {
        CompoundTag persistent = data.getCompound("persistent");
        if (persistent.isEmpty()) return;
        data.remove("persistent");
        byte[] power = persistent.getByteArray("Power");
        if (power.length > 0) out.addProperty("hbm:battery_redd_power", new BigInteger(power).max(BigInteger.ZERO).toString());
        out.addProperty("hbm:battery_redd_muffled", persistent.getBoolean("Muffled"));
    }

    /**
     * {@code ntm_armor_mods.mod_slot_N} as Continuum's slotted {@code hbm:armor_mods} list, each module converted;
     * null when the stack has none.
     */
    static CompoundTag armorMods(NeoCtx ctx, CompoundTag data, String where) {
        if (!data.contains("ntm_armor_mods", Tag.TAG_COMPOUND)) return null;
        CompoundTag mods = data.getCompound("ntm_armor_mods");
        data.remove("ntm_armor_mods");
        ListTag list = new ListTag();
        for (String key : mods.getAllKeys()) {
            if (!key.startsWith("mod_slot_") || !(mods.get(key) instanceof CompoundTag saved)) {
                ctx.park("stack_data", where, "ntm_armor_mods " + key, mods.get(key));
                continue;
            }
            int slot;
            try {
                slot = Integer.parseInt(key.substring("mod_slot_".length()));
            } catch (NumberFormatException e) {
                // a slot name that is no number cannot be placed
                ctx.park("stack_data", where, "ntm_armor_mods " + key, saved);
                continue;
            }
            CompoundTag stack = ctx.stack(saved, where + " armor mod " + slot);
            if (stack == null) continue;
            stack.remove("Slot");
            CompoundTag entry = new CompoundTag();
            entry.putInt("slot", slot);
            entry.put("item", stack);
            list.add(entry);
        }
        CompoundTag out = new CompoundTag();
        out.put("list", list);
        return out;
    }

    /** Armor mods on a stack that is not the port's (any armor may carry them): converted in place. */
    static void armorModsOn(NeoCtx ctx, CompoundTag components, String where) {
        if (!components.contains("minecraft:custom_data", Tag.TAG_COMPOUND)) return;
        CompoundTag data = components.getCompound("minecraft:custom_data");
        CompoundTag mods = armorMods(ctx, data, where);
        if (mods == null) return;
        components.put("hbm:armor_mods", mods.get("list"));
        if (data.isEmpty()) components.remove("minecraft:custom_data");
        ctx.count("armor mods converted", 1);
    }

    private static CompoundTag persistent(CompoundTag extra) {
        if (!extra.contains("hbm:persistent_data")) extra.put("hbm:persistent_data", new CompoundTag());
        return extra.getCompound("hbm:persistent_data");
    }

    private interface Taker {
        void accept(NumericTag value);
    }

    /** Hands a numeric value to {@code taker} and removes it; any other kind of value stays for the leftovers. */
    private static void take(CompoundTag data, String key, Taker taker) {
        if (!(data.get(key) instanceof NumericTag value)) return;
        taker.accept(value);
        data.remove(key);
    }
}
