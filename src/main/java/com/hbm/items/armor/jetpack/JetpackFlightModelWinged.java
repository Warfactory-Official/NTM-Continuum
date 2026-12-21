package com.hbm.items.armor.jetpack;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Powered gliding: thrust along the view, then the wing glide. */
public class JetpackFlightModelWinged extends JetpackFlightModelBase {

    public static final JetpackFlightModelWinged INSTANCE = new JetpackFlightModelWinged();

    @Override
    public boolean handleFlight(Level level, Player player, ItemStack stack, boolean hasFuel, boolean powered,
                                double thrusterSpeed, double fuelSpeed) {
        if (!hasFuel || !powered) {
            wingedGlide(player);
            return false;
        }
        push(player, facing(player, -90F), thrusterSpeed * fuelSpeed, true);
        wingedGlide(player);
        return true;
    }

    @Override
    public boolean tiltsPlayer() {
        return true;
    }
}
