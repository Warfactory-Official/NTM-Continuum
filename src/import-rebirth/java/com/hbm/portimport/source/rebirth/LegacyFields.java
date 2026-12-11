package com.hbm.portimport.source.rebirth;

import com.hbm.api.energymk2.IEnergyHandlerMK2.ConnectionPriority;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.material.NTMMaterial;
import com.hbm.inventory.recipes.AmmoPressRecipes;
import com.hbm.inventory.recipes.MixerRecipes;
import com.hbm.items.machine.ItemPWRFuel.EnumPWRFuel;
import com.hbm.items.weapon.ItemAmmoHIMARS.HIMARSRocketType;
import com.hbm.items.weapon.ItemCustomMissilePart.PartSize;
import com.hbm.items.weapon.ItemMissileStandard.MissileFormFactor;
import com.hbm.lib.ForgeDirection;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.tileentity.machine.rbmk.BlockEntityRBMKConsole.ScreenType;
import com.hbm.tileentity.machine.pile.TileEntityPileCore.PileOrientation;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;

/**
 * Rebirth fields saved as 1.7's numbers (enum ordinals, material ids, recipe indices, legacy dimensions) that Continuum
 * saves by name. A number with no name is parked; -1, Rebirth's "none", is dropped like Continuum's absent key.
 */
final class LegacyFields {
    private static final Map<String, String> DIMENSIONS = Map.of("0", "minecraft:overworld", "-1", "minecraft:the_nether", "1", "minecraft:the_end");
    /** 1.7's HIMARS rocket numbering, which Rebirth keeps; Continuum's enum lists the same rockets in another order. */
    private static final String[] HIMARS = {"SMALL", "LARGE", "SMALL_HE", "SMALL_WP", "SMALL_TB", "LARGE_TB", "SMALL_MINI_NUKE", "SMALL_LAVA"};

    private LegacyFields() {}

    static void convert(CompoundTag out, CompoundTag shape, long power, String type, TableCtx ctx, String where, String port) {
        // a priority Continuum saves by name; "p" is also a power or position key elsewhere
        for (String key : List.of("priority", "p"))
            if (shape.get(key) instanceof StringTag) name(out, key, ConnectionPriority.values(), ctx, where, port);
        name(out, "padSize", PartSize.values(), ctx, where, port);
        name(out, "formFactor", MissileFormFactor.values(), ctx, where, port);
        name(out, "orientation", PileOrientation.values(), ctx, where, port);
        name(out, "typeLoaded", EnumPWRFuel.values(), ctx, where, port);
        if (type.equals("hbm:turret_himars")) himars(out, ctx, "block_entity_field", where, port);
        if (type.equals("hbm:rbmk_console")) for (int i = 0; i < 6; i++) name(out, "t" + i, ScreenType.values(), ctx, where, port);
        if (out.get("flow") instanceof NumericTag flow) out.putString("flow", ForgeDirection.getOrientation(flow.getAsInt()).name());
        if (out.get("filter") instanceof NumericTag filter) {
            NTMMaterial mat = RebirthSource.material(filter.getAsInt());
            out.remove("filter");
            if (mat != null) out.putString("filter", mat.name);
            else if (filter.getAsInt() >= 0) ctx.park("material", where + " filter", Integer.toString(filter.getAsInt()), filter.copy());
        }
        for (String key : List.of("insertionDir", "ejectionDir"))
            if (out.get(key) instanceof NumericTag dir && dir.getAsInt() < 0) out.putByte(key, (byte) 6);
        if (out.get("activatedBlocks") instanceof ListTag cells) {
            int[] packed = new int[cells.size() * 3];
            for (int i = 0; i < cells.size(); i++) {
                CompoundTag cell = cells.getCompound(i);
                packed[i * 3] = cell.getInt("x");
                packed[i * 3 + 1] = cell.getInt("y");
                packed[i * 3 + 2] = cell.getInt("z");
            }
            out.put("activatedBlocks", new IntArrayTag(packed));
        }
        // the REDD's charge is a big integer: Rebirth saves its bytes, Continuum its decimal digits
        if (type.equals("hbm:machine_battery_redd")) {
            if (out.get("power") instanceof ByteArrayTag bytes)
                out.putString("power", bytes.getAsByteArray().length == 0 ? "0" : new BigInteger(bytes.getAsByteArray()).toString());
            else if (power > 0) out.putString("power", Long.toString(power));
        }
        if (type.equals("hbm:machine_teleporter")) teleporter(out, ctx, where, port);
        if (type.equals("hbm:machine_ammo_press") && out.get("recipe") instanceof NumericTag recipe) {
            int i = ammoPressRow(recipe.getAsInt());
            out.remove("recipe");
            if (i >= 0 && i < AmmoPressRecipes.recipes.size()) out.putString("recipe", AmmoPressRecipes.recipes.get(i).id);
            else if (recipe.getAsInt() >= 0) ctx.park("block_entity_field", where + " recipe", port, recipe.copy());
        }
        if (type.equals("hbm:machine_mixer") && out.get("recipe") instanceof NumericTag recipe) mixer(out, recipe.getAsInt(), ctx, where, port);
    }

