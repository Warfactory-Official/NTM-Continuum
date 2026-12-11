package com.hbm.portimport.toolkit;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;

/** Inventory lists whose entries carry their slot ({@code Slot}, a byte in vanilla, an int in Forge's item handlers). */
public final class Slots {
    private Slots() {}

    /**
     * Moves each entry to {@code to[slot]}; an entry whose slot is out of range or maps to -1 goes into {@code dropped}.
     * The slot keeps its tag type.
     */
    public static ListTag remap(ListTag items, int[] to, ListTag dropped) {
        ListTag out = new ListTag();
        for (Tag t : items) {
            CompoundTag item = ((CompoundTag) t).copy();
            int slot = item.get("Slot") instanceof NumericTag number ? number.getAsInt() : -1;
            int target = slot >= 0 && slot < to.length ? to[slot] : -1;
            if (target < 0) {
                dropped.add(item);
                continue;
            }
            if (item.getTagType("Slot") == Tag.TAG_INT) item.putInt("Slot", target);
            else item.putByte("Slot", (byte) target);
            out.add(item);
        }
        return out;
    }
}
