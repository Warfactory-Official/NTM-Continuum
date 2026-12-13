package com.hbm.portimport.source.reinhardt;

import com.hbm.api.energymk2.IBatteryItem;
import com.hbm.inventory.FluidContainers;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.items.ModEntityItems;
import com.hbm.items.ModFluidNetItems;
import com.hbm.items.armor.ArmorFSBPowered;
import com.hbm.items.machine.ItemFluidIDMulti;
import com.hbm.items.machine.ItemFluidTank;
import com.hbm.items.machine.ItemRBMKRod;
import com.hbm.items.tool.ItemPipette;
import com.hbm.portimport.toolkit.ItemTable;
import com.hbm.portimport.toolkit.PortStack;
import com.hbm.tileentity.machine.storage.TileEntityCrateBase;
import com.mojang.serialization.DynamicOps;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * A port stack's data on Continuum's stack. The port keeps 1.7's NBT keys in {@code minecraft:custom_data}; each key
 * goes to the component or API Continuum reads it from. Vanilla components are copied. A key nothing takes is parked
 * with the stack's place, so nothing of the port's item data is dropped silently.
 */
final class ReinhardtStacks {
    private static final String CUSTOM_DATA = "minecraft:custom_data";
    /** Recomputed by Continuum's item. */
    private static final List<String> DERIVED = List.of("rbmkStateV2");

    private ReinhardtStacks() {}

