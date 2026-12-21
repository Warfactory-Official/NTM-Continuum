package com.hbm.items.armor.jetpack;

import com.hbm.extprop.HbmPlayerProps;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** How a modular jetpack mode moves its wearer. */
public abstract class JetpackFlightModelBase {

    /**
     * @param hasFuel enables powered flight
     * @param powered whether the jetpack key is held, usually asking for the engine
     * @return true if powered flight was used and fuel should be spent
     */
    public abstract boolean handleFlight(Level level, Player player, ItemStack stack, boolean hasFuel, boolean powered,
                                         double thrusterSpeed, double fuelSpeed);

    /** 1.7's hoverpack brake: cancels the fall unless sneaking, and gives some air mobility once level. */
    public void hoverBrake(Player player) {
        Vec3 motion = player.getDeltaMovement();
        if (!player.isShiftKeyDown() || motion.y < -0.3) {
            double y = motion.y;
            if (y < -1) y += 0.2D;
            else if (y < -0.1) y += 0.1D;
            else if (y < 0) y = 0;
            double x = motion.x;
            double z = motion.z;
            if (y == 0) {
                Vec3 heading = new Vec3(-player.zza, 0, player.xxa).yRot((float) Math.toRadians(-player.getYRot() + 90));
                x += heading.x * 0.05;
                z += heading.z * 0.05;
            }
            player.setDeltaMovement(x, y, z);
        }
    }

    public void wingedGlide(Player player) {
        if (player.onGround() || player.getAbilities().flying) return;

        Vec3 vel = player.getDeltaMovement();
        Vec3 heading = facing(player, -90F);

        double velocity = vel.length();
        double glide = Mth.clamp((velocity - 0.2D) / 2D, 0D, 1D);
        double speedLimit = Math.max(heading.y, 0);

        double x = vel.x * (1D - glide) + heading.x * velocity * glide;
        double y = vel.y * (1D - glide) + heading.y * velocity * glide;
        double z = vel.z * (1D - glide) + heading.z * velocity * glide;

        player.setDeltaMovement(x / 0.925D, y / (0.95D + speedLimit * 0.15D), z / 0.925D);

        HbmPlayerProps.getData(player).wasFlying = true;
    }

    /** 1.7 {@code handleRotationRendering}: whether the client tilts the player along the glide while flying. */
    public boolean tiltsPlayer() {
        return false;
    }

    /** 1.7 {@code Vec3NT(0, 1, 0).rotateAroundZDeg(-pitch + offset).rotateAroundYDeg(-yaw + 90)}. */
    protected static Vec3 facing(Player player, float pitchOffset) {
        return tilted(player, -player.getXRot() + pitchOffset);
    }

    protected static Vec3 tilted(Player player, float zDegrees) {
        return new Vec3(0, 1, 0).zRot((float) Math.toRadians(zDegrees))
                .yRot((float) Math.toRadians(-player.getYRot() + 90));
    }

    protected static void push(Player player, Vec3 dir, double speed, boolean vertical) {
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(motion.x + dir.x * speed, motion.y + (vertical ? dir.y * speed : 0), motion.z + dir.z * speed);
    }
}
