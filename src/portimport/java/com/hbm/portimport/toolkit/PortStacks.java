package com.hbm.portimport.toolkit;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.golem.core.Ids;
import dev.golem.core.world.ItemStacks;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/** Continuum stacks as the running node saves them, built through Golem Core's own stack codec. */
public final class PortStacks {
    private PortStacks() {}

    /**
     * The saved stack of {@code count} {@code id} carrying {@code components} (26.1 component spelling), or null when
     * the item is not here or the components do not decode.
     */
    public static @Nullable CompoundTag write(String id, int count, JsonObject components, HolderLookup.Provider registries) {
        ItemStack stack = build(id, count, components, registries);
        return stack == null ? null : save(stack, registries);
    }

    /** The stack itself, for a hook that sets data through Continuum's own components; null as for {@link #write}. */
    public static @Nullable ItemStack build(String id, int count, JsonObject components, HolderLookup.Provider registries) {
        Item item = BuiltInRegistries.ITEM.get(Ids.parse(id));
        if (item == Items.AIR) return null;
        ItemStack stack = new ItemStack(item, Math.max(1, count));
        if (components.size() > 0) stack = ItemStacks.withComponents(stack, components, RegistryOps.create(JsonOps.INSTANCE, registries)).orElse(null);
        return stack;
    }

    /** A stack as the running node saves it; null when it does not encode. */
    public static @Nullable CompoundTag save(ItemStack stack, HolderLookup.Provider registries) {
        Tag saved = ItemStacks.optionalCodec().encodeStart(RegistryOps.create(NbtOps.INSTANCE, registries), stack).result().orElse(null);
        return saved instanceof CompoundTag compound ? compound : null;
    }

    /** A saved stack read back on the running node, the empty stack when it does not decode. */
    public static ItemStack read(CompoundTag saved, HolderLookup.Provider registries) {
        return ItemStacks.optionalCodec().parse(RegistryOps.create(NbtOps.INSTANCE, registries), saved).result().orElse(ItemStack.EMPTY);
    }
}
