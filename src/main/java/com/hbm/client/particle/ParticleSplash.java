package com.hbm.client.particle;

import dev.golem.core.Ids;
import dev.golem.core.render.CompatParticle;
import dev.golem.core.render.ParticleLayer;
import dev.golem.core.render.Particles;
import net.minecraft.client.multiplayer.ClientLevel;

/** 1.7 {@code ParticleSplash}: a half-transparent drop in its fluid's colour that falls until it lands. */
public final class ParticleSplash extends CompatParticle {

    private final boolean flipU = random.nextBoolean();
    private final boolean flipV = random.nextBoolean();

    public ParticleSplash(ClientLevel level, double x, double y, double z) {
        super(level, x, y, z, Particles.sprite(Ids.of("hbm", "particle_splash")));
        this.setLayer(ParticleLayer.TRANSLUCENT);
        this.keepFaintFragments();
        this.tint(0xFFFFFF);
        this.setAlpha(0.5F);
        this.setQuadSize(0.4F);
        this.lifetime = 200 + random.nextInt(50);
        this.gravity = 0.4F;
    }

    /** The fluid's colour, darkened by up to a fifth. */
    public void tint(int color) {
        float shade = 1F - random.nextFloat() * 0.2F;
        this.setColor((color >> 16 & 0xFF) / 255F * shade, (color >> 8 & 0xFF) / 255F * shade, (color & 0xFF) / 255F * shade);
    }

    public int color() {
        return Math.round(rCol * 255F) << 16 | Math.round(gCol * 255F) << 8 | Math.round(bCol * 255F);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.onGround) {
            this.remove();
            return;
        }
        this.xd += this.random.nextGaussian() * 0.002D;
        this.zd += this.random.nextGaussian() * 0.002D;
        if (this.yd < -0.5D) this.yd = -0.5D;
    }

    @Override protected float getU0() { return flipU ? super.getU1() : super.getU0(); }
    @Override protected float getU1() { return flipU ? super.getU0() : super.getU1(); }
    @Override protected float getV0() { return flipV ? super.getV1() : super.getV0(); }
    @Override protected float getV1() { return flipV ? super.getV0() : super.getV1(); }
}
