package com.hbm.items.armor.jetpack;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Creative-style flight: holds altitude, climbs while the key is held. */
public class JetpackFlightModelStabilizerHover extends JetpackFlightModelBase {

    public static final JetpackFlightModelStabilizerHover INSTANCE = new JetpackFlightModelStabilizerHover();

    @Override
    public boolean handleFlight(Level level, Player player, ItemStack stack, boolean hasFuel, boolean powered,
                                double thrusterSpeed, double fuelSpeed) {
        if (!hasFuel || player.onGround()) return false;
        if (powered) {
            Vec3 motion = player.getDeltaMovement();
            player.setDeltaMovement(motion.x, motion.y + thrusterSpeed * fuelSpeed, motion.z);
        }
        hoverBrake(player);
        return true;
    }
}
