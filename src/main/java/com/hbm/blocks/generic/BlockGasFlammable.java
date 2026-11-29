package com.hbm.blocks.generic;

import com.hbm.config.GeneralConfig;
import dev.golem.core.world.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1.7 {@code BlockGasFlammable} ({@code gas_flammable}): a cell beside fire, lava, a torch or a jack o'lantern, or
 * holding a burning entity, turns into fire, and the fire's neighbour update lights the next cell 2 ticks later.
 * Worldgen pockets are 1.7's metadata 1: no tick until a fire source appears beside them.
 */
public class BlockGasFlammable extends BlockGasBase {

    public BlockGasFlammable(Properties properties) {
        super(properties);
        cloudColor(0.8F, 0.8F, 0.2F);
    }

    /** 1.7 {@code nextInt(2)} over ForgeDirection: DOWN or UP one time in three, else sideways. */
    @Override
    protected Direction firstDirection(RandomSource random) {
        if (random.nextInt(3) == 0) return random.nextInt(2) == 0 ? Direction.DOWN : Direction.UP;
        return randomHorizontal(random);
    }

    @Override
    protected int delay(RandomSource random) {
        return random.nextInt(5) + 16;
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!enabled()) {
            level.removeBlock(pos, false);
            return;
        }
        for (Direction dir : Direction.values()) {
            if (isFireSource(level.getBlockState(pos.relative(dir)))) {
                combust(level, pos);
                return;
            }
        }
        if (random.nextInt(20) == 0 && level.getBlockState(pos.below()).is(Blocks.AIR)) {
            level.removeBlock(pos, false);
            return;
        }
        super.tick(state, level, pos, random);
    }

    @Override
    protected void onEntityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!level.isClientSide() && enabled() && entity.isOnFire()) combust(level, pos);
    }

    @Override
    protected void onNeighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
                                     boolean movedByPiston) {
        if (level.isClientSide()) return;
        for (Direction dir : Direction.values()) {
            if (isFireSource(level.getBlockState(pos.relative(dir)))) level.scheduleTick(pos, this, 2);
        }
    }

    protected void combust(Level level, BlockPos pos) {
        if (Protection.mayAlter(level, pos, Protection.Source.NONE, Protection.Cause.FIRE)) {
            level.setBlock(pos, Blocks.FIRE.defaultBlockState(), 3);
        }
    }

    /** 1.7 {@code fireSources}; soul fire and the wall torch are the modern forms of its fire and torch. */
    public boolean isFireSource(BlockState state) {
        return state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.LAVA) || state.is(Blocks.TORCH)
                || state.is(Blocks.WALL_TORCH) || state.is(Blocks.JACK_O_LANTERN);
    }

    protected boolean enabled() {
        return GeneralConfig.enableFlammableGas;
    }
}
