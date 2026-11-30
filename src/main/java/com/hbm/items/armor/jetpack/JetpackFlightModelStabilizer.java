package com.hbm.items.armor.jetpack;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Straight up while the key is held. 1.7 spends fuel here even when the tank is empty. */
public class JetpackFlightModelStabilizer extends JetpackFlightModelBase {

    public static final JetpackFlightModelStabilizer INSTANCE = new JetpackFlightModelStabilizer();

    @Override
    public boolean handleFlight(Level level, Player player, ItemStack stack, boolean hasFuel, boolean powered,
                                double thrusterSpeed, double fuelSpeed) {
        if (!powered) return false;
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(motion.x, motion.y + thrusterSpeed * fuelSpeed, motion.z);
        return true;
    }
}
