package com.hbm.items.armor.jetpack;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Helicopter controls that hold altitude; the tilt is limited to 10 degrees. */
public class JetpackFlightModelTiltHover extends JetpackFlightModelBase {

    public static final JetpackFlightModelTiltHover INSTANCE = new JetpackFlightModelTiltHover();

    @Override
    public boolean handleFlight(Level level, Player player, ItemStack stack, boolean hasFuel, boolean powered,
                                double thrusterSpeed, double fuelSpeed) {
        if (!hasFuel || player.onGround()) return false;
        float pitchRange = 10F;
        push(player, tilted(player, Mth.clamp(-player.getXRot(), -pitchRange, pitchRange)), thrusterSpeed * fuelSpeed, powered);
        hoverBrake(player);
        return true;
    }
}
