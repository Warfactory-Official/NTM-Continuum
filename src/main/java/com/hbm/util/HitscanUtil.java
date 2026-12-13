package com.hbm.util;

import com.hbm.blocks.generic.BlockGrate;
import com.hbm.blocks.generic.BlockMetalFence;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * 1.7 {@code HitscanUtil} with its {@code BULLET_COLLISION} handler: bullets pass through iron bars, grates and post-less
 * metal fences, and hit only the post of vanilla and metal fences. Like 1.7 it stops looking after a number of block
 * cells, not a distance, so a long diagonal beam passes walls past its cap.
 */
public final class HitscanUtil {

    private HitscanUtil() {}

    /** 1.7's post box, one block tall (a vanilla fence's collision is 1.5). */
    private static final VoxelShape FENCE_POST = Block.box(6, 0, 6, 10, 16, 10);

    private static final BlockHitResult OUT_OF_STEPS = BlockHitResult.miss(Vec3.ZERO, Direction.UP, BlockPos.ZERO);

    /** The first block a bullet hits between the two points within 1.7's {@code iterations}, or null. */
    public static @Nullable BlockHitResult hitscanBlocks(Level level, Vec3 from, Vec3 to, int iterations, Entity entity) {
        CollisionContext context = CollisionContext.of(entity);
        // 1.7 checks the start cell, then one cell per pass of while(iterations-- >= 0)
        int[] cells = {0};
        BlockHitResult hit = BlockGetter.traverseBlocks(from, to, level,
                (world, pos) -> ++cells[0] > iterations + 2 ? OUT_OF_STEPS : collide(world, pos, from, to, context), world -> null);
        return hit == OUT_OF_STEPS ? null : hit;
    }

    private static @Nullable BlockHitResult collide(Level level, BlockPos pos, Vec3 from, Vec3 to, CollisionContext context) {
        BlockState state = level.getBlockState(pos);
        Block block = state.getBlock();

        if (block == Blocks.IRON_BARS || block instanceof BlockGrate) return null;
        if (block instanceof BlockMetalFence fence && !fence.hasPost(state)) return null;
        if (block instanceof BlockMetalFence || isVanillaFence(block)) return FENCE_POST.clip(from, to, pos);

        return level.clipWithInteractionOverride(from, to, pos, state.getCollisionShape(level, pos, context), state);
    }

    /** 1.7 names its two vanilla fences, oak and nether brick; every vanilla fence today has that post. */
    private static boolean isVanillaFence(Block block) {
        return block instanceof FenceBlock && "minecraft".equals(BuiltInRegistries.BLOCK.getKey(block).getNamespace());
    }
}