    /**
     * Rebirth's ammo press row (its 89 recipes by {@code source_order}) as 1.7's: 1.7 has G12_ANTHRAX after Rebirth's
     * 49 and ROCKET_MICRO after its 70, which Rebirth lacks. -1 past Rebirth's rows.
     */
    static int ammoPressRow(int rebirth) {
        if (rebirth < 0 || rebirth > 88) return -1;
        return rebirth < 50 ? rebirth : rebirth <= 70 ? rebirth + 1 : rebirth + 2;
    }

    /** A HIMARS rocket type, on the turret or in flight, by 1.7's number. */
    static void himars(CompoundTag out, TableCtx ctx, String kind, String where, String port) {
        if (!(out.get("type") instanceof NumericTag n)) return;
        int i = n.getAsInt();
        out.remove("type");
        if (i >= 0 && i < HIMARS.length) out.putString("type", HIMARSRocketType.valueOf(HIMARS[i]).name());
        else if (i >= 0) ctx.park(kind, where + " type", port, n.copy());
    }

    private static void name(CompoundTag out, String key, Enum<?>[] values, TableCtx ctx, String where, String port) {
        name(out, key, key, values, ctx, "block_entity_field", where, port);
    }

    /** 1.7's ordinal under {@code from} as Continuum's enum name under {@code to}; one past the enum is parked as {@code kind}. */
    static void name(CompoundTag out, String from, String to, Enum<?>[] values, TableCtx ctx, String kind, String where, String port) {
        if (!(out.get(from) instanceof NumericTag n)) return;
        int i = n.getAsInt();
        out.remove(from);
        if (i >= 0 && i < values.length) out.putString(to, values[i].name());
        else if (i >= 0) ctx.park(kind, where + " " + from, port, n.copy());
    }

    /** {@code x1/y1/z1/dim}, y1 -1 when unlinked; Continuum saves the link as one {@code target} position. */
    private static void teleporter(CompoundTag out, TableCtx ctx, String where, String port) {
        if (!(out.get("dim") instanceof NumericTag dim)) return;
        CompoundTag old = new CompoundTag();
        for (String key : List.of("x1", "y1", "z1", "dim")) {
            if (!out.contains(key)) continue;
            old.put(key, out.get(key));
            out.remove(key);
        }
        if (old.getInt("y1") == -1) return;
        String name = DIMENSIONS.get(Integer.toString(dim.getAsInt()));
        if (name == null) {
            ctx.park("block_entity_field", where + " target", port, old);
            return;
        }
        CompoundTag target = new CompoundTag();
        target.putString("dimension", name);
        target.putIntArray("pos", new int[] {old.getInt("x1"), old.getInt("y1"), old.getInt("z1")});
        out.put("target", target);
    }

    /** 1.7's index into the recipes for the output tank's fluid, wrapped as 1.7 wraps it. */
    private static void mixer(CompoundTag out, int index, TableCtx ctx, String where, String port) {
        out.remove("recipe");
        FluidType fluid = Fluids.byRegistryNameExact(out.getString("2_type"));
        MixerRecipes.MixerRecipe[] recipes = fluid == null ? null : MixerRecipes.getOutput(fluid);
        if (recipes != null && recipes.length > 0 && index >= 0) out.putString("recipe", recipes[index % recipes.length].name);
        else if (fluid != null && fluid != Fluids.NONE) ctx.park("block_entity_field", where + " recipe", port, IntTag.valueOf(index));
    }
}
