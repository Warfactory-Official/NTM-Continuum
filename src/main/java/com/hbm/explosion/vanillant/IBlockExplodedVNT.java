package com.hbm.explosion.vanillant;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

public interface IBlockExplodedVNT {

    boolean onVNTExploded(ServerLevel level, BlockPos pos, BlockState state, ExplosionVNT explosion);

    static @Nullable LivingEntity igniter(ExplosionVNT explosion) {
        Entity exploder = explosion.exploder;
        return exploder instanceof LivingEntity living ? living : null;
    }
}
