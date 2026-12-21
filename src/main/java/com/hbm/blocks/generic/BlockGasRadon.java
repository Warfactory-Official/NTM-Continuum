package com.hbm.blocks.generic;

import dev.golem.core.world.Protection;
import com.hbm.blocks.ModFalloutBlocks;
import com.hbm.config.GeneralConfig;
import com.hbm.handler.ArmorUtil;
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

/** Invisible, slowly settling radon gas emitted by uranium ore and ZIRNOX accidents. */
public class BlockGasRadon extends BlockGasBase {
    protected final float dose;
    protected final boolean dense;

    public BlockGasRadon(Properties properties, float dose, boolean dense) {
        super(properties);
        this.dose = dose;
        this.dense = dense;
        // 1.7 BlockGasRadon super(0.1F, 0.8F, 0.1F), BlockGasRadonDense super(0.1F, 0.5F, 0.1F)
        if (dense) cloudColor(0.1F, 0.5F, 0.1F);
        else cloudColor(0.1F, 0.8F, 0.1F);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        super.animateTick(state, level, pos, random);
        // 1.7 BlockGasRadonDense.randomDisplayTick: one town aura every display tick
        if (dense) {
            level.addParticle(ParticleTypes.MYCELIUM, pos.getX() + random.nextFloat(),
                    pos.getY() + random.nextFloat(), pos.getZ() + random.nextFloat(), 0.0D, 0.0D, 0.0D);
        }
    }

    @Override
    protected Direction firstDirection(RandomSource random) {
        return random.nextInt(5) == 0 ? Direction.UP : Direction.DOWN;
    }

    /** 1.7 {@code BlockGasRadon} and {@code BlockGasRadonDense.updateTick}. */
    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!GeneralConfig.enableRadon) {
            level.removeBlock(pos, false);
            return;
        }
        if (dense) {
            if (random.nextInt(20) == 0 && level.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK)
                    && Protection.mayAlter(level, pos.below(), Protection.Source.NONE, Protection.Cause.RADIATION_BLOCK_CONVERSION)) {
                level.setBlock(pos.below(), ModFalloutBlocks.waste_earth.get().defaultBlockState(), 3);
            }
            if (random.nextInt(30) == 0) {
                level.removeBlock(pos, false);
                BlockState fallout = ModFalloutBlocks.fallout.get().defaultBlockState();
                if (fallout.canSurvive(level, pos)) level.setBlock(pos, fallout, 3);
                return;
            }
        } else if (random.nextInt(50) == 0) {
            level.removeBlock(pos, false);
            return;
        }
        super.tick(state, level, pos, random);
    }

    @Override
    protected void onEntityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!level.isClientSide() && GeneralConfig.enableRadon && entity instanceof LivingEntity living) {
            boolean protectedByFilter = ArmorRegistry.hasProtection(living, EquipmentSlot.HEAD,
                    ArmorRegistry.HazardClass.PARTICLE_FINE);
            if (protectedByFilter) ArmorUtil.damageGasMaskFilter(living, dense ? 2 : 1);
            ContaminationUtil.contaminate(living, ContaminationUtil.HazardType.RADIATION,
                    protectedByFilter ? ContaminationUtil.ContaminationType.CREATIVE
                            : ContaminationUtil.ContaminationType.RAD_BYPASS, dose);
        }
    }
}
