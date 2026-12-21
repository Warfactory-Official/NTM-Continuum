package com.hbm.blocks.machine;

import com.hbm.lib.ForgeDirection;
import com.hbm.api.energymk2.IEnergyConnectorBlock;
import com.hbm.api.fluidmk2.IFluidConnectorBlockMK2;
import com.hbm.blocks.multiblock.BlockMultiblockMachine;
import com.hbm.blocks.multiblock.MultiblockHandlerXR;
import com.hbm.tileentity.ModBlockEntities;
import com.hbm.tileentity.machine.oil.TileEntityMachinePumpjack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Pumpjack block, 1:1 port of the 1.12.2 {@code MachinePumpjack}: dims {@code {3,0,0,0,0,6}} (4 tall,
 * 7 long single-row footprint behind the core) plus the two 2-wide ground strips and the 4 "extra"
 * corner ports around the well head (1.12.2 checkRequirement/fillSpace, ported unchanged). The old meta&ge;6 proxy
 * cells map to the extras.
 */
public class MachinePumpjack extends BlockMultiblockMachine implements IEnergyConnectorBlock, IFluidConnectorBlockMK2 {

    public MachinePumpjack(Properties properties) {
        super(properties);
    }

    @Override
    protected BlockEntity createCoreBlockEntity(BlockPos pos, BlockState state) {
        return new TileEntityMachinePumpjack(pos, state);
    }

    @Override
    public int[] getDimensions() {
        return new int[]{3, 0, 0, 0, 0, 6};
    }

    @Override
    public int getOffset() {
        return 0;
    }

    protected static final int[] RAIL_NEAR = {0, 0, -1, 1, 1, 1};
    protected static final int[] RAIL_FAR = {0, 0, 1, -1, 2, 2};

    @Override
    protected boolean checkRequirement(Level level, BlockPos core, Direction facing, BlockPos clicked) {
        return super.checkRequirement(level, core, facing, clicked)
                && MultiblockHandlerXR.checkSpace(level, core, new int[]{0, 0, -1, 1, -2, 4}, clicked, facing)
                && MultiblockHandlerXR.checkSpace(level, core, new int[]{0, 0, 1, -1, -1, 5}, clicked, facing);
    }

    /**
     * The two rails around the well head, and its four corners. 1.7 derives the ports with a formula that
     * only lands all four for a north/south pump; the corners are read off the cells instead, so every
     * facing has all four.
     */
    @Override
    protected void visitCells(BlockPos core, Direction facing, CellVisitor visitor) {
        super.visitCells(core, facing, visitor);

        BlockPos head = wellHead(core, facing);
        MultiblockHandlerXR.visitBox(head, RAIL_NEAR, facing, visitor);
        MultiblockHandlerXR.visitBox(head, RAIL_FAR, facing, visitor);

        visitor.cell(head.offset(1, 0, 1), MASK_SOUTH);
        visitor.cell(head.offset(1, 0, -1), MASK_NORTH);
        visitor.cell(head.offset(-1, 0, 1), MASK_SOUTH);
        visitor.cell(head.offset(-1, 0, -1), MASK_NORTH);
    }

    @Override
    protected void visitPassiveCells(BlockPos core, Direction facing, PassiveCellVisitor visitor) {
        BlockPos head = wellHead(core, facing);
        int domains = PASSIVE_POWER_IN | PASSIVE_FLUID_IN;
        visitor.passiveCell(head.offset(1, 0, 1), MASK_ALL, domains);
        visitor.passiveCell(head.offset(1, 0, -1), MASK_ALL, domains);
        visitor.passiveCell(head.offset(-1, 0, 1), MASK_ALL, domains);
        visitor.passiveCell(head.offset(-1, 0, -1), MASK_ALL, domains);
    }

    protected static BlockPos wellHead(BlockPos core, Direction facing) {
        Direction rot = facing.getCounterClockWise();
        return core.offset(rot.getStepX() * 3, 0, rot.getStepZ() * 3);
    }

    /** 1.7 {@code MachinePumpjack.getAllDimensions}, read only by the placement highlight. */
    @Override
    public int[][] getAllDimensions() {
        return new int[][] {
            new int[] {3, 0, 0, 0, 0, 6},
            new int[] {0, 0, -1, 1, -2, 4},
            new int[] {0, 0, 1, -1, -1, 5},
            new int[] {0, 0, -1, 1, 1, 1, 0, 0, -3},
            new int[] {0, 0, 1, -1, 2, 2, 0, 0, -3},
        };
    }

    @Override
    public int[][] getAllPorts(ForgeDirection dir) {
        return rotatePorts(new int[][] {
                {-2, 0, 1, ForgeDirection.SOUTH.ordinal()},
                {-4, 0, 1, ForgeDirection.SOUTH.ordinal()},
                {-2, 0, -1, ForgeDirection.NORTH.ordinal()},
                {-4, 0, -1, ForgeDirection.NORTH.ordinal()},
        }, dir);
    }
    @Override
    protected boolean carriesData() {
        return true;
    }
}
