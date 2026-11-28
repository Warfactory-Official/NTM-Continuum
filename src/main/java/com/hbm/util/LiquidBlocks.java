package com.hbm.util;

import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1.7 {@code Material.isLiquid()} for blocks 1.7 never had: a block that is always full of a fluid (kelp, seagrass)
 * is that fluid's water to 1.7 code. A waterlogged block can be emptied ({@link BucketPickup}) and stays the solid it is.
 */
public final class LiquidBlocks {

    private LiquidBlocks() {}

    public static boolean isLiquid(BlockState state) {
        return state.liquid() || !state.getFluidState().isEmpty() && !(state.getBlock() instanceof BucketPickup);
    }
}
