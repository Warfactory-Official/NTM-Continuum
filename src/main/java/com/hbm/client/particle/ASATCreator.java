package com.hbm.client.particle;

import com.hbm.client.render.world.RenderSkyEffects;
import com.hbm.client.render.world.skyfx.SkyEffect;
import com.hbm.client.render.world.skyfx.SkyEffectSatDebris;
import com.hbm.client.render.world.skyfx.SkyEffectSatExplosion;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;

/** 1.7 {@code ASATCreator}: a destroyed satellite, a flash and 5 to 14 burning fragments somewhere overhead. */
public class ASATCreator implements IParticleCreator {

    @Override
    public void makeParticle(ClientLevel level, Player player, RandomSource rand,
            double x, double y, double z, CompoundTag data) {
        spawn(level);
    }

    public static void spawn(ClientLevel world) {
        RandomSource rand = world.getRandom();
        double x = rand.nextGaussian() * 100;
        double z = rand.nextGaussian() * 100;

        int fragCount = 5 + rand.nextInt(10);
        float initAngle = rand.nextFloat() * 360;

        for (int i = 0; i < fragCount; i++) {
            SkyEffect fx = new SkyEffectSatDebris(world).withPos(x, 250, z)
                    .withAngleMotion(initAngle + rand.nextFloat() * 180, 15 + rand.nextFloat() * 15, 0.1);
            RenderSkyEffects.RENDER_INSTANCE.addEffect(fx);
        }

        SkyEffect fx = new SkyEffectSatExplosion(world).withPos(x, 250, z);
        RenderSkyEffects.RENDER_INSTANCE.addEffect(fx);
    }
}
