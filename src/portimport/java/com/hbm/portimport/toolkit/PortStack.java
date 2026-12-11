package com.hbm.portimport.toolkit;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

/**
 * A port's saved item stack in either era's shape: 1.20.1 {@code {id, Count, tag}} or 1.21.1
 * {@code {id, count, components}}. Exactly one of {@code tag} and {@code components} may be set.
 */
public record PortStack(String id, int count, @Nullable CompoundTag tag, @Nullable CompoundTag components) {
    /** The stack in {@code saved}, or null when it holds none. A 1.21.1 stack that leaves out its count of 1 counts 1. */
    public static @Nullable PortStack read(CompoundTag saved) {
        String id = saved.getString("id");
        if (id.isEmpty() || id.equals("minecraft:air")) return null;
        if (saved.contains("Count")) return new PortStack(id, saved.getByte("Count"), saved.contains("tag", Tag.TAG_COMPOUND) ? saved.getCompound("tag") : null, null);
        int count = saved.contains("count") ? saved.getInt("count") : 1;
        return new PortStack(id, count, null, saved.contains("components", Tag.TAG_COMPOUND) ? saved.getCompound("components") : null);
    }

    /**
     * The value at {@code path}, dot-separated: in 1.20.1's {@code tag}, or in 1.21.1's {@code components}, whose first
     * segment is the component id ({@code hbmsntm:meta}, {@code minecraft:custom_data.energy}). Null when absent.
     */
    public @Nullable Tag data(String path) {
        CompoundTag root = tag != null ? tag : components;
        if (root == null) return null;
        String[] parts = path.split("\\.");
        Tag at = root;
        for (String part : parts) {
            if (!(at instanceof CompoundTag compound) || !compound.contains(part)) return null;
            at = compound.get(part);
        }
        return at;
    }
}
