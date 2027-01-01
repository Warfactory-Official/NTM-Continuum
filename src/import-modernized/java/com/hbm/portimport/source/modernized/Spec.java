package com.hbm.portimport.source.modernized;

import com.google.gson.JsonParseException;
import com.hbm.api.energymk2.IEnergyHandlerMK2;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.portimport.Era;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.material.MaterialShapes;
import com.hbm.inventory.material.NTMMaterial;
import com.hbm.portimport.toolkit.Slots;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import dev.golem.core.registry.BlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.ShortTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * How one port block entity type becomes Continuum's: its stacks moved to Continuum's slots, its energy, tanks and
 * settings written under Continuum's keys, then loaded and saved by Continuum's own block entity. What that round trip
 * does not keep, and every port key the spec does not read, goes to the leftovers.
 */
final class Spec {
    /** Edits a fresh Continuum block entity before its first save, through its own fields. */
    interface Prepare {
        void apply(ModernizedCtx ctx, CompoundTag port, BlockEntity fresh, Set<String> used, String where);
    }

    /** Keys every port machine writes that Continuum derives again: capacity and the energy-delta sampling. */
    private static final Set<String> DERIVED = Set.of("id", "x", "y", "z", "keepPacked", "capacity", "lastEnergy", "energyDelta");

    private record Field(String from, String to, byte type, @Nullable String[] names) {}

    private record TankMap(List<String> refs, String to) {}

    private record StackField(String from, String to) {}

    final String port;
    private @Nullable int[] slots;
    private String inventory = "inventory";
    private boolean hasInventory = true;
    private @Nullable String power;
    private final List<TankMap> tanks = new ArrayList<>();
    private final List<Field> fields = new ArrayList<>();
    private final Set<String> derived = new HashSet<>(DERIVED);
    private final List<Prepare> prepare = new ArrayList<>();
    private final List<StackField> stackFields = new ArrayList<>();
    private final List<Consumer<CompoundTag>> reshape = new ArrayList<>();

    Spec(String port) {
        this.port = port;
    }

    /** {@code to[i]} is the Continuum slot of port slot {@code i}, -1 parks it; without a call slots keep their index. */
    Spec slots(int... to) {
        slots = to;
        return this;
    }

    /** Port slots {@code from..from+count-1} go to {@code to..}, any other port slot is parked. */
    Spec range(int size, int[]... runs) {
        int[] map = new int[size];
        Arrays.fill(map, -1);
        for (int[] run : runs) for (int i = 0; i < run[2]; i++) map[run[0] + i] = run[1] + i;
        slots = map;
        return this;
    }

    /** The port keeps its stacks under this key ({@code ""}: a root {@code Items} list). */
    Spec inventory(String key) {
        inventory = key;
        return this;
    }

    /** Continuum's block entity keeps no stacks: every port stack is parked. */
    Spec noInventory() {
        hasInventory = false;
        return this;
    }

    /** Port {@code energy} (HE) is Continuum's {@code key}. */
    Spec power(String key) {
        power = key;
        return this;
    }

    Spec power() {
        return power("power");
    }

    /**
     * A port tank written as Continuum's tank {@code to}; {@code refs} are tried in order: {@code p:x} keys
     * {@code x_amount}/{@code x_type}, {@code c:x} a fluid-stack compound, {@code n:X/x} a compound holding the
     * {@code x_} keys, {@code v:x=fluid} a bare number of millibuckets of that fluid. The first that exists wins, so
     * older saves can list their own spelling after it.
     */
    Spec tank(String to, String... refs) {
        tanks.add(new TankMap(List.of(refs), to));
        return this;
    }

    /**
     * A setting: {@code type} is {@code b}oolean, {@code B}yte, {@code s}hort, {@code i}nt, {@code l}ong, {@code f}loat,
     * {@code d}ouble, {@code S}tring, {@code F}luid (a port fluid id saved as Continuum's), {@code M}aterial (a port
     * material name saved as Continuum's), {@code q}uanta (a port material amount in 1.7's quanta, the rest parked; parked
     * whole when the spec's material did not convert) or {@code N}ame (a JSON text component as its plain text).
     */
    Spec field(String from, String to, char type) {
        fields.add(new Field(from, to, (byte) type, null));
        return this;
    }

    /**
     * A port ordinal saved as Continuum's value {@code values[ordinal]}: an enum name ({@code type} {@code S}) or a number
     * in Continuum's own numbering ({@code s}, {@code i}). An ordinal past the table is lost.
     */
    Spec ordinal(String from, String to, char type, String... values) {
        fields.add(new Field(from, to, (byte) type, values));
        return this;
    }

