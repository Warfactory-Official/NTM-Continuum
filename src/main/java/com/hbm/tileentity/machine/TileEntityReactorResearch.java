package com.hbm.tileentity.machine;

import com.hbm.interfaces.IControlReceiver;
import com.hbm.tileentity.ModNuclearMiscBlockEntities;
import com.hbm.tileentity.TileEntityMachineBase;
import dev.golem.core.data.DataIn;
import dev.golem.core.data.DataOut;
import dev.golem.core.data.Tags;
import dev.golem.core.fluid.WorldFluids;
import dev.golem.core.hook.Hook;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The retired research reactor: 1.7 keeps its twelve slots, saved state and computer component but no fuel, screen
 * or reaction, so its rods never move and its flux stays 0. The component is {@code ResearchReactorPeripheral}.
 */
public class TileEntityReactorResearch extends TileEntityMachineBase implements IControlReceiver, WorldlyContainer {

    /** 1.7 {@code lastLevel} / {@code level}; renamed because {@code level} is the BlockEntity world field. */
    public double lastRodLevel;
    public double rodLevel;
    public double speed = 0.04;
    public double targetLevel;

    public int heat;
    public byte water;
    public final int maxHeat = 50000;
    public int[] slotFlux = new int[12];
    public int totalFlux = 0;

    protected static final int[] slot_io = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11};

    /** A server tick in which the reactor radiates (rods in, core hot, a side open), with its dose. */
    @FunctionalInterface
    public interface Radiating {
        void radiating(Level level, BlockPos pos, TileEntityReactorResearch reactor, float rad);
    }

    /** Never called: the reactor no longer reacts. Kept so addons that register a listener still link. */
    public static final Hook<Radiating> RADIATING = Hook.notifying();

    public TileEntityReactorResearch(BlockPos pos, BlockState state) {
        super(ModNuclearMiscBlockEntities.REACTOR_RESEARCH.get(), pos, state, 12);
    }

    @Override
    public String getDefaultName() {
        return "container.reactorResearch";
    }

    @Override public int[] getAccessibleSlotsFromSide(int side) { return slot_io; }
    @Override public int[] getSlotsForFace(Direction side) { return slot_io; }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) { return false; }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) { return false; }

    public static void clientTick(Level level, BlockPos pos, BlockState state, TileEntityReactorResearch te) {
        te.lastRodLevel = te.rodLevel;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, TileEntityReactorResearch te) {
        te.networkPackNT();
    }

    protected boolean isWater(BlockPos pos) {
        return WorldFluids.isWater(level.getFluidState(pos));
    }

    public byte getWater() {
        byte water = 0;
        int x = worldPosition.getX(), y = worldPosition.getY(), z = worldPosition.getZ();

        // 1.7: the block just above the column top / just below the base, then three high on each side
        if (isWater(new BlockPos(x, y + 3, z))) water++;
        if (isWater(new BlockPos(x, y - 1, z))) water++;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            for (int i = 0; i < 3; i++) {
                if (isWater(new BlockPos(x + dir.getStepX(), y + i, z + dir.getStepZ()))) water++;
            }
        }
        return water;
    }

    //Control Rods
    @Override
    public boolean hasPermission(Player player) {
        return player.distanceToSqr(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ()) < 20D * 20D;
    }

    @Override
    public void receiveControl(CompoundTag data) {
        if (data.contains("level")) this.setTarget(Tags.getDoubleOr(data, "level", 0D));
        this.setChanged();
    }

    public void setTarget(double target) {
        this.targetLevel = target;
    }

    public int[] getDisplayData() {
        int[] data = new int[2];
        data[0] = this.totalFlux;
        data[1] = (int) Math.round((this.heat) * 0.00002 * 980 + 20);
        return data;
    }

    @Override
    public void serialize(RegistryFriendlyByteBuf buf) {
        super.serialize(buf);
        buf.writeInt(heat);
        buf.writeByte(water);
        buf.writeDouble(rodLevel);
        buf.writeDouble(targetLevel);
        buf.writeVarIntArray(slotFlux);
        buf.writeInt(totalFlux);
    }

    @Override
    public void deserialize(RegistryFriendlyByteBuf buf) {
        super.deserialize(buf);
        heat = buf.readInt();
        water = buf.readByte();
        rodLevel = buf.readDouble();
        targetLevel = buf.readDouble();
        slotFlux = buf.readVarIntArray();
        totalFlux = buf.readInt();
    }

    @Override
    protected void saveData(DataOut output) {
        super.saveData(output);
        output.putInt("heat", heat);
        output.putByte("water", water);
        output.putDouble("level", rodLevel);
        output.putDouble("targetLevel", targetLevel);
    }

    @Override
    protected void loadData(DataIn input) {
        super.loadData(input);
        heat = input.getIntOr("heat", 0);
        water = input.getByteOr("water", (byte) 0);
        rodLevel = input.getDoubleOr("level", 0D);
        targetLevel = input.getDoubleOr("targetLevel", 0D);
    }
}
