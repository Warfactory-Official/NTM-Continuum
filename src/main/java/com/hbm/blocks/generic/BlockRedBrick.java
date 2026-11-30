package com.hbm.blocks.generic;

import com.hbm.blocks.ModDecoContent;
import com.hbm.blocks.ModDungeonBlocks;
import com.hbm.itempool.ItemPool;
import com.hbm.itempool.ItemPools;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import org.jetbrains.annotations.Nullable;

/**
 * 1.7 {@code BlockRedBrick}, the Red Room brick: the "brick_red" face (or "brick_red_top" on up/down) is
 * drawn on the side the block was placed facing: {@code BlockPistonBase.determineOrientation}, i.e. the
 * piston rule: pointing back toward the placer. Drops nothing.
 *
 * <p>1.7's metadata 6 matched no side, so every face showed the plain {@code brick_base}: {@link #PLAIN}. Metadata 15
 * looks the same and marks the black room's far wall, which a corrupted bullet opens into {@link #buildShaft}: {@link #SHAFT}.
 */
public class BlockRedBrick extends Block {

    public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;
    public static final BooleanProperty PLAIN = BooleanProperty.create("plain");
    public static final BooleanProperty SHAFT = BooleanProperty.create("shaft");

    public BlockRedBrick(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PLAIN, false).setValue(SHAFT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PLAIN, SHAFT);
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getNearestLookingDirection().getOpposite());
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    /** The shaft brick a corrupted bullet hit opens: a 9x15x9 room twelve below, behind it, with a trapped pedestal. */
    public static void buildShaft(Level world, int x, int y, int z, Direction dir) {
        int vOff = 12;
        x += dir.getStepX() * 4;
        y -= vOff;
        z += dir.getStepZ() * 4;

        int size = 9;
        int height = 15;
        int width = size / 2;
        BlockState brick = ModDecoContent.brick_red.get().defaultBlockState().setValue(PLAIN, true);

        // Outer edges, top and bottom
        for (int i = -width; i <= width; i++) {
            BlockKeyhole.set(world, x + i, y, z + width, brick);
            BlockKeyhole.set(world, x + i, y, z - width, brick);
            BlockKeyhole.set(world, x + width, y, z + i, brick);
            BlockKeyhole.set(world, x - width, y, z + i, brick);
            BlockKeyhole.set(world, x + i, y + height - 1, z + width, brick);
            BlockKeyhole.set(world, x + i, y + height - 1, z - width, brick);
            BlockKeyhole.set(world, x + width, y + height - 1, z + i, brick);
            BlockKeyhole.set(world, x - width, y + height - 1, z + i, brick);
        }

        for (int i = 1; i <= height - 2; i++) {
            // Outer edges, sides
            BlockKeyhole.set(world, x + width, y + i, z + width, brick);
            BlockKeyhole.set(world, x + width, y + i, z - width, brick);
            BlockKeyhole.set(world, x - width, y + i, z + width, brick);
            BlockKeyhole.set(world, x - width, y + i, z - width, brick);

            // Walls: the one facing the black room stays open in its top four rows
            for (int j = -width + 1; j <= width - 1; j++) {
                if (dir != Direction.WEST || i < height - 5) BlockKeyhole.set(world, x + width, y + i, z + j, brick);
                if (dir != Direction.EAST || i < height - 5) BlockKeyhole.set(world, x - width, y + i, z + j, brick);
                if (dir != Direction.NORTH || i < height - 5) BlockKeyhole.set(world, x + j, y + i, z + width, brick);
                if (dir != Direction.SOUTH || i < height - 5) BlockKeyhole.set(world, x + j, y + i, z - width, brick);
            }
        }

        for (int i = -width + 1; i <= width - 1; i++) {
            for (int j = -width + 1; j <= width - 1; j++) {
                // Floor and ceiling
                BlockKeyhole.set(world, x + i, y, z + j, brick);
                BlockKeyhole.set(world, x + i, y + height - 1, z + j, brick);
                for (int k = 1; k <= height - 2; k++) BlockKeyhole.set(world, x + i, y + k, z + j, Blocks.AIR.defaultBlockState());
            }
        }

        // 1.7 func_147480_a(..., false): destroyed without drops
        world.destroyBlock(new BlockPos(x - dir.getStepX() * 4, y + vOff - 1, z - dir.getStepZ() * 4), false);
        world.destroyBlock(new BlockPos(x - dir.getStepX() * 4, y + vOff, z - dir.getStepZ() * 4), false);

        BlockPos at = new BlockPos(x, y + 1, z);
        world.setBlock(at, ModDungeonBlocks.pedestal.get().defaultBlockState(), 3);
        if (world.getBlockEntity(at) instanceof BlockPedestal.TileEntityPedestal pedestal) {
            pedestal.trapped = true;
            pedestal.setItem(ItemPool.getStack(ItemPools.TEMPORARY_GLUNCH_BEYOND_BLACK_ROOM_ITEM_POOL, world.getRandom()));
        }
    }
}