    /** Port keys that hold nothing Continuum lacks: animation state, caches the machine rebuilds. */
    Spec derived(String... keys) {
        derived.addAll(List.of(keys));
        return this;
    }

    /** A single saved stack under {@code from}, converted and written under {@code to}. */
    Spec stack(String from, String to) {
        stackFields.add(new StackField(from, to));
        return this;
    }

    /** Rewrites a copy of the port's data into the shape the rest of the spec reads, such as a lone stack into a slot. */
    Spec reshape(Consumer<CompoundTag> step) {
        reshape.add(step);
        return this;
    }

    Spec prepare(Prepare step) {
        prepare.add(step);
        return this;
    }

    /** Continuum's block entity for {@code port}, or null when it cannot be built (the caller parks the port's). */
    @Nullable CompoundTag map(ModernizedCtx ctx, CompoundTag saved, String type, BlockState state, BlockPos pos, String where) {
        CompoundTag portBe = saved.copy();
        for (Consumer<CompoundTag> step : reshape) step.accept(portBe);
        BlockEntityType<?> beType = BuiltInRegistries.BLOCK_ENTITY_TYPE.get(ResourceLocation.tryParse(type));
        if (beType == null) return null;
        BlockEntity fresh = beType.create(pos, state);
        if (fresh == null) return null;
        Set<String> used = new HashSet<>(derived);
        Map<String, Tag> lost = new LinkedHashMap<>();
        for (Prepare step : prepare) step.apply(ctx, portBe, fresh, used, where);
        CompoundTag tag = BlockEntities.saveWithoutMetadata(fresh, ctx.registries);
        tag.putString("id", type);

        ListTag written = stacks(ctx, portBe, tag, used, where);
        if (power != null && portBe.get("energy") instanceof NumericTag energy) {
            used.add("energy");
            long he = energy.getAsLong(), max = fresh instanceof IEnergyHandlerMK2 handler ? handler.getMaxPower() : Long.MAX_VALUE;
            if (he > max) lost.put("energy over Continuum's capacity " + max, LongTag.valueOf(he - max));
            tag.putLong(power, Math.min(he, max));
        }
        for (TankMap map : tanks) tank(ctx, portBe, tag, map, used, lost);
        for (StackField field : stackFields) {
            if (!portBe.contains(field.from, Tag.TAG_COMPOUND)) continue;
            used.add(field.from);
            CompoundTag converted = ctx.stack(portBe.getCompound(field.from), where + " " + field.from);
            if (converted != null) tag.put(field.to, converted);
        }
        // an amount whose material Continuum lacks would let any metal pour onto it
        boolean typeless = fields.stream().anyMatch(f -> f.type == 'M' && (!portBe.contains(f.from) || material(portBe.get(f.from)) == null));
        for (Field field : fields) {
            Tag value = portBe.get(field.from);
            if (value == null) continue;
            used.add(field.from);
            // the port saves -1 for an unset choice, which Continuum spells by leaving the key out
            if (field.names != null && value instanceof NumericTag n && n.getAsInt() == -1) continue;
            if (field.type == 'q' && typeless) {
                if (!empty(value)) lost.put(field.from, value);
                continue;
            }
            if (field.type == 'q' && value instanceof NumericTag n) {
                int quanta = Machines.quanta(n.getAsInt());
                int rest = n.getAsInt() - quanta * Machines.PORT_PER_INGOT / MaterialShapes.INGOT.quantity;
                if (rest > 0) lost.put(field.from + " remainder", IntTag.valueOf(rest));
                tag.putInt(field.to, quanta);
                continue;
            }
            Tag cast = field.type == 'M' ? material(value) : field.type == 'F' ? fluid(ctx, value) : field.type == 'N' ? name(ctx, value)
                    : field.names == null ? cast(value, field.type) : ordinal(value, field);
            if (cast == null) lost.put(field.from, value);
            else tag.put(field.to, cast);
        }

        BlockEntity loaded = BlockEntities.load(pos, state, tag.copy(), ctx.registries);
        if (loaded == null) return null;
        CompoundTag out = BlockEntities.saveWithoutMetadata(loaded, ctx.registries);
        out.putString("id", type);
        // what Continuum's own load and save kept of what was written
        for (Field field : fields) {
            if (tag.contains(field.to) && !same(tag.get(field.to), out.get(field.to))) lost.put(field.from, portBe.get(field.from));
        }
        if (power != null && tag.contains(power) && out.getLong(power) != tag.getLong(power)) lost.put("energy", portBe.get("energy"));
        for (TankMap map : tanks) {
            if (tag.contains(map.to) && out.getInt(map.to) != tag.getInt(map.to)) lost.put("tank " + map.to, tankOf(portBe, map));
        }
        if (written != null) keptStacks(ctx, written, out, where, port);

        CompoundTag rest = new CompoundTag();
        // an empty value is what Continuum assumes when a key is absent: nothing to keep
        for (String key : portBe.getAllKeys()) if (!used.contains(key) && !empty(portBe.get(key))) rest.put(key, portBe.get(key).copy());
        lost.forEach((key, value) -> {
            if (value != null) rest.put(key, value.copy());
        });
        if (!rest.isEmpty()) {
            ctx.park("block_entity_data", where, port, rest);
            ctx.report.count("block entity values parked", rest.size());
        }
        return out;
    }

