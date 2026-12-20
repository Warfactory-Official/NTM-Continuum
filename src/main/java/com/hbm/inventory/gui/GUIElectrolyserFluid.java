package com.hbm.inventory.gui;

import com.hbm.inventory.container.ContainerMachineElectrolyser;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** 1.7 {@code GUIElectrolyserFluid}: the fluid tab, a screen of its own because recipe areas are declared per screen class. */
public final class GUIElectrolyserFluid extends GUIMachineElectrolyser {

    public GUIElectrolyserFluid(ContainerMachineElectrolyser menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }
}
