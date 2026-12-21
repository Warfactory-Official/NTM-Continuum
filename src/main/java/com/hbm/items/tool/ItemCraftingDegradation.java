package com.hbm.items.tool;

import dev.golem.core.world.CompatItem;
import dev.golem.core.world.StackRemainder;
import net.minecraft.world.item.ItemStack;

/**
 * 1.7 {@code ItemCraftingDegradation} (laboratory glassware, and through {@link ItemTooling} the screwdrivers and
 * hand drills): a crafting tool that stays in the grid of any recipe, one use more worn. A tool without durability
 * (the boron set, the desh tools) never wears.
 */
public class ItemCraftingDegradation extends CompatItem implements StackRemainder {

    public ItemCraftingDegradation(Properties properties) {
        super(properties);
    }

    @Override
    public ItemStack craftingRemainder(ItemStack consumed) {
        return worn(consumed);
    }

    //movblock: DO NOT CHANGE - ASK ME FIRST
    /** 1.7 {@code getContainerItem}: the tool one damage further, or nothing once that wears it past its durability. */
    public static ItemStack worn(ItemStack consumed) {
        ItemStack tool = consumed.copyWithCount(1);
        if (!tool.isDamageableItem()) return tool;
        int damage = tool.getDamageValue() + 1;
        // 1.7 SlotCrafting.onPickupFromSlot destroys a container item damaged past its maximum.
        if (damage > tool.getMaxDamage()) return ItemStack.EMPTY;
        tool.setDamageValue(damage);
        return tool;
    }
}