    /** Converts and places the port's stacks; the stacks written, or null when none were. */
    private @Nullable ListTag stacks(ModernizedCtx ctx, CompoundTag portBe, CompoundTag tag, Set<String> used, String where) {
        ListTag items;
        if (inventory.isEmpty()) {
            items = portBe.getList("Items", Tag.TAG_COMPOUND);
            used.add("Items");
        } else {
            if (!portBe.contains(inventory, Tag.TAG_COMPOUND)) return null;
            items = portBe.getCompound(inventory).getList("Items", Tag.TAG_COMPOUND);
            used.add(inventory);
        }
        if (items.isEmpty()) return null;
        ListTag dropped = new ListTag();
        ListTag placed = slots == null ? items.copy() : Slots.remap(items, slots, dropped);
        if (!hasInventory) {
            dropped.addAll(placed);
            placed = new ListTag();
        }
        for (Tag t : dropped) {
            CompoundTag stack = (CompoundTag) t;
            ctx.park("stack", where + " slot " + stack.get("Slot") + " (no Continuum slot in " + port + ")", stack.getString("id"), stack);
            ctx.report.count("stacks parked");
        }
        ListTag out = new ListTag();
        for (Tag t : placed) {
            CompoundTag converted = ctx.stack((CompoundTag) t, where);
            if (converted == null) continue;
            converted.putByte("Slot", (byte) ((CompoundTag) t).getInt("Slot"));
            out.add(converted);
        }
        CompoundTag inv = tag.getCompound("inventory");
        inv.put("Items", out);
        tag.put("inventory", inv);
        return out;
    }

    /** Stacks Continuum dropped on load (a slot past its inventory) go to the leftovers. */
    private static void keptStacks(ModernizedCtx ctx, ListTag written, CompoundTag out, String where, String port) {
        Set<Integer> kept = new HashSet<>();
        for (Tag t : out.getCompound("inventory").getList("Items", Tag.TAG_COMPOUND)) kept.add(((CompoundTag) t).getInt("Slot"));
        for (Tag t : written) {
            CompoundTag stack = (CompoundTag) t;
            if (kept.contains(stack.getInt("Slot"))) continue;
            ctx.park("stack", where + " slot " + stack.getInt("Slot") + " (dropped by Continuum's load of " + port + ")", stack.getString("id"), stack);
            ctx.report.count("stacks parked");
        }
    }

    private void tank(ModernizedCtx ctx, CompoundTag portBe, CompoundTag tag, TankMap map, Set<String> used, Map<String, Tag> lost) {
        for (String ref : map.refs) {
            String[] read = readTank(portBe, ref, used);
            if (read == null) continue;
            FluidType fluid = ctx.fluid(read[0]);
            int amount = Integer.parseInt(read[1]);
            int max = tag.getInt(map.to + "_max");
            if (fluid == null || !tag.contains(map.to + "_max")) {
                lost.put("tank " + ref, tankOf(portBe, map));
                return;
            }
            if (amount > max) lost.put("tank " + ref + " over Continuum's capacity " + max, IntTag.valueOf(amount - max));
            tag.putInt(map.to, fluid == Fluids.NONE ? 0 : Math.min(amount, max));
            Fluids.write(tag, map.to + "_type", fluid);
            return;
        }
    }

    /** {fluid id, amount} of a port tank, marking its keys used; null when the port has no such tank. */
    private static @Nullable String[] readTank(CompoundTag be, String ref, Set<String> used) {
        String key = ref.substring(2);
        switch (ref.charAt(0)) {
            case 'p' -> {
                if (be.contains(key, Tag.TAG_COMPOUND)) return readCompoundTank(be, key, used);
                if (!be.contains(key + "_amount") && !be.contains(key + "_type")) return null;
                for (String s : List.of("", "_amount", "_max", "_type", "_p")) used.add(key + s);
                int amount = be.getInt(be.contains(key + "_amount") ? key + "_amount" : key);
                return new String[]{be.getString(key + "_type"), String.valueOf(amount)};
            }
            case 'c' -> {
                return readCompoundTank(be, key, used);
            }
            case 'v' -> {
                String[] parts = key.split("=");
                if (!(be.get(parts[0]) instanceof NumericTag n)) return null;
                used.add(parts[0]);
                return new String[]{parts[1], String.valueOf(n.getAsInt())};
            }
            default -> {
                String[] parts = key.split("/");
                if (!be.contains(parts[0], Tag.TAG_COMPOUND)) return null;
                used.add(parts[0]);
                CompoundTag inner = be.getCompound(parts[0]);
                return new String[]{inner.getString(parts[1] + "_type"), String.valueOf(inner.getInt(parts[1] + "_amount"))};
            }
        }
    }

