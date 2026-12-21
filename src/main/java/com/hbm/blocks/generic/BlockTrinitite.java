package com.hbm.blocks.generic;

import com.hbm.potion.ModEffects;
import dev.golem.core.world.Effects;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1.7 {@code BlockTrinitite}, the glassy crater floor ({@code waste_trinitite}, {@code waste_trinitite_red}): a
 * {@code BlockOre} whose {@code onEntityWalking} arm gives anything living that walks on it radiation III for five
 * seconds.
 */
public class BlockTrinitite extends Block {

    public BlockTrinitite(Properties properties) {
        super(properties);
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        super.stepOn(level, pos, state, entity);
        // 1.7 also ran this on the client, whose copy of the effect the server's sync then replaced
        if (level.isClientSide() || !(entity instanceof LivingEntity living)) return;
        Effects.addRegistered(living, ModEffects.RADIATION.get(), 5 * 20, 2);
    }
}
