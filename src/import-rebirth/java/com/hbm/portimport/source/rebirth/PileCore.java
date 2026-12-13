package com.hbm.portimport.source.rebirth;

import com.hbm.lib.ForgeDirection;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.tileentity.machine.pile.TileEntityPileCore.PileChannelType;
import com.hbm.tileentity.machine.pile.TileEntityPileCore.PileOrientation;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * Rebirth's Mk2 pile core: {@code orientation} is the facing's 3D value, not 1.7's {@code PileOrientation}, and its
 * {@code fuel}/{@code vent}/{@code control} channels (mouth, direction, rods by slot) are Continuum's
 * {@code fuelChannels}/{@code ventChannels}/{@code controlChannels}.
 */
final class PileCore {
    static final Set<String> KEYS = Set.of("orientation", "fuel", "vent", "control");
    private static final String[][] CHANNELS = {{"fuel", "fuelChannels", "FUEL"}, {"vent", "ventChannels", "VENTILATION"}, {"control", "controlChannels", "CONTROL"}};

    private PileCore() {}

    static void convert(CompoundTag port, CompoundTag out, TableCtx ctx, String where) {
        String id = port.getString("id");
        Direction facing = Direction.from3DDataValue(port.getInt("orientation"));
        // Rebirth loads a vertical facing as north
        if (!facing.getAxis().isHorizontal()) facing = Direction.NORTH;
        PileOrientation orientation = PileOrientation.getOrientation(ForgeDirection.getOrientation(facing));
        out.putString("orientation", orientation.name());
        // Rebirth keeps the width and the left side; Continuum also saves the right
        if (!out.contains("right") && out.contains("width")) out.putInt("right", out.getInt("width") - out.getInt("left") - 1);
        for (String[] kind : CHANNELS) {
            ListTag channels = new ListTag();
            for (Tag t : port.getList(kind[0], Tag.TAG_COMPOUND)) {
                CompoundTag from = (CompoundTag) t;
                ForgeDirection dir = ForgeDirection.getOrientation(from.getByte("direction"));
                if (dir == ForgeDirection.UNKNOWN || PileChannelType.getChannelType(dir, orientation) != PileChannelType.valueOf(kind[2])) {
                    ctx.park("block_entity_field", where + " " + kind[0], id, from.copy());
                    continue;
                }
                BlockPos entry = BlockPos.of(from.getLong("entry"));
                CompoundTag channel = new CompoundTag();
                channel.putInt("x", entry.getX());
                channel.putInt("y", entry.getY());
                channel.putInt("z", entry.getZ());
                channel.putString("dir", dir.name());
                switch (kind[2]) {
                    case "FUEL" -> {
                        channel.put("rods", rods(from.getList("items", Tag.TAG_COMPOUND), ctx, where + " " + kind[0]));
                        channel.putDouble("heat", from.getDouble("heat"));
                        channel.putDouble("neutrons", from.getDouble("incoming"));
                    }
                    case "VENTILATION" -> channel.putInt("air", from.getInt("air"));
                    default -> channel.putDouble("control", from.contains("control") ? from.getDouble("control") : 1D);
                }
                channels.add(channel);
            }
            out.put(kind[1], channels);
        }
    }

    private static ListTag rods(ListTag items, TableCtx ctx, String where) {
        ListTag rods = new ListTag();
        for (Tag t : items) {
            CompoundTag saved = ((CompoundTag) t).copy();
            int slot = saved.getByte("slot");
            saved.remove("slot");
            CompoundTag stack = ctx.stack(saved, where + " slot " + slot);
            if (stack == null) continue;
            CompoundTag rod = new CompoundTag();
            rod.putInt("slot", slot);
            rod.put("item", stack);
            rods.add(rod);
        }
        return rods;
    }

    static boolean is(String portId) {
        return portId.equals(RebirthSource.MOD + ":mk2_pile_core");
    }
}
