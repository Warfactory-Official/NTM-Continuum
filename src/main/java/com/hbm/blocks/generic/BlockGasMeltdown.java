package com.hbm.blocks.generic;

import dev.golem.core.world.Protection;
import com.hbm.blocks.ModNuclearBlocks;
import com.hbm.capability.HbmLivingProps;
import com.hbm.handler.radiation.ChunkRadiationManager;
import com.hbm.handler.ArmorUtil;
import com.hbm.potion.ModEffects;
import dev.golem.core.world.Effects;
import com.hbm.util.ArmorRegistry;
import com.hbm.util.ContaminationUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Short-lived radioactive gas released by a burning ZIRNOX wreck. */
public class BlockGasMeltdown extends BlockGasBase {

    public BlockGasMeltdown(Properties properties) {
        super(properties);
        cloudColor(0.1F, 0.4F, 0.1F);
    }

    /** 1.7 {@code randomDisplayTick}: one town aura every display tick, after the base's ash-glasses cloud. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        super.animateTick(state, level, pos, random);
        level.addParticle(ParticleTypes.MYCELIUM, pos.getX() + random.nextFloat(),
                pos.getY() + random.nextFloat(), pos.getZ() + random.nextFloat(), 0.0D, 0.0D, 0.0D);
    }

    @Override
    protected Direction firstDirection(RandomSource random) {
        return random.nextInt(2) == 0 ? Direction.UP : Direction.DOWN;
    }

    /** 1.7: each tick may seed dense radon beside it and, under open sky, adds 5 rads to the chunk. */
    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        BlockPos side = pos.relative(Direction.getRandom(random));
        if (random.nextInt(7) == 0 && level.getBlockState(side).is(Blocks.AIR)
                && Protection.mayAlter(level, side, Protection.Source.NONE, Protection.Cause.FLUID)) {
            level.setBlock(side, ModNuclearBlocks.gas_radon_dense.get().defaultBlockState(), 3);
        }
        if (level.canSeeSky(pos)) ChunkRadiationManager.proxy.incrementRad(level, pos, 5);
        if (random.nextInt(350) == 0) {
            level.removeBlock(pos, false);
            return;
        }
        super.tick(state, level, pos, random);
    }

    @Override
    protected void onEntityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (level.isClientSide() || !(entity instanceof LivingEntity living)) return;
        boolean filtered = ArmorRegistry.hasProtection(living, EquipmentSlot.HEAD,
                ArmorRegistry.HazardClass.PARTICLE_FINE);
        if (filtered) {
            ArmorUtil.damageGasMaskFilter(living, 1);
        } else {
            HbmLivingProps.incrementAsbestos(living, 1);
        }
        ContaminationUtil.contaminate(living, ContaminationUtil.HazardType.RADIATION,
                filtered ? ContaminationUtil.ContaminationType.CREATIVE
                        : ContaminationUtil.ContaminationType.RAD_BYPASS, 0.5F);
        Effects.addRegistered(living, ModEffects.RADIATION.get(), 60 * 20, 2);
    }
}
