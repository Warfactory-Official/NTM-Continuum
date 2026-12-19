package com.hbm.explosion;

import dev.golem.core.world.Protection;
import com.hbm.api.event.HbmEvents;
import dev.golem.core.world.Explosions;
import com.hbm.particle.helper.HbmEffectNT;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The "big dumb boom" helpers, 1.7's {@code ExplosionLarge}. A missile's own payload is a VNT
 * explosion or a nuclear entity; this class is the garnish around it: the vanilla blast a small
 * warhead makes, and the wreckage a destroyed missile leaves behind.
 *
 * <p><b>What is ported.</b> {@link #explode} and {@link #spawnMissileDebris}: the two that change what
 * a player ends up holding. Debris is the reason shooting a missile down is worth doing: it drops a
 * randomised share of the missile's parts plus a 1-in-10 warhead.
 *
 * <p>The smoke, rubble and shrapnel helpers keep the 1.7 effect boundaries: the
 * server names effects or spawns projectiles, while the client builds the particles.
 */
public final class ExplosionLarge {

    private ExplosionLarge() {}

    /**
     * 1.7 {@code explode(..., Entity exploder)} (:165): a vanilla smoking blast by {@code detonator}, then the
     * smoke cloud, rubble and shrapnel at the blast centre itself.
     */
    public static void explode(Level world, @Nullable Entity detonator, double x, double y, double z,
                               float strength, boolean cloud, boolean rubble, boolean shrapnel) {
        explode(world, detonator, null, x, y, z, strength, false, cloud, rubble, shrapnel);
    }

    /** {@code responsible} is who the protection gates see; {@code detonator} stays the vanilla blast source. */
    public static void explode(Level world, @Nullable Entity detonator, Protection.Source responsible, double x,
                               double y, double z, float strength, boolean cloud, boolean rubble, boolean shrapnel) {
        explode(world, detonator, responsible, x, y, z, strength, false, cloud, rubble, shrapnel);
    }

    /** {@link #explode} for a blast owned by a bare player id (block entities), no live entity. */
    public static void explodeBy(Level world, Protection.Source responsible, double x, double y, double z,
                                 float strength, boolean cloud, boolean rubble, boolean shrapnel) {
        explode(world, null, responsible, x, y, z, strength, false, cloud, rubble, shrapnel);
    }

    /**
     * Scatters a missile's parts. Each stack in {@code debris} drops a random count from 0 to its own
     * size, and {@code rareDrop} (the warhead) lands one time in ten.
     *
     * <p>The items are given the missile's own motion plus a gaussian spread and are then advanced two
     * ticks' worth by hand, which is upstream's way of getting them clear of the fireball before the
     * blast damage pass can delete them.
     */
    public static void spawnMissileDebris(Level world, double x, double y, double z,
                                          double motionX, double motionY, double motionZ, double deviation,
                                          @Nullable List<ItemStack> debris, @Nullable ItemStack rareDrop) {

        var rand = world.getRandom();

        if (debris != null) {
            for (ItemStack stack : debris) {
                if (stack == null || stack.isEmpty()) continue;

                int count = rand.nextInt(stack.getCount() + 1);
                for (int j = 0; j < count; j++) {
                    ItemStack copy = stack.copy();
                    copy.setCount(1);

                    ItemEntity item = new ItemEntity(world, x, y, z, copy);
                    double mx = (motionX + rand.nextGaussian() * deviation) * 0.85D;
                    double my = (motionY + rand.nextGaussian() * deviation) * 0.85D;
                    double mz = (motionZ + rand.nextGaussian() * deviation) * 0.85D;
                    item.setDeltaMovement(mx, my, mz);
                    item.setPos(item.getX() + mx * 2, item.getY() + my * 2, item.getZ() + mz * 2);

                    world.addFreshEntity(item);
                }
            }
        }

        if (rareDrop != null && !rareDrop.isEmpty() && rand.nextInt(10) == 0) {
            ItemEntity item = new ItemEntity(world, x, y, z, rareDrop.copy());
            item.setDeltaMovement(
                    motionX + rand.nextGaussian() * deviation * 0.1D,
                    motionY + rand.nextGaussian() * deviation * 0.1D,
                    motionZ + rand.nextGaussian() * deviation * 0.1D);
            world.addFreshEntity(item);
        }
    }

    // Upstream's debris counts

    /**
     * 1.7 :256-258. {@code -i/15} divides as INTs, so the exponent is a whole number: strength 10 yields 15
     * particles, strength 15 yields 552. 1.12.2 rescaled the base to 545; 1.7 is the specification.
     */
    public static int cloudFunction(int i) {
        return (int) (850 * (1 - Math.pow(Math.E, -i / 15)) + 15);
    }

    public static int rubbleFunction(int i) {
        return i / 10;
    }

    public static int shrapnelFunction(int i) {
        return i / 3;
    }

    /** Sends the legacy expanding smoke cloud to tracking clients. */
    public static void spawnParticles(Level world, double x, double y, double z, int count) {
        CompoundTag data = new CompoundTag();
        data.putInt("count", count);
        HbmEffectNT.Smoke_Cloud.send(world, x, y, z, data);
    }

    /** 1.7 spawnParticlesRadial (:34): smoke mode "radial". */
    public static void spawnParticlesRadial(Level world, double x, double y, double z, int count) {
        CompoundTag data = new CompoundTag();
        data.putInt("count", count);
        HbmEffectNT.Smoke_Radial.send(world, x, y, z, data);
    }

    /** 1.7 spawnFoam (:43): smoke mode "foamSplash". 1.7 sends no "range", so every bubble starts at the centre. */
    public static void spawnFoam(Level world, double x, double y, double z, int count) {
        CompoundTag data = new CompoundTag();
        data.putInt("count", count);
        HbmEffectNT.Smoke_FoamSplash.send(world, x, y, z, data);
    }

    /** 1.7 spawnShock (:52): smoke mode "shock", sent half a block up. */
    public static void spawnShock(Level world, double x, double y, double z, int count, double strength) {
        CompoundTag data = new CompoundTag();
        data.putInt("count", count);
        data.putDouble("strength", strength);
        HbmEffectNT.Smoke_Shock.send(world, x, y + 0.5, z, data);
    }

    public static void spawnRubble(Level world, double x, double y, double z, int count) {
    }

    public static void spawnShrapnels(Level world, double x, double y, double z, int count) {
    }

    public static void spawnShrapnelShower(Level world, double x, double y, double z,
                                           double motionX, double motionY, double motionZ, int count, double deviation) {
    }

    public static void jolt(Level world, @Nullable Entity detonator, double x, double y, double z,
                            double strength, int count, double vel) {
    }

    public static void spawnTracers(Level world, double x, double y, double z, int count) {
    }

    // ntm-next entity port (merge_explosion_helpers.py)


    public static void explodeFire(Level level, Protection.Source responsible, double x, double y, double z,
                                   float strength, boolean cloud, boolean rubble, boolean shrapnel) {
        explode(level, null, responsible, x, y, z, strength, true, cloud, rubble, shrapnel);
    }


    /**
     * 1.7 explode / explodeFire (:165-193): createExplosion / newExplosion (smoking, fire for the
     * incendiary form), then the legacy smoke cloud, rubble and shrapnel counted by the 1.7 functions,
     * all at the blast centre. 1.12.2 moved the garnish two blocks up and swapped in composeEffect.
     */
    private static void explode(Level level, @Nullable Entity detonator, Protection.@Nullable Source responsible,
                                double x, double y, double z, float strength, boolean fire, boolean cloud,
                                boolean rubble, boolean shrapnel) {
        Explosions.explode(level, detonator, null, responsible, x, y, z, strength, fire,
                Level.ExplosionInteraction.TNT);
        if (cloud) spawnParticles(level, x, y, z, cloudFunction((int) strength));
        if (rubble) spawnRubble(level, x, y, z, rubbleFunction((int) strength));
        if (shrapnel) spawnShrapnels(level, x, y, z, shrapnelFunction((int) strength));
        HbmEvents.explosion(level, x, y, z, strength, detonator, "large");
    }

    public static void spawnBurst(Level level, double x, double y, double z, int count, double strength) {
        if (!(level instanceof ServerLevel server)) return;
        spawnShock(server, x, y, z, count, strength); // 1.7 SmokeShockPayload.MODE_BURST: gas-flame burst drawn as shock smoke
    }

/**
     * Bunker-buster 'drill' - a chained line of vanilla explosions along the flight vector.
     */
    public static void buster(Level level, Protection.Source responsible, double x, double y, double z, Vec3 vector,
                              float strength, int depth) {
        Vec3 dir = vector.normalize();
        for (int i = 0; i < depth; i += 2) {
            Explosions.explode(level, null, null, responsible, x + dir.x * i, y + dir.y * i, z + dir.z * i, strength,
                    false, Level.ExplosionInteraction.TNT);
        }
    }

    public static void jolt(Level level, Protection.Source source, double x, double y, double z, double strength,
                            int count, double vel) {
    }
}
