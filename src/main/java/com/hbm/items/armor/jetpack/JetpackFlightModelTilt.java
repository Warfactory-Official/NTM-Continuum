package com.hbm.items.armor.jetpack;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Helicopter controls: the thrust points where the wearer tilts their head. */
public class JetpackFlightModelTilt extends JetpackFlightModelBase {

    public static final JetpackFlightModelTilt INSTANCE = new JetpackFlightModelTilt();

    @Override
    public boolean handleFlight(Level level, Player player, ItemStack stack, boolean hasFuel, boolean powered,
                                double thrusterSpeed, double fuelSpeed) {
        if (!hasFuel || !powered) return false;
        push(player, facing(player, 0F), thrusterSpeed * fuelSpeed, true);
        return true;
    }
}
