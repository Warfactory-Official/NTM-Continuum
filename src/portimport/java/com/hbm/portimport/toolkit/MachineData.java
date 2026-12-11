package com.hbm.portimport.toolkit;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

/** Machine values both eras of port save alike: HE energy and fluid tanks, written as Continuum's machines read them. */
public final class MachineData {
    /** A tank read from a port: fill and capacity in mB, and Continuum's fluid name ({@code hbm:none} when empty). */
    public record Tank(String fluid, int fill, int max) {}

    private MachineData() {}

    /** The first of {@code keys} holding a number, as HE; 0 when none does. */
    public static long energy(CompoundTag tag, String... keys) {
        for (String key : keys) if (tag.get(key) instanceof NumericTag number) return number.getAsLong();
        return 0;
    }

    /**
     * A tank saved with 1.7's keys ({@code key} fill, {@code key_max}, {@code key_type}); the type is a name or a number
     * the port's {@link FluidTable} resolves. Null when the tag has no such tank or its fluid has no Continuum name.
     */
    public static @Nullable Tank tank17(CompoundTag tag, String key, FluidTable fluids, String version) {
        if (!tag.contains(key)) return null;
        Tag type = tag.get(key + "_type");
        String fluid = type instanceof NumericTag number ? fluids.byId(version, number.getAsInt())
                : type == null ? null : fluids.byName(type.getAsString());
        if (fluid == null) return null;
        return new Tank(fluid, tag.getInt(key), tag.getInt(key + "_max"));
    }

    /** Writes a tank under {@code key} as Continuum's {@code FluidTankNTM} reads it; false when the fluid is not here. */
    public static boolean putTank(CompoundTag be, String key, Tank tank) {
        FluidType type = Fluids.byRegistryName(tank.fluid());
        if (type == null) return false;
        be.putInt(key, tank.fill());
        be.putInt(key + "_max", tank.max());
        Fluids.write(be, key + "_type", type);
        be.putShort(key + "_p", (short) 0);
        return true;
    }
}
