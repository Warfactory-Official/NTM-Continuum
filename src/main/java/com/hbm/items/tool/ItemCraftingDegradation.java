package com.hbm.items.tool;

import dev.golem.core.world.CompatItem;
import dev.golem.core.world.Ingredients;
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
        return Ingredients.degraded(consumed);
    }
}
