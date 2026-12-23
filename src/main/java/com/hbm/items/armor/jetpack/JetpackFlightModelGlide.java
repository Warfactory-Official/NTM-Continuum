package com.hbm.items.armor.jetpack;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Unpowered gliding on wings. */
public class JetpackFlightModelGlide extends JetpackFlightModelBase {

    public static final JetpackFlightModelGlide INSTANCE = new JetpackFlightModelGlide();

    @Override
    public boolean handleFlight(Level level, Player player, ItemStack stack, boolean hasFuel, boolean powered,
                                double thrusterSpeed, double fuelSpeed) {
        wingedGlide(player);
        return false;
    }

    @Override
    public boolean tiltsPlayer() {
        return true;
    }
}
