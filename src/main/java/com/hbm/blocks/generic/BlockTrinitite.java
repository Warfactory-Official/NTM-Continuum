package com.hbm.blocks.generic;

import com.hbm.potion.ModEffects;
import dev.golem.core.world.Effects;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** 1.7 {@code BlockTrinitite}: anything living that walks on it gets radiation III for five seconds. */
public class BlockTrinitite extends Block {

    public BlockTrinitite(Properties properties) {
        super(properties);
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        super.stepOn(level, pos, state, entity);
        if (level.isClientSide() || !(entity instanceof LivingEntity living)) return;
        Effects.addRegistered(living, ModEffects.RADIATION.get(), 5 * 20, 2);
    }
}
