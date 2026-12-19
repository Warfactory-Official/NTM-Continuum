package com.hbm.client.particle;

import com.hbm.particle.helper.HbmEffectNT;
import dev.golem.core.data.Tags;
import dev.golem.core.render.Particles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

public final class HbmParticleHandlers {

    private HbmParticleHandlers() {}

    public static void register() {
        MukeParticles.register();
        for (var entry : ParticleCreators.particleCreators.entrySet()) {
            HbmEffectNT effect = byCreatorKey(entry.getKey());
            if (effect == null) continue;
            var creator = entry.getValue();
            effect.setHandler((level, x, y, z, data) -> {
                Minecraft minecraft = Minecraft.getInstance();
                if (!(level instanceof ClientLevel clientLevel)) return;
                creator.makeParticle(clientLevel, minecraft.player, clientLevel.getRandom(), x, y, z, data);
            });
        }
        HbmEffectNT.Muke.setHandler(MukeParticles::spawnMuke);
        HbmEffectNT.TinyTot.setHandler(MukeParticles::spawnTinyTot);
        HbmEffectNT.VanillaExt_BlockDust.setHandler(HbmParticleHandlers::spawnVanillaExtBlockDust);
        AmatFlashParticles.register();
        HbmEffectNT.VanillaExt_LargeExplode.setHandler(HbmParticleHandlers::spawnLargeExplode);
        HbmEffectNT.AmatFlash.setHandler((level, x, y, z, data) -> AmatFlashParticles.spawn(level, x, y, z,
                Tags.getFloatOr(data, "scale", 1F)));
        HbmEffectNT.DeadLeaf.setHandler((level, x, y, z, data) -> {
            if (!(level instanceof ClientLevel clientLevel)) return;
            Particles.Quality quality = Particles.quality();
            if (quality == Particles.Quality.ALL
                    || (quality == Particles.Quality.DECREASED && level.getRandom().nextBoolean())) {
                Particles.add(new ParticleDeadLeaf(clientLevel, x, y, z));
            }
        });
        LivingEffectParticles.register();
        HbmEffectNT.RadFog.setHandler((level, x, y, z, data) -> {
            if (level instanceof ClientLevel clientLevel) Particles.add(new ParticleRadiationFog(clientLevel, x, y, z));
        });
    }

    private static void spawnLargeExplode(Level level, double x, double y, double z, CompoundTag data) {
        var flash = Particles.spawn(ParticleTypes.EXPLOSION, x, y, z, Tags.getFloatOr(data, "size", 0F), 0D, 0D);
        if (flash != null) {
            float r = 1F - level.getRandom().nextFloat() * 0.2F;
            Particles.color(flash, r, 0.9F * r, 0.5F * r);
        }
        int count = Tags.getIntOr(data, "count", 0);
        for (int i = 0; i < count; i++) {
            var puff = Particles.spawn(ParticleTypes.POOF, x, y, z, 0D, 0D, 0D);
            if (puff == null) continue;
            float r = 1F - level.getRandom().nextFloat() * 0.5F;
            Particles.color(puff, 0.5F * r, 0.5F * r, 0.5F * r);
            puff.scale(i + 1);
        }
    }

    private static void spawnVanillaExtBlockDust(Level level, double x, double y, double z, CompoundTag data) {
        if (!(level instanceof ClientLevel clientLevel)) return;
        var block = BuiltInRegistries.BLOCK.byId(Tags.getIntOr(data, "block", -1));
        if (block == Blocks.AIR) return;
        clientLevel.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, block.defaultBlockState()), x, y, z,
                Tags.getDoubleOr(data, "mX", 0D), Tags.getDoubleOr(data, "mY", 0D),
                Tags.getDoubleOr(data, "mZ", 0D));
    }

    private static HbmEffectNT byCreatorKey(String key) {
        for (HbmEffectNT effect : HbmEffectNT.values()) {
            if (effect.name().equalsIgnoreCase(key)) return effect;
        }
        return null;
    }
}
