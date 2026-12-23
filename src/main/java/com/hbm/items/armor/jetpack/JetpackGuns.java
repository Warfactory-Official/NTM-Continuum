package com.hbm.items.armor.jetpack;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.entity.projectile.EntityBulletBeamBase;
import com.hbm.extprop.HbmPlayerProps;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactoryJetpack;
import com.hbm.items.weapon.sedna.impl.ItemGunStinger;
import com.hbm.sound.ModGunSounds;
import com.hbm.sound.ModSounds;
import com.hbm.util.BobMathUtil;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The modular jetpack's wing guns, fired along the glide rather than the view. */
public final class JetpackGuns {

    private JetpackGuns() {}

    /**
     * The glide pitch: the view pitch, eased toward level flight while the player moves slower than its heading
     * suggests. {@code interp} is the render partial tick; 1.7's server read the client's last value, a dedicated
     * one 0.
     */
    public static double getPitch(Player player, float interp) {
        Vec3 heading = JetpackFlightModelBase.facing(player, -90F);
        Vec3 vel = player.getDeltaMovement();
        double newVel = vel.length();

        // causes the tilt difference to lessen if the difference between velocity and heading is smaller
        double delta = BobMathUtil.getCrossAngle(heading, vel);
        double vMax = delta / 128D * 3D;

        double prevVel = HbmPlayerProps.getData(player).prevVelocity;
        double velocity = prevVel + (newVel - prevVel) * interp;
        // 1.7 MathHelper.clamp_double, which passes a NaN bound through
        double clamped = velocity < 0.01 ? 0.01 : velocity > vMax ? vMax : velocity;
        double vf = clamped / vMax;
        return (-player.getXRot() - 90) * vf + 90;
    }

    public static void fireLMG(Player player, ItemStack jetpack) {
        BulletConfig cfg = XFactoryJetpack.MAG_LMG.getType(jetpack, player.getInventory());
        int amount = XFactoryJetpack.MAG_LMG.getAmount(jetpack, player.getInventory());

        if (amount <= 0 || cfg == null) return;
        if (amount > 2) amount = 2;

        double pitch = getPitch(player, 0F);
        double playerYaw = -player.getYRot();
        Vec3 vec = side(1.5, playerYaw);

        for (int i = -1; i <= (amount == 2 ? 1 : -1); i += 2) {
            EntityBulletBaseMK4 proj = new EntityBulletBaseMK4(player.level(), cfg, 5, 0.01F,
                    (float) -Math.toRadians(playerYaw), (float) Math.toRadians(pitch));
            spawnAt(proj, player, vec, i);
        }

        XFactoryJetpack.MAG_LMG.useUpAmmo(jetpack, player.getInventory(), amount);
        play(player, ModGunSounds.FIRE_JETPACK_LMG.get(), 5F);
        JetpackModular.setCooldown(jetpack, 10);
    }

    public static void fireHMG(Player player, ItemStack jetpack) {
        BulletConfig cfg = XFactoryJetpack.MAG_HMG.getType(jetpack, player.getInventory());
        int amount = XFactoryJetpack.MAG_HMG.getAmount(jetpack, player.getInventory());

        if (amount <= 0 || cfg == null) return;

        double pitch = getPitch(player, 0F);
        double playerYaw = -player.getYRot();
        Vec3 vec = side(1.5, playerYaw);

        int shotsFired = JetpackModular.getShotsFired(jetpack);
        int i = shotsFired % 2 == 0 ? 1 : -1;

        EntityBulletBaseMK4 proj = new EntityBulletBaseMK4(player.level(), cfg, 15, 0.005F,
                (float) -Math.toRadians(playerYaw), (float) Math.toRadians(pitch));
        spawnAt(proj, player, vec, i);

        XFactoryJetpack.MAG_HMG.useUpAmmo(jetpack, player.getInventory(), 1);
        play(player, ModGunSounds.FIRE_JETPACK_HMG.get(), 5F);
        JetpackModular.setCooldown(jetpack, 5);
        JetpackModular.setShotsFired(jetpack, shotsFired + 1);
    }

