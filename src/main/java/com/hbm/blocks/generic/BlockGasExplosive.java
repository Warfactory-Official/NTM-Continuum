package com.hbm.blocks.generic;

import com.hbm.config.GeneralConfig;
import dev.golem.core.world.Explosions;
import dev.golem.core.world.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * 1.7 {@code BlockGasExplosive} ({@code gas_explosive}): flammable gas whose fire also sets off
 * {@code newExplosion(null, ..., 3F, true, false)}, a flaming blast that breaks no block.
 */
public class BlockGasExplosive extends BlockGasFlammable {

    public BlockGasExplosive(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean enabled() {
        return GeneralConfig.enableExplosiveGas;
    }

    @Override
    protected void combust(Level level, BlockPos pos) {
        if (!Protection.mayAlter(level, pos, Protection.Source.NONE, Protection.Cause.FIRE)) return;
        super.combust(level, pos);
        Explosions.explode(level, null, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, 3.0F, true,
                Level.ExplosionInteraction.NONE);
    }
}
