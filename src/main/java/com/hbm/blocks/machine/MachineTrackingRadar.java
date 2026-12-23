package com.hbm.blocks.machine;

import com.hbm.api.energymk2.IEnergyConnectorBlock;
import com.hbm.blocks.multiblock.BlockMultiblockMachine;
import com.hbm.capability.ICapabilityBlock;
import com.hbm.capability.MachineCaps;
import com.hbm.lib.ForgeDirection;
import com.hbm.tileentity.machine.TileEntityMachineTrackingRadar;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 1.7 {@code MachineTrackingRadar}: 3x3 and ten tall (dims {@code {9,0,1,1,1,1}}, offset 1), power at the four corners. */
public class MachineTrackingRadar extends BlockMultiblockMachine implements IEnergyConnectorBlock, ICapabilityBlock {

    public MachineTrackingRadar(Properties properties) {
        super(properties);
    }

    @Override
    protected BlockEntity createCoreBlockEntity(BlockPos pos, BlockState state) {
        return new TileEntityMachineTrackingRadar(pos, state);
    }

    @Override public int[] getDimensions() { return new int[] {9, 0, 1, 1, 1, 1}; }
    @Override public int getOffset() { return 1; }

    /** The four base corners are the power ports. */
    @Override
    protected void visitCells(BlockPos core, Direction facing, CellVisitor visitor) {
        super.visitCells(core, facing, visitor);
        for (int i = -1; i <= 1; i += 2) {
            for (int j = -1; j <= 1; j += 2) {
                visitor.cell(core.offset(i, 0, j), outwardMask(i, j, 1));
            }
        }
    }

    @Override
    protected void visitPassiveCells(BlockPos core, Direction facing, PassiveCellVisitor visitor) {
        for (int i = -1; i <= 1; i += 2) {
            for (int j = -1; j <= 1; j += 2) {
                visitor.passiveCell(core.offset(i, 0, j), MASK_ALL, PASSIVE_POWER_IN);
            }
        }
    }

    @Override
    public int[][] getAllPorts(ForgeDirection dir) {
        return rotatePorts(new int[][] {
                {1, 0, 1, ForgeDirection.EAST.ordinal()},
                {1, 0, 1, ForgeDirection.SOUTH.ordinal()},
                {1, 0, -1, ForgeDirection.EAST.ordinal()},
                {1, 0, -1, ForgeDirection.NORTH.ordinal()},
                {-1, 0, 1, ForgeDirection.WEST.ordinal()},
                {-1, 0, 1, ForgeDirection.SOUTH.ordinal()},
                {-1, 0, -1, ForgeDirection.WEST.ordinal()},
                {-1, 0, -1, ForgeDirection.NORTH.ordinal()},
        }, dir);
    }

    protected static final MachineCaps CAPS = MachineCaps.blockKeyed().powerIn()
            .faces(BlockEntity.class, (be, side) -> side != Direction.DOWN);

    @Override
    public MachineCaps caps() { return CAPS; }
}
