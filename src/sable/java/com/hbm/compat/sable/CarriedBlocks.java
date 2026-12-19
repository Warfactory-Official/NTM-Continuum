package com.hbm.compat.sable;

import com.hbm.Constants;
import com.hbm.tileentity.IRelocatable;
import dev.golem.core.world.SubLevels;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Finishes a sub-level move for HBM's nuclear bomb blocks.
 */
final class CarriedBlocks {

    private CarriedBlocks() {}

    static void afterMove(SubLevels.Move move) {
        ServerLevel level = move.to();
        int carried = 0;
        for (BlockPos pos : move.moved().values()) {
            if (ours(level.getBlockState(pos))) carried++;
        }
        if (carried == 0) return;

        for (BlockPos pos : move.moved().values()) {
            if (level.getBlockEntity(pos) instanceof IRelocatable relocatable) relocatable.relocate(move);
        }
        for (BlockPos pos : move.moved().values()) {
            BlockState state = level.getBlockState(pos);
            if (ours(state)) state.onPlace(level, pos, Blocks.AIR.defaultBlockState(), true);
        }
        for (BlockPos pos : move.moved().values()) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be != null && !be.isRemoved() && ours(be.getBlockState())) be.clearRemoved();
        }
        Constants.LOG.debug("Sub-level move carried {} HBM block(s)", carried);
    }

    private static boolean ours(BlockState state) {
        return Constants.MOD_ID.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace());
    }
}
