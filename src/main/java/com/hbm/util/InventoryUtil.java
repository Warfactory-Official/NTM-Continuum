package com.hbm.util;

import com.hbm.inventory.NTMItemHandler;
import dev.golem.core.world.ItemStacks;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Player-inventory ingredient helpers, ported from the 1.12.2 {@code InventoryUtil} (only the members the
 * anvil needs so far; add more as content needs it). Works on the player's 36 main slots
 * through {@link dev.golem.core.data.Inventories#main}.
 */
public final class InventoryUtil {

    private InventoryUtil() {}

    /**
     * 1.7 {@code mergeItemStack}: vanilla's shift-click merge, except that a stack also tops up an occupied slot only if
     * the slot would accept it.
     */
    public static boolean mergeItemStack(List<Slot> slots, ItemStack stack, int start, int end, boolean reverse) {
        boolean success = false;
        if (stack.isStackable()) {
            for (int n = 0; n < end - start && !stack.isEmpty(); n++) {
                Slot slot = slots.get(reverse ? end - 1 - n : start + n);
                ItemStack current = slot.getItem();
                if (current.isEmpty() || !ItemStacks.sameItemAndData(stack, current)) continue;
                int max = Math.min(stack.getMaxStackSize(), slot.getMaxStackSize());
                if (!slot.mayPlace(stack.copyWithCount(Math.min(stack.getCount(), max)))) continue;
                int moved = Math.min(stack.getCount(), max - current.getCount());
                if (moved <= 0) continue;
                current.grow(moved);
                stack.shrink(moved);
                slot.setChanged();
                success = true;
            }
        }
        for (int n = 0; n < end - start && !stack.isEmpty(); n++) {
            Slot slot = slots.get(reverse ? end - 1 - n : start + n);
            if (slot.hasItem()) continue;
            int max = Math.min(stack.getMaxStackSize(), slot.getMaxStackSize());
            if (!slot.mayPlace(stack.copyWithCount(Math.min(stack.getCount(), max)))) continue;
            slot.set(stack.split(max));
            success = true;
        }
        return success;
    }

    /**
     * Inserts {@code stack} into machine-inventory slots {@code start..end} (inclusive), merging into
     * existing stacks first, then empty slots. Returns the remainder ({@link ItemStack#EMPTY} when fully
     * absorbed), the 1.12.2 {@code tryAddItemToInventory} (which returned null for "absorbed").
     */
    public static ItemStack tryAddItemToInventory(NTMItemHandler inventory, int start, int end, ItemStack stack) {
        ItemStack rest = stack;
        for (int i = start; i <= end && !rest.isEmpty(); i++) {
            rest = inventory.insertItem(i, rest, false);
        }
        return rest;
    }
}