    private static @Nullable String[] readCompoundTank(CompoundTag be, String key, Set<String> used) {
        if (!be.contains(key, Tag.TAG_COMPOUND)) return null;
        used.add(key);
        CompoundTag tank = be.getCompound(key);
        CompoundTag stack = tank.getCompound("Fluid");
        if (stack.contains("id", Tag.TAG_STRING))
            return new String[]{stack.getString("id"), String.valueOf(stack.getInt("amount"))};
        String fluid = tank.getString("FluidName");
        if (fluid.isEmpty() || fluid.equals("minecraft:empty")) fluid = tank.getString("ConformedFluid");
        return new String[]{fluid, String.valueOf(tank.getInt("Amount"))};
    }

    private static @Nullable Tag tankOf(CompoundTag be, TankMap map) {
        CompoundTag out = new CompoundTag();
        for (String ref : map.refs) {
            String key = ref.substring(2).split("[/=]")[0];
            for (String k : be.getAllKeys()) if (k.equals(key) || k.startsWith(key + "_")) out.put(k, be.get(k).copy());
        }
        return out.isEmpty() ? null : out;
    }

    private static @Nullable Tag material(Tag value) {
        NTMMaterial mat = value instanceof StringTag ? Machines.material(value.getAsString()) : null;
        return mat == null ? null : StringTag.valueOf(mat.name);
    }

    private static @Nullable Tag name(ModernizedCtx ctx, Tag value) {
        if (!(value instanceof StringTag json)) return null;
        try {
            Component name = Era.CURRENT.readComponent(json.getAsString(), ctx.registries);
            return name == null ? null : StringTag.valueOf(name.getString());
        } catch (JsonParseException e) {
            // not a text component: the port's value is parked
            return null;
        }
    }

    private static @Nullable Tag fluid(ModernizedCtx ctx, Tag value) {
        FluidType fluid = value instanceof StringTag ? ctx.fluid(value.getAsString()) : null;
        if (fluid == null) return null;
        CompoundTag holder = new CompoundTag();
        Fluids.write(holder, "f", fluid);
        return holder.get("f");
    }

    private static @Nullable Tag ordinal(Tag value, Field field) {
        if (!(value instanceof NumericTag n) || n.getAsInt() < 0 || n.getAsInt() >= field.names.length) return null;
        String name = field.names[n.getAsInt()];
        return field.type == 'S' ? StringTag.valueOf(name) : cast(IntTag.valueOf(Integer.parseInt(name)), field.type);
    }

    static @Nullable Tag cast(Tag value, byte type) {
        if (type == 'S') return value instanceof StringTag ? value.copy() : null;
        if (!(value instanceof NumericTag n)) return null;
        return switch (type) {
            case 'b' -> ByteTag.valueOf(n.getAsByte() != 0);
            case 'B' -> ByteTag.valueOf(n.getAsByte());
            case 's' -> ShortTag.valueOf(n.getAsShort());
            case 'i' -> IntTag.valueOf(n.getAsInt());
            case 'l' -> LongTag.valueOf(n.getAsLong());
            case 'f' -> FloatTag.valueOf(n.getAsFloat());
            default -> DoubleTag.valueOf(n.getAsDouble());
        };
    }

    private static boolean empty(Tag tag) {
        if (tag instanceof NumericTag n) return n.getAsDouble() == 0;
        if (tag instanceof CompoundTag c) return c.isEmpty();
        if (tag instanceof ListTag l) return l.isEmpty();
        String s = tag.getAsString();
        return s.isEmpty() || s.equals("minecraft:empty") || s.equals("none") || s.equals("hbm_m:none");
    }

    private static boolean same(Tag a, @Nullable Tag b) {
        if (b == null) return false;
        if (a instanceof NumericTag na && b instanceof NumericTag nb) return na.getAsDouble() == nb.getAsDouble();
        // Continuum saves enum names in lower case and reads them in any
        if (a instanceof StringTag sa && b instanceof StringTag sb) return sa.getAsString().equalsIgnoreCase(sb.getAsString());
        return a.equals(b);
    }
}
