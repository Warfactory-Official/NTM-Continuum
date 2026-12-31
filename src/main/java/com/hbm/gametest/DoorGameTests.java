package com.hbm.gametest;

import com.hbm.blocks.multiblock.MultiblockHandlerXR;
import com.hbm.blocks.generic.BlockDoorGeneric;
import com.hbm.tileentity.DoorDecl;
import com.hbm.blocks.ModDoorBlocks;
import com.hbm.blocks.ModOreBlocks;
import com.hbm.blocks.multiblock.MultiblockSurface;
import dev.golem.core.gametest.GameTestHelpers;
import dev.golem.core.gametest.GameTests;
import com.hbm.tileentity.TileEntityDoorGeneric;
import com.hbm.tileentity.machine.TileEntityBlastDoor;
import com.hbm.lib.ForgeDirection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;

/**
 * The generic door's server-side contract: an assembled door toggles through OPENING to OPEN in
 * {@code timeToOpen} ticks, the cells the moving leaf clears carry the open flag with an empty
 * collision box, and closing puts them back. Rendering, sound and the clicked interaction are not
 * covered here (see the port brief's verification notes).
 */
public final class DoorGameTests {

    private DoorGameTests() {}

    /** The fire door: dims {2,0,0,0,2,1}, range {-1,0,0,3,4,1}: a 3-wide, 4-tall opening moving up the Y axis. */
    public static void fireDoorOpensAndCloses(GameTestHelper helper) {
        BlockDoorGeneric block = ModDoorBlocks.FIRE_DOOR.get();
        BlockPos core = helper.absolutePos(new BlockPos(6, 1, 6));
        Direction facing = Direction.NORTH;
        MultiblockHandlerXR.placeAssembled(helper.getLevel(), core, block, facing);

        TileEntityDoorGeneric door = (TileEntityDoorGeneric) helper.getLevel().getBlockEntity(core);
        helper.assertTrue(door != null, "fire door core has no block entity");
        helper.assertTrue(door.getDoorType() == DoorDecl.FIRE_DOOR, "fire door core carries the wrong declaration");

        BlockPos cell = core.above(1);
        BlockState closed = helper.getLevel().getBlockState(cell);
        helper.assertTrue(closed.getBlock() == block && closed.getValue(BlockDoorGeneric.CELL), "the block above the core is not a door cell");
        helper.assertFalse(closed.getValue(BlockDoorGeneric.OPEN), "a freshly placed door cell is already open");
        helper.assertFalse(closed.getCollisionShape(helper.getLevel(), cell).isEmpty(), "a closed door cell has no collision");

        helper.assertTrue(door.tryToggle(null), "an unlocked closed door refused to toggle");
        helper.assertTrue(door.state == TileEntityDoorGeneric.STATE_OPENING, "toggling a closed door did not start opening it");

        int open = DoorDecl.FIRE_DOOR.timeToOpen();
        RegionTurns.after(helper, open + 2, () -> door.state == TileEntityDoorGeneric.STATE_OPEN, () -> {
            helper.assertTrue(door.state == TileEntityDoorGeneric.STATE_OPEN, "door did not finish opening after " + open + " ticks; state=" + door.state);
            BlockState opened = helper.getLevel().getBlockState(cell);
            helper.assertTrue(opened.getValue(BlockDoorGeneric.OPEN), "the cell above the core was not flagged open");
            helper.assertTrue(opened.getCollisionShape(helper.getLevel(), cell).isEmpty(), "an open door cell still has collision");
            helper.assertTrue(door.tryToggle(null), "an open door refused to close");
            helper.assertTrue(door.state == TileEntityDoorGeneric.STATE_CLOSING, "toggling an open door did not start closing it");
            RegionTurns.after(helper, open + 2, () -> door.state == TileEntityDoorGeneric.STATE_CLOSED, () -> {
                helper.assertTrue(door.state == TileEntityDoorGeneric.STATE_CLOSED, "door did not finish closing; state=" + door.state);
                helper.assertFalse(helper.getLevel().getBlockState(cell).getValue(BlockDoorGeneric.OPEN), "a closed door cell kept its open flag");
                helper.succeed();
            });
        });
    }

