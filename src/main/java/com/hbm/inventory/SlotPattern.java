package com.hbm.inventory;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** 1.7 {@code SlotPattern}: a ghost slot that shows what it was given and never takes or gives items itself. */
public class SlotPattern extends Slot {

    protected boolean allowStackSize = false;

    public SlotPattern(Container container, int index, int x, int y) {
        super(container, index, x, y);
    }

    /** Keeps the count, for slots where it means an amount. */
    public SlotPattern allowStackSize() {
        this.allowStackSize = true;
        return this;
    }

    @Override
    public void set(ItemStack stack) {
        super.set(allowStackSize ? stack.copy() : stack.copyWithCount(1));
    }

    @Override
    public boolean mayPickup(Player player) {
        return false;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return false;
    }
}