    static void apply(ReinhardtCtx ctx, PortStack port, ItemStack stack, String where) {
        CompoundTag components = port.components();
        if (components == null) return;
        DynamicOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, ctx.registries);
        CompoundTag left = new CompoundTag();
        for (String key : components.getAllKeys()) {
            Tag value = components.get(key);
            if (key.equals(CUSTOM_DATA) || key.equals("minecraft:custom_model_data")) continue;
            if (key.startsWith("minecraft:")) {
                if (!set(stack, key, value, ops)) left.put(key, value.copy());
            } else if (!registered(ctx, stack, key, value, ops)) {
                left.put(key, value.copy());
            }
        }
        CompoundTag data = components.getCompound(CUSTOM_DATA).copy();
        ItemTable.Row row = ctx.tables.items.find(port);
        if (row != null) for (String path : row.match().keySet()) consume(data, path);
        if (!data.isEmpty()) custom(ctx, stack, data, ops, where);
        DERIVED.forEach(data::remove);
        if (!data.isEmpty()) left.put(CUSTOM_DATA, data);
        if (!left.isEmpty()) {
            ctx.park("stack_data", where, port.id(), left);
            ctx.report.count("stack values parked");
        }
    }

    /**
     * A disperser canister of a fluid 1.7 cannot disperse becomes a plain canister of it: 1.7 registers disperser
     * canisters for dispersable fluids only. The fluid is set by {@link #apply}.
     */
    static ItemStack canister(ReinhardtCtx ctx, PortStack port, ItemStack stack) {
        if (!stack.is(ModEntityItems.disperser_canister.get()) || port.components() == null) return stack;
        FluidType type = Machines.fluid(ctx, port.components().getCompound(CUSTOM_DATA).getString("fluid"));
        if (type == null || type.isDispersable() || !FluidContainers.hasCanister(type)) return stack;
        return new ItemStack(ModFluidNetItems.canister_full.get(), stack.getCount());
    }

    /** Removes a key the stack's table row matched on: it named the Continuum item. */
    private static void consume(CompoundTag data, String path) {
        if (path.startsWith(CUSTOM_DATA + ".")) data.remove(path.substring(CUSTOM_DATA.length() + 1));
    }

    /** The port's two registered components. */
    private static boolean registered(ReinhardtCtx ctx, ItemStack stack, String key, Tag value, DynamicOps<Tag> ops) {
        if (key.equals("reinhardtshbm:drone_type")) return ctx.tables.items.rows().containsKey(ReinhardtSource.NAMESPACE + ":drone");
        if (key.equals("reinhardtshbm:drone_link_origin") && value instanceof IntArrayTag)
            return set(stack, "hbm:drone_linker_position", value, ops);
        return false;
    }

    /** Converts the custom data keys Continuum has a place for, removing each one it took. */
    private static void custom(ReinhardtCtx ctx, ItemStack stack, CompoundTag data, DynamicOps<Tag> ops, String where) {
        String item = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        if (data.get("charge") instanceof NumericTag charge) {
            long he = charge.getAsLong(), max = -1;
            if (stack.getItem() instanceof IBatteryItem battery) {
                battery.setCharge(stack, he);
                max = battery.getMaxCharge(stack);
            } else if (stack.getItem() instanceof ArmorFSBPowered armor) {
                armor.setCharge(stack, he);
                max = armor.getMaxCharge(stack);
            }
            // an item Continuum keeps no charge on leaves it with the port's data; HE past its capacity stays there too
            if (max >= 0) {
                data.remove("charge");
                if (he > max) data.putLong("charge over capacity", he - max);
            }
        }
        if (data.contains("fluid", Tag.TAG_STRING)) fluid(ctx, stack, data);
        if (stack.getItem() instanceof ItemFluidIDMulti) {
            for (int i = 1; i <= 2; i++) {
                FluidType type = Machines.fluid(ctx, data.getString("fluid" + i));
                if (type == null) continue;
                ItemFluidIDMulti.setType(stack, type, i == 1);
                data.remove("fluid" + i);
            }
        }
        if (stack.getItem() instanceof ItemRBMKRod rod) rbmkRod(rod, stack, data, ops);
        take(data, "depletion", item.startsWith("hbm:pile_rod"), v -> set(stack, "hbm:pile_rod_depletion", DoubleTag.valueOf(((NumericTag) v).getAsDouble()), ops));
        take(data, "life", item.startsWith("hbm:rod_zirnox"), v -> set(stack, "hbm:zirnox_life", v, ops));
        take(data, "yield", item.startsWith("hbm:watz_pellet"), v -> set(stack, "hbm:watz_yield", DoubleTag.valueOf(((NumericTag) v).getAsDouble()), ops));
        if (item.equals("hbm:icf_pellet")) icf(stack, data, ops);
        take(data, "freq", true, v -> set(stack, "hbm:sat_frequency", v, ops));
        take(data, "jetpack_fuel", true, v -> set(stack, "hbm:jetpack_fuel", v, ops));
        take(data, "pins", true, v -> set(stack, "hbm:key_pins", v, ops));
        take(data, "fuel_amount", true, v -> set(stack, "hbm:tool_fuel", v, ops));
        take(data, "pool", true, v -> set(stack, "hbm:blueprint_pool", v, ops));
        if (data.contains("x") && data.contains("z") && data.contains("y")) {
            if (set(stack, "hbm:coordinate_position", new IntArrayTag(new int[]{data.getInt("x"), data.getInt("y"), data.getInt("z")}), ops)) {
                data.remove("x");
                data.remove("y");
                data.remove("z");
            }
        }
        take(data, "xCoord", true, v -> set(stack, "hbm:designator_x", v, ops));
        take(data, "zCoord", true, v -> set(stack, "hbm:designator_z", v, ops));
        if (data.contains("shell") && data.contains("filling") && data.contains("fuze")) grenade(stack, data, ops);
        if (data.contains("warhead") && data.contains("fuselage") && data.contains("thruster")) missile(ctx, stack, data, ops, where);
        contents(ctx, stack, data, "ntm_armor_mods", "mod_slot_", "hbm:armor_mods", 9, ops, where);
        contents(ctx, stack, data, "legacy_held_inventory", "slot_", item.equals("hbm:containment_box") ? "hbm:containment_box" : "hbm:plastic_bag", 0, ops, where);
        toolbox(ctx, stack, data, ops, where);
        if (data.contains("crate_data", Tag.TAG_COMPOUND)) crate(ctx, stack, data, where);
        if (data.contains("fluid_tank_data", Tag.TAG_COMPOUND)) carriedTank(ctx, stack, data, where);
    }

    /**
     * An RBMK rod. The port keeps depletion and xenon as 0..1 fractions; 1.7's {@code yield}/{@code core}/{@code hull}
     * (xenon 0..100) only on a rod it has not read since, and it leaves a stale {@code yield} behind after migrating.
     */
    private static void rbmkRod(ItemRBMKRod rod, ItemStack stack, CompoundTag data, DynamicOps<Tag> ops) {
        List<String> keys = List.of("depletion", "xenon", "coreHeat", "hullHeat", "yield", "core", "hull", "rbmkStateV2");
        if (keys.stream().noneMatch(data::contains)) return;
        boolean legacy = !data.getBoolean("rbmkStateV2") && (data.contains("yield") || data.contains("core") || data.contains("hull"));
        double full = rod.stats().yield();
        CompoundTag fuel = new CompoundTag();
        if (legacy) {
            fuel.putDouble("yield", data.contains("yield") ? data.getDouble("yield") : full);
            fuel.putDouble("xenon", data.getDouble("xenon"));
            fuel.putDouble("core", data.contains("core") ? data.getDouble("core") : 20);
            fuel.putDouble("hull", data.contains("hull") ? data.getDouble("hull") : 20);
        } else {
            fuel.putDouble("yield", full * (1 - Math.max(0, Math.min(1, data.getDouble("depletion")))));
            fuel.putDouble("xenon", data.getDouble("xenon") * 100);
            fuel.putDouble("core", data.contains("coreHeat") ? data.getDouble("coreHeat") : 20);
            fuel.putDouble("hull", data.contains("hullHeat") ? data.getDouble("hullHeat") : 20);
        }
        if (set(stack, "hbm:rbmk_fuel", fuel, ops)) keys.forEach(data::remove);
    }

    /** Takes {@code key} when {@code when} holds and {@code into} accepted its value. */
    private static void take(CompoundTag data, String key, boolean when, Predicate<Tag> into) {
        if (when && data.contains(key) && into.test(data.get(key))) data.remove(key);
    }

    /** A fluid container's or pipette's fluid ({@code fluid}, with the pipette's {@code fill}). */
    private static void fluid(ReinhardtCtx ctx, ItemStack stack, CompoundTag data) {
        FluidType type = Machines.fluid(ctx, data.getString("fluid"));
        if (type == null) return;
        if (stack.getItem() instanceof ItemPipette pipette) {
            pipette.setFill(stack, type, (short) Math.min(data.getInt("fill"), pipette.getCapacity(stack)));
            data.remove("fill");
            data.remove("capacity");
        } else if (stack.getItem() instanceof ItemFluidTank tank) {
            tank.setFluid(stack, type, tank.capacity);
        } else if (!set(stack, "hbm:fluid", StringTag.valueOf(type.getRegistryName()), RegistryOps.create(NbtOps.INSTANCE, ctx.registries))) {
            return;
        }
        data.remove("fluid");
    }

    /** An ICF pellet: its fuels by 1.7 ordinal, saved by name. */
    private static void icf(ItemStack stack, CompoundTag data, DynamicOps<Tag> ops) {
        String[] fuels = {"hydrogen", "deuterium", "tritium", "helium3", "helium4", "lithium", "beryllium", "boron", "carbon",
                "oxygen", "sodium", "chlorine", "calcium"};
        for (String key : List.of("type1", "type2")) {
            int i = data.getByte(key);
            if (i >= 0 && i < fuels.length && set(stack, "hbm:icf_" + key, StringTag.valueOf(fuels[i]), ops)) data.remove(key);
        }
        take(data, "depletion", true, v -> set(stack, "hbm:icf_depletion", LongTag.valueOf(((NumericTag) v).getAsLong()), ops));
        take(data, "muon", true, v -> set(stack, "hbm:icf_muon", ByteTag.valueOf(((NumericTag) v).getAsByte() != 0), ops));
    }

    private static void grenade(ItemStack stack, CompoundTag data, DynamicOps<Tag> ops) {
        CompoundTag grenade = new CompoundTag();
        for (String key : List.of("shell", "filling", "fuze", "extra")) if (data.contains(key)) grenade.put(key, data.get(key).copy());
        if (!set(stack, "hbm:grenade", grenade, ops)) return;
        for (String key : List.of("shell", "filling", "fuze", "extra")) data.remove(key);
    }

    /** A custom missile's parts, each an item of the port converted to Continuum's. */
    private static void missile(ReinhardtCtx ctx, ItemStack stack, CompoundTag data, DynamicOps<Tag> ops, String where) {
        CompoundTag parts = new CompoundTag();
        for (String key : List.of("chip", "warhead", "fuselage", "stability", "thruster")) {
            if (!data.contains(key, Tag.TAG_STRING) || data.getString(key).isEmpty()) continue;
            String to = ctx.tables.items.targetOf(ReinhardtSource.NAMESPACE + ":" + data.getString(key));
            if (to == null) return;
            parts.putString(key, to);
        }
        if (!set(stack, "hbm:missile_custom_parts", parts, ops)) return;
        for (String key : List.of("chip", "warhead", "fuselage", "stability", "thruster")) data.remove(key);
    }

    /** Stacks kept under {@code prefix<i>} in {@code key}, as an item-contents component of {@code size} slots (0: as many as needed). */
    private static void contents(ReinhardtCtx ctx, ItemStack stack, CompoundTag data, String key, String prefix, String component, int size,
                                 DynamicOps<Tag> ops, String where) {
        if (!data.contains(key, Tag.TAG_COMPOUND)) return;
        Map<Integer, ItemStack> found = slots(ctx, data.getCompound(key), prefix, where + " " + key);
        int n = size > 0 ? size : found.keySet().stream().mapToInt(i -> i + 1).max().orElse(0);
        List<ItemStack> list = new ArrayList<>(Collections.nCopies(n, ItemStack.EMPTY));
        found.forEach((slot, item) -> {
            if (slot < n) list.set(slot, item);
        });
        ListTag saved = new ListTag();
        for (ItemStack item : list) saved.add(item.isEmpty() ? new CompoundTag() : ctx.encode(item));
        if (set(stack, component, saved, ops)) data.remove(key);
    }

    private static void toolbox(ReinhardtCtx ctx, ItemStack stack, CompoundTag data, DynamicOps<Tag> ops, String where) {
        CompoundTag box = new CompoundTag();
        for (String key : List.copyOf(data.getAllKeys()))
            if (key.startsWith("toolbox_contents") && data.get(key) instanceof CompoundTag saved) box.put("slot_" + key.substring("toolbox_contents".length()), saved);
        if (box.isEmpty()) return;
        data.put("toolbox", box);
        contents(ctx, stack, data, "toolbox", "slot_", "hbm:toolbox", 0, ops, where);
        if (!data.contains("toolbox")) data.getAllKeys().removeIf(k -> k.startsWith("toolbox_contents"));
        else data.remove("toolbox");
    }

    /** Converted stacks by slot from compounds named {@code prefix<slot>}; parked ones are left out. */
    private static Map<Integer, ItemStack> slots(ReinhardtCtx ctx, CompoundTag holder, String prefix, String where) {
        Map<Integer, ItemStack> out = new TreeMap<>();
        for (String key : holder.getAllKeys()) {
            if (!key.startsWith(prefix) || !(holder.get(key) instanceof CompoundTag saved)) continue;
            int slot;
            try {
                slot = Integer.parseInt(key.substring(prefix.length()));
            } catch (NumberFormatException e) {
                // a key that only starts like a slot: left with the port's data
                continue;
            }
            ItemStack item = ctx.item(saved, where + " " + key);
            if (!item.isEmpty()) out.put(slot, item);
        }
        return out;
    }

    /** A crate item's contents, which Continuum keeps as the crate block entity's container. */
    private static void crate(ReinhardtCtx ctx, ItemStack stack, CompoundTag data, String where) {
        CompoundTag crate = data.getCompound("crate_data").copy();
        Map<Integer, ItemStack> found = slots(ctx, crate, "slot", where + " crate_data");
        crate.getAllKeys().removeIf(key -> key.matches("slot\\d+"));
        crateLock(stack, crate);
        int n = found.keySet().stream().mapToInt(i -> i + 1).max().orElse(0);
        List<ItemStack> list = new ArrayList<>(Collections.nCopies(n, ItemStack.EMPTY));
        found.forEach(list::set);
        stack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(list));
        if (crate.isEmpty()) data.remove("crate_data");
        else data.put("crate_data", crate);
    }

    /**
     * A locked crate's pins and spiders, carried the way Continuum's crate puts them on its item. An unlocked crate's
     * pins and a crate that cannot be picked are kept for the leftovers; their defaults are dropped.
     */
    private static void crateLock(ItemStack stack, CompoundTag crate) {
        BlockEntity be = Machines.create(NbtUtils.writeBlockState(Block.byItem(stack.getItem()).defaultBlockState()), BlockPos.ZERO);
        if (be instanceof TileEntityCrateBase box && (crate.getBoolean("isLocked") || crate.getBoolean("spiders"))) {
            if (crate.getBoolean("isLocked")) {
                box.setPins(crate.getInt("lock"));
                box.setMod(crate.contains("lockMod") ? crate.getDouble("lockMod") : 0.1D);
                box.lock();
                for (String key : List.of("lock", "isLocked", "lockMod")) crate.remove(key);
            }
            box.hasSpiders = crate.getBoolean("spiders");
            crate.remove("spiders");
            stack.applyComponents(box.collectComponents());
        }
        if (crate.getInt("lock") == 0) crate.remove("lock");
        if (!crate.getBoolean("isLocked")) crate.remove("isLocked");
        if (!crate.contains("lockMod") || crate.getDouble("lockMod") == 0.1D) crate.remove("lockMod");
        if (!crate.contains("cheesable") || crate.getBoolean("cheesable")) crate.remove("cheesable");
    }

    /** A steel barrel item's tank, carried the way Continuum's barrel puts it on its item. */
    private static void carriedTank(ReinhardtCtx ctx, ItemStack stack, CompoundTag data, String where) {
        CompoundTag held = data.getCompound("fluid_tank_data").copy();
        BlockEntity be = Machines.create(NbtUtils.writeBlockState(Block.byItem(stack.getItem()).defaultBlockState()), BlockPos.ZERO);
        if (be == null) return;
        Machines.fill(ctx, be, held, where);
        // Mode, Exploded and OnFire under Continuum's names; what it does not keep stays for the leftovers
        Machines.save(ctx, be, held);
        stack.applyComponents(be.collectComponents());
        held.getAllKeys().removeIf(key -> Machines.isDefault(held.get(key)));
        if (held.isEmpty()) data.remove("fluid_tank_data");
        else data.put("fluid_tank_data", held);
    }

    /** Sets a component by id from its saved value; false when there is no such component or the value does not decode. */
    static boolean set(ItemStack stack, String id, Tag value, DynamicOps<Tag> ops) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        DataComponentType<?> type = rl == null ? null : BuiltInRegistries.DATA_COMPONENT_TYPE.get(rl);
        return type != null && type.codec() != null && setTyped(stack, type, value, ops);
    }

    private static <T> boolean setTyped(ItemStack stack, DataComponentType<T> type, Tag value, DynamicOps<Tag> ops) {
        Optional<T> decoded;
        try {
            decoded = type.codec().parse(ops, value).result();
        } catch (RuntimeException e) {
            // an enum codec throws on a name Continuum lacks: the value stays with the port's data
            return false;
        }
        decoded.ifPresent(v -> stack.set(type, v));
        return decoded.isPresent();
    }
}
