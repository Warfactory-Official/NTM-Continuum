package com.hbm.client;

import com.hbm.api.environment.Environment;
import net.minecraft.core.BlockPos;
import com.hbm.particle.RocketFlameColor;
import com.hbm.client.particle.ParticleContrail;
import com.hbm.client.particle.ParticleExSmoke;
import com.hbm.client.particle.ParticleRocketFlame;
import dev.golem.core.render.Particles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

/**
 * The client-side particle entry points the copied ntm-next entities call directly (a missile or plane
 * spawns its own exhaust on each client; no packet is involved). Copied from ntm-next
 * {@code com.hbm.client.ClientEffects}, keeping the methods the entity port uses and routing each one
 * onto this port's own particle classes. The packet-borne effects ({@code GasFlame}) are registered
 * here as {@link HbmEffectNT} handlers so the server side stays a plain {@code send}.
 */
public final class ClientEffects {

    private ClientEffects() {
    }

    public static void install() {
    }

    public static final float GAS_FLAME_DEFAULT_SCALE = 6.5F;

    public static void spawnGasFlame(Level level, double x, double y, double z,
                                     double motionX, double motionY, double motionZ, float scale) {
    }

    private static void spawnGasFlame(Level level, double x, double y, double z, double spread) {
        RandomSource rand = level.getRandom();
        spawnGasFlame(level, x, y, z, rand.nextGaussian() * spread, 0.2D, rand.nextGaussian() * spread,
                GAS_FLAME_DEFAULT_SCALE);
    }

    public static void spawnPlaneFlame(Level level, double x, double y, double z) {
        spawnGasFlame(level, x, y, z, 0.0D, 0.1D, 0.0D, GAS_FLAME_DEFAULT_SCALE);
    }

    public static void spawnRocketFlame(Level level, double x, double y, double z, float scale, double mX, double mY,
                                        double mZ, int maxAge) {
        if (!(level instanceof ClientLevel client)) return;
        ParticleRocketFlame fx = new ParticleRocketFlame(client, x, y, z).setScale(scale).setMaxAge(maxAge)
                                                                         .setMotion(mX, mY, mZ)
                                                                         .setAtmosphericPressure(Environment.pressure(
                                                                                 level, BlockPos.containing(x, y, z)));
        Particles.add(fx);
    }

    public static void spawnRocketFlame(Level level, double x, double y, double z, float scale, double mX, double mY,
                                        double mZ, int maxAge, RocketFlameColor color) {
        if (!(level instanceof ClientLevel client)) return;
        Particles.add(new ParticleRocketFlame(client, x, y, z).setScale(scale).setMaxAge(maxAge)
                                                              .setMotion(mX, mY, mZ)
                                                              .setAtmosphericPressure(Environment.pressure(
                                                                      level, BlockPos.containing(x, y, z)))
                                                              .color(color));
    }

    /**
     * 1.7 {@code ClientProxy.effectNT} "shockRand": a ring of smoke bursts, each pushed out a random fraction
     * of the strength. 1.7 hands both {@code rotateAroundY} calls a value it takes for radians, and gives the
     * second one an integer division; both preserved.
     */
    public static void spawnSmokeShockRand(Level level, double x, double y, double z, int count, double strength) {
        if (!(level instanceof ClientLevel client)) return;
        RandomSource rand = client.getRandom();
        double angle = rand.nextInt(360);
        double step = 360 / count;

        for (int i = 0; i < count; i++) {
            double r = rand.nextDouble();
            ParticleExSmoke fx = new ParticleExSmoke(client, x, y, z);
            fx.setParticleSpeed(Math.cos(angle) * strength * r, 0, Math.sin(angle) * strength * r);
            Particles.add(fx);
            angle += step;
        }
    }

    public static void spawnContrail(Level level, double x, double y, double z, Contrail type) {
        if (!(level instanceof ClientLevel client)) return;
        Particles.add(new ParticleContrail(client, x, y, z, type.r, type.g, type.b, type.scale));
    }

    /**
     * 1.7 {@code ClientProxy:880-883,897-915} - the propellant names the colour. ABM takes the no-colour ctor
     * ({@code ParticleContrail:29-36}), which is black at scale 1, so it and KEROSENE coincide. Lifetime is not
     * a parameter: 1.7 rolls {@code 100 + rand(40)} inside the particle. A colour and scale, not a closed set: an
     * addon fuel ({@code ItemCustomMissilePart.FuelType.register}) brings its own.
     */
    public record Contrail(float r, float g, float b, float scale) {

        public static final Contrail ABM = new Contrail(0F, 0F, 0F, 1F);
        public static final Contrail KEROSENE = new Contrail(0F, 0F, 0F, 1F);
        public static final Contrail SOLID = new Contrail(0.3F, 0.2F, 0.05F, 1F);
        public static final Contrail HYDROGEN = new Contrail(0.7F, 0.7F, 0.7F, 1F);
        public static final Contrail BALEFIRE = new Contrail(0.2F, 0.7F, 0.2F, 1F);
    }
}