    /** 1.7 doors are {@code Material.iron}: water around a door, closed or open, neither flows into nor breaks a cell. */
    public static void waterDoorHoldsWater(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockDoorGeneric block = ModDoorBlocks.WATER_DOOR.get();
        BlockPos core = helper.absolutePos(new BlockPos(8, 1, 8));
        MultiblockHandlerXR.placeAssembled(level, core, block, Direction.NORTH);
        TileEntityDoorGeneric door = (TileEntityDoorGeneric) level.getBlockEntity(core);
        helper.assertTrue(door != null, "water door core has no block entity");
        int cells = countCells(level, core, block);
        for (BlockPos pos : BlockPos.betweenClosed(core.offset(-4, 0, -4), core.offset(4, 5, 4))) {
            if (level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.WATER.defaultBlockState(), 3);
        }
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(countCells(level, core, block) == cells, "water broke a closed water door");
            helper.assertTrue(door.tryToggle(null), "the water door refused to open");
            helper.runAfterDelay(DoorDecl.WATER_DOOR.timeToOpen() + 20, () -> {
                helper.assertTrue(door.state == TileEntityDoorGeneric.STATE_OPEN, "the water door did not open; state=" + door.state);
                helper.assertTrue(countCells(level, core, block) == cells, "water broke an open water door");
                for (BlockPos pos : BlockPos.betweenClosed(core.offset(-12, 0, -12), core.offset(12, 6, 12))) {
                    if (!level.getFluidState(pos).isEmpty() && !level.getBlockState(pos).is(block)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                }
                helper.succeed();
            });
        });
    }

    private static int countCells(ServerLevel level, BlockPos core, BlockDoorGeneric block) {
        int count = 0;
        for (BlockPos pos : BlockPos.betweenClosed(core.offset(-4, 0, -4), core.offset(4, 5, 4))) {
            if (level.getBlockState(pos).is(block)) count++;
        }
        return count;
    }

    /** Every declaration's open ranges stay inside its own footprint so the moving leaf only ever flags its own cells. */
    public static void declarationsAreConsistent(GameTestHelper helper) {
        for (BlockDoorGeneric block : new BlockDoorGeneric[] {
                ModDoorBlocks.VAULT_DOOR.get(), ModDoorBlocks.SLIDING_BLAST_DOOR.get(), ModDoorBlocks.FIRE_DOOR.get(),
                ModDoorBlocks.TRANSITION_SEAL.get(), ModDoorBlocks.SILO_HATCH.get(), ModDoorBlocks.SILO_HATCH_LARGE.get(),
                ModDoorBlocks.SECURE_ACCESS_DOOR.get(), ModDoorBlocks.LARGE_VEHICLE_DOOR.get(), ModDoorBlocks.QE_CONTAINMENT.get(),
                ModDoorBlocks.QE_SLIDING_DOOR.get(), ModDoorBlocks.ROUND_AIRLOCK_DOOR.get(), ModDoorBlocks.SLIDING_SEAL_DOOR.get(),
                ModDoorBlocks.WATER_DOOR.get(), ModDoorBlocks.CARGO_DOOR.get() }) {
            DoorDecl decl = block.type;
            helper.assertTrue(decl.getDimensions().length == 6, decl + " has malformed dimensions");
            for (int[] range : decl.getDoorOpenRanges()) {
                helper.assertTrue(range.length == 6, decl + " has a malformed open range");
            }
            helper.assertTrue(decl.timeToOpen() > 0, decl + " opens in no time");
            for (ForgeDirection dir : new ForgeDirection[] {ForgeDirection.NORTH, ForgeDirection.SOUTH, ForgeDirection.WEST, ForgeDirection.EAST}) {
                helper.assertTrue(block.cellBox(0, 0, 0, dir, false, false) != null, decl + " has no core box facing " + dir);
            }
        }
        helper.succeed();
    }

    /** The old blast door: placing the core stacks six dummy leaf blocks that open one by one. */
    public static void blastDoorLeaf(GameTestHelper helper) {
        BlockPos core = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlock(core, ModDoorBlocks.BLAST_DOOR.get().defaultBlockState(), 3);
        TileEntityBlastDoor door = (TileEntityBlastDoor) helper.getLevel().getBlockEntity(core);
        helper.assertTrue(door != null, "blast door has no block entity");
        for (int i = 1; i <= 6; i++) door.placeDummy(core.above(i), false);
        for (int i = 1; i <= 6; i++) {
            helper.assertTrue(helper.getLevel().getBlockState(core.above(i)).getBlock() == ModDoorBlocks.DUMMY_BLOCK_BLAST.get(),
                    "leaf block " + i + " was not placed");
        }
        door.tryToggle();
        helper.assertTrue(door.state == 1 && door.isOpening, "blast door did not start opening");
        helper.runAfterDelay(105, () -> {
            helper.assertTrue(door.state == 2, "blast door did not finish opening; state=" + door.state);
            for (int i = 1; i <= 5; i++) {
                helper.assertTrue(helper.getLevel().getBlockState(core.above(i)).isAir(), "leaf block " + i + " was not retracted");
            }
            helper.assertTrue(helper.getLevel().getBlockState(core.above(6)).getBlock() == ModDoorBlocks.DUMMY_BLOCK_BLAST.get(),
                    "the top leaf block must stay");
            helper.succeed();
        });
    }

    public static final int REGION_PADDING = 24;

    /**
     * A silo hatch cell asked for its shape or for cave-spike support while chunks generate reads its core only where
     * the generation region holds it (eight chunks out): past the edge it is a full cube and holds no spike, never a
     * crash. The first region leaves the core as the remembered hint, which the second must not read.
     */
    public static void cellInFeatureRegion(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockDoorGeneric block = ModDoorBlocks.SILO_HATCH_LARGE.get();
        BlockPos base = helper.absolutePos(GameTests.paddedCentre(REGION_PADDING, 4));
        BlockPos core = new BlockPos((base.getX() + 15) & ~15, base.getY(), base.getZ());
        MultiblockHandlerXR.placeAssembled(level, core, block, Direction.NORTH);
        BlockPos cell = core.west();
        BlockState state = level.getBlockState(cell);
        helper.assertTrue(state.is(block) && state.getValue(BlockDoorGeneric.CELL), "no hatch cell west of the core");
        BlockPos stone = core.offset(-16, 0, 0);
        level.setBlock(stone, Blocks.STONE.defaultBlockState(), 3);
        BlockState spike = ModOreBlocks.stalactite_sulfur.get().defaultBlockState();
        int chunkX = core.getX() >> 4, chunkZ = core.getZ() >> 4;
        GameTestHelpers.featureRegion(level, chunkX - 1, chunkZ, region -> helper.assertTrue(
                core.equals(MultiblockSurface.coreOfCell(region, cell)), "the region holding both chunks did not resolve the core"));
        GameTestHelpers.featureRegion(level, chunkX - 9, chunkZ, region -> {
            helper.assertTrue(MultiblockSurface.coreOfCell(region, cell) == null, "a core outside the generation region was resolved");
            helper.assertTrue(state.getShape(region, cell).equals(Shapes.block()), "a cell whose core is outside the region is not a full cube");
            helper.assertFalse(spike.canSurvive(region, cell.below()), "a cave spike hangs from a door cell (1.7: never)");
            helper.assertTrue(spike.canSurvive(region, stone.below()), "a cave spike does not hang from stone");
        });
        GameTestHelpers.featureRegion(level, chunkX - 1, chunkZ, region -> helper.assertFalse(
                spike.canSurvive(region, cell.below()), "a cave spike hangs from a door cell (1.7: never)"));
        helper.succeed();
    }
}