    public static void fireLaser(Player player, ItemStack jetpack) {
        BulletConfig cfg = XFactoryJetpack.MAG_LASER.getType(jetpack, player.getInventory());
        int amount = XFactoryJetpack.MAG_LASER.getAmount(jetpack, player.getInventory());

        if (amount <= 0 || cfg == null) return;

        double pitch = getPitch(player, 0F);
        double playerYaw = -player.getYRot();
        Vec3 vec = side(1, playerYaw);
        double inaccuracy = 1.5D;

        for (int i = -1; i <= 1; i += 2) {
            float beamYaw = (float) -(playerYaw + player.getRandom().nextGaussian() * inaccuracy);
            float beamPitch = (float) -(pitch + player.getRandom().nextGaussian() * inaccuracy);
            EntityBulletBeamBase proj = new EntityBulletBeamBase(player, cfg, 25);
            proj.snapTo(player.getX() + vec.x * i, player.getY() + vec.y * i + 0.75, player.getZ() + vec.z * i,
                    beamYaw, beamPitch);
            proj.setHeadingFromCurrentRotation();
            proj.performHitscanExternal(250);
            player.level().addFreshEntity(proj);
        }

        XFactoryJetpack.MAG_LASER.useUpAmmo(jetpack, player.getInventory(), 1);
        play(player, ModGunSounds.FIRE_LASER_PISTOL.get(), 5F);
        JetpackModular.setCooldown(jetpack, 3);
    }

    public static void fireRocket(Player player, ItemStack jetpack) {
        BulletConfig cfg = XFactoryJetpack.MAG_ROCKET.getType(jetpack, player.getInventory());
        int amount = XFactoryJetpack.MAG_ROCKET.getAmount(jetpack, player.getInventory());

        if (amount <= 0 || cfg == null) return;

        double pitch = getPitch(player, 0F);
        double playerYaw = -player.getYRot();
        Vec3 vec = side(1.5, playerYaw);

        int i = amount % 2 == 0 ? 1 : -1;

        Entity target = ItemGunStinger.getLockonTarget(player, 150D, 30D); // lol, lmao
        EntityBulletBaseMK4 proj = new EntityBulletBaseMK4(player.level(), cfg, 30, 0F,
                (float) -Math.toRadians(playerYaw), (float) Math.toRadians(pitch));
        proj.accel = 4;
        if (target != null) proj.lockonTarget = target;
        spawnAt(proj, player, vec, i);

        XFactoryJetpack.MAG_ROCKET.useUpAmmo(jetpack, player.getInventory(), 1);
        play(player, ModGunSounds.FIRE_ROCKET_FLAME.get(), 5F);
        JetpackModular.setCooldown(jetpack, 10);
    }

    public static void fireBomb(Player player, ItemStack jetpack) {
        BulletConfig cfg = XFactoryJetpack.MAG_BOMB.getType(jetpack, player.getInventory());
        int amount = XFactoryJetpack.MAG_BOMB.getAmount(jetpack, player.getInventory());

        if (amount <= 0 || cfg == null) return;

        double pitch = getPitch(player, 0F);
        double playerYaw = -player.getYRot();
        Vec3 vec = side(1.5, playerYaw);

        int i = amount % 2 == 0 ? 1 : -1;
        double fow = 3D;
        double fuckwitCompensator = 0.6D;
        Vec3 motion = player.getDeltaMovement();

        for (int j = 0; j < cfg.projectilesMin; j++) {
            EntityBulletBaseMK4 proj = new EntityBulletBaseMK4(player.level(), cfg, 250, 0,
                    (float) -Math.toRadians(playerYaw), (float) Math.toRadians(pitch));
            // make hives spread out
            Vec3 drop = new Vec3(motion.x * fuckwitCompensator, motion.y * fuckwitCompensator - j * 0.075,
                    motion.z * fuckwitCompensator);
            proj.setDeltaMovement(drop);
            proj.setPos(player.getX() + vec.x * i + drop.x * fow, player.getY() + vec.y * i + 0.75 + drop.y * fow,
                    player.getZ() + vec.z * i + drop.z * fow);
            player.level().addFreshEntity(proj);
        }

        XFactoryJetpack.MAG_BOMB.useUpAmmo(jetpack, player.getInventory(), 1);
        play(player, ModSounds.BOMBER_WHISTLE.get(), 15F);
        JetpackModular.setCooldown(jetpack, 20);
    }

    /** 1.7 {@code new Vec3NT(offset, 0, 0).rotateAroundYDeg(yaw)}: the wing on the player's right, -1 for the left. */
    private static Vec3 side(double offset, double yawDegrees) {
        return new Vec3(offset, 0, 0).yRot((float) Math.toRadians(yawDegrees));
    }

    private static void spawnAt(EntityBulletBaseMK4 proj, Player player, Vec3 vec, int i) {
        proj.snapTo(player.getX() + vec.x * i, player.getY() + vec.y * i + 0.75, player.getZ() + vec.z * i,
                proj.getYRot(), proj.getXRot());
        player.level().addFreshEntity(proj);
    }

    private static void play(Player player, SoundEvent sound, float volume) {
        Level level = player.level();
        level.playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, volume,
                0.9F + player.getRandom().nextFloat() * 0.2F);
    }
}
