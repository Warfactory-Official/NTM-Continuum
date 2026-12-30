package com.hbm.client.particle;

import dev.golem.core.render.CompatParticle;
import dev.golem.core.render.ParticleLayer;
import dev.golem.core.render.Particles;
import com.hbm.particle.RocketFlameColor;

import java.util.Random;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

/**
 * One puff of a missile's exhaust trail, from 1.12.2's {@code ParticleRocketFlame}.
 *
 * <p>Each puff draws <b>ten</b> quads, scattered by a Gaussian whose spread grows with age. Upstream re-seeds a
 * {@link Random} with the particle's fixed seed every frame, so that the cloud does not boil; the rolls never change,
 * so here they are made once.
 *
 * <p>{@code scale} scales the whole cloud: upstream multiplies the scatter distance, each quad's size and a fixed
 * quarter-block offset on X and Z by it, so a scale of five is a fireball rather than five contrail puffs. That
 * offset biases the cloud off the spawn point the same way the {@code -1} on each Gaussian does.
 */
public class ParticleRocketFlame extends CompatParticle {

    protected static final int QUADS = 10;

    protected final int seed;
    protected RocketFlameColor color = RocketFlameColor.FLAME;

    /** Brightening and size, per quad. */
    private float @Nullable [] rolls;
    /** X, Y and Z Gaussians, per quad. */
    private double[] scatter;

    public ParticleRocketFlame(ClientLevel level, double x, double y, double z) {
        super(level, x, y, z, Particles.sprite(ParticleRotating.PARTICLE_BASE));
        this.lifetime = 300 + this.random.nextInt(50);
        this.seed = this.random.nextInt();
        this.setQuadSize(1F);
        this.setLayer(ParticleLayer.EMISSIVE);
        this.hasPhysics = false;
    }

    public ParticleRocketFlame setMaxAge(int maxAge) {
        this.lifetime = maxAge;
        return this;
    }

    public ParticleRocketFlame setMotion(double x, double y, double z) {
        this.xd = x;
        this.yd = y;
        this.zd = z;
        return this;
    }

    public ParticleRocketFlame setScale(float scale) {
        this.setQuadSize(scale);
        return this;
    }

    /** hbm-space's low-pressure contrail: extra initial spread and a shorter lifetime. */
    public ParticleRocketFlame setAtmosphericPressure(double pressure) {
        if (pressure < 0.08D) {
            double spread = (0.08D - pressure) * 20D;
            xd += (random.nextDouble() - 0.5D) * spread;
            yd += (random.nextDouble() - 0.5D) * spread;
            zd += (random.nextDouble() - 0.5D) * spread;
        }
        if (pressure < 0.05D) lifetime /= 4;
        else if (pressure < 0.2D) lifetime /= 2;
        return this;
    }

    /**
     * hbm-space's custom puff colour, an addon API (NTM: Space's DCM geyser): each non-zero channel replaces the
     * default heat colour's (red 1, green 0.6, blue 0) under the same fade and per-quad brightening; a zero channel
     * keeps the default, as in hbm-space. Unset, the puff is 1.7's.
     */
    public ParticleRocketFlame setCustomColor(float red, float green, float blue) {
        this.color = RocketFlameColor.tinted(red, green, blue);
        return this;
    }

    public ParticleRocketFlame color(RocketFlameColor color) {
        this.color = color;
        setLightOverride(color.light());
        return this;
    }

    public RocketFlameColor color() {
        return color;
    }

    @Override
    public void tick() {
        this.xo = this.x;
        this.yo = this.y;
        this.zo = this.z;

        if (this.age++ >= this.lifetime) {
            this.remove();
            return;
        }

        this.xd *= 0.9099999785423279D;
        this.yd *= 0.9099999785423279D;
        this.zd *= 0.9099999785423279D;
        this.move(this.xd, this.yd, this.zd);
    }

    private void roll() {
        Random urandom = new Random(this.seed);
        rolls = new float[QUADS * 2];
        scatter = new double[QUADS * 3];
        for (int i = 0; i < QUADS; i++) {
            rolls[i * 2] = urandom.nextFloat();
            rolls[i * 2 + 1] = urandom.nextFloat();
            for (int axis = 0; axis < 3; axis++) scatter[i * 3 + axis] = urandom.nextGaussian();
        }
    }

    @Override
    protected void emitQuads(QuadSink sink, float partialTick) {
        if (rolls == null) roll();

        float scale = this.quadSize();
        float aged = (float) this.age / (float) this.lifetime;
        // The heat fades over the first quarter of the puff's life, not over all of it.
        float dark = 1F - Math.min((float) this.age / ((float) this.lifetime * 0.25F), 1F);
        float alpha = Mth.clamp((float) Math.pow(1F - Math.min(aged, 1F), 0.5), 0F, 1F) * 0.75F;
        float spread = ((float) Math.pow(aged * 4F, 1.5) + 1F) * scale;
        float sideOffset = 0.25F * scale;

        this.setAlpha(alpha);

        for (int i = 0; i < QUADS; i++) {
            float add = rolls[i * 2] * 0.3F;
            this.setColor(Mth.clamp(color.red(dark, add), 0F, 1F),
                    Mth.clamp(color.green(dark, add), 0F, 1F), Mth.clamp(color.blue(dark, add), 0F, 1F));

            float size = (rolls[i * 2 + 1] * 0.5F + 0.1F + aged * 2F) * scale;
            // The -1 offset on each Gaussian is upstream's; it biases the cloud rather than centring
            // it, which is what gives the trail its lopsided, wind-blown look.
            float dx = sideOffset + (float) ((scatter[i * 3] - 1D) * 0.2F * spread);
            float dy = (float) ((scatter[i * 3 + 1] - 1D) * 0.5F * spread);
            float dz = sideOffset + (float) ((scatter[i * 3 + 2] - 1D) * 0.2F * spread);
            sink.quad(dx, dy, dz, size);
        }
    }
}
