package com.hbm.portimport.source.reinhardt;

import com.hbm.api.energymk2.IEnergyHandlerMK2;
import com.hbm.api.fluidmk2.IFluidStandardReceiverMK2;
import com.hbm.api.fluidmk2.IFluidStandardSenderMK2;
import com.hbm.api.fluidmk2.IFluidUserMK2;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import com.hbm.portimport.target.Continuum;
import com.hbm.portimport.toolkit.IdTable;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.portimport.toolkit.Tables;
import com.hbm.tileentity.TileEntityLoadedBase;
import com.hbm.tileentity.TileEntityMachinePolluting;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CollectionTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.ShortTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Port block entities rebuilt as Continuum's own: a fresh block entity of the converted block takes the port's stacks
 * (slot for slot, both follow 1.7's layouts), energy and tanks through its own API, then any port key Continuum saves
 * under the same name and type, and is saved by its own code. Whatever it did not take is parked with the block's
 * position. Families whose keys differ add a {@link Family} that runs first.
 */
public final class Machines implements Tables.BlockEntityMapper {
    /** A family's own conversion, before the generic one; it removes the keys it takes from {@code port}. */
    interface Family {
        void apply(ReinhardtCtx ctx, CompoundTag port, BlockEntity be, String where);
    }

    /** Keys every block entity saves that are no machine state. */
    private static final Set<String> FRAME = Set.of("id", "x", "y", "z", "keepPacked", "components");
    private static final Pattern SLOT = Pattern.compile("[Ss]lot(\\d+)");
    private static final Pattern RECIPE = Pattern.compile("SelectedRecipe(\\d*)");
    private static final Pattern ROLE_TANK = Pattern.compile("(?i)(input|output)tank(\\d+)");
    private static final List<String> ENERGY = List.of("Power", "power", "energy", "EnergyStored");
    private static final String MUFFLED = "reinhardtshbm:muffled_machine";
    /** Where a family puts values under Continuum's own keys, laid over Continuum's save as they are. */
    static final String KNOWN = "hbm_import_known";
    private final @Nullable Family family;

    private Machines(@Nullable Family family) {
        this.family = family;
    }

    /** The generic mapper on every port block entity the tables convert, a family's where one is declared. */
    static void register(Tables tables) {
        for (Map.Entry<String, String> row : tables.blockEntities.rows().entrySet()) {
            String to = row.getValue();
            if (row.getKey().equals("*") || to.equals(IdTable.PARK)) continue;
            tables.mappers.put(row.getKey(), new Machines(Families.of(row.getKey())));
        }
    }

    @Override
    public @Nullable CompoundTag map(CompoundTag portBe, String continuumType, TableCtx ctx, String where) {
        return null;
    }

    @Override
    public @Nullable CompoundTag map(CompoundTag portBe, String continuumType, CompoundTag state, TableCtx tableCtx, String where) {
        ReinhardtCtx ctx = (ReinhardtCtx) tableCtx;
        CompoundTag port = portBe.copy();
        CompoundTag out;
        try {
            BlockEntity be = create(state, new BlockPos(portBe.getInt("x"), portBe.getInt("y"), portBe.getInt("z")));
            if (be == null) {
                ctx.report.line(where + ": " + state + " makes no block entity; the port's is kept in the leftovers");
                return null;
            }
            if (family != null) family.apply(ctx, port, be, where);
            Families.byTarget(ctx, port, be, where);
            fill(ctx, be, port, where);
            out = save(ctx, be, port);
        } catch (RuntimeException e) {
            // Continuum's block entity refused the values: the port's block entity is kept whole
            ctx.report.line(where + ": " + portBe.getString("id") + " could not be converted (" + e + "); kept in the leftovers");
            return null;
        }
        for (String key : FRAME) port.remove(key);
        port.getAllKeys().removeIf(key -> isDefault(port.get(key)));
        if (!port.isEmpty()) {
            ctx.park("block_entity_data", where, portBe.getString("id"), port);
            ctx.report.count("block entity values parked");
        }
        return out;
    }

    /** A value that holds nothing: zero, false, an empty string, list or compound. Continuum's fresh block entity starts there too. */
    static boolean isDefault(Tag tag) {
        if (tag instanceof NumericTag n) return n.getAsDouble() == 0D;
        if (tag instanceof CompoundTag c) return c.isEmpty();
        if (tag instanceof CollectionTag<?> c) return c.stream().allMatch(Machines::isDefault);
        return tag.getAsString().isEmpty();
    }

    /** Continuum's block entity for a converted block state, at {@code pos}, outside any level. */
    static @Nullable BlockEntity create(CompoundTag state, BlockPos pos) {
        BlockState block = Continuum.state(state);
        return block.getBlock() instanceof EntityBlock entity ? entity.newBlockEntity(pos, block) : null;
    }

    /** Puts the port's stacks, energy, tanks and muffler flag into {@code be}, removing the keys it took. */
    static void fill(ReinhardtCtx ctx, BlockEntity be, CompoundTag port, String where) {
        if (be instanceof Container container) stacks(ctx, container, port, where);
        if (be instanceof IEnergyHandlerMK2 energy) energy(ctx, energy, port, where);
        List<FluidTankNTM> all = new ArrayList<>();
        if (be instanceof IFluidUserMK2 user) all.addAll(List.of(user.getAllTanks()));
        // a polluting machine's smoke buffers are not among its tanks
        if (be instanceof TileEntityMachinePolluting polluting)
            for (FluidTankNTM smoke : polluting.getSmokeTanks()) if (!all.contains(smoke)) all.add(smoke);
        FluidTankNTM[] receiving = be instanceof IFluidStandardReceiverMK2 r ? r.getReceivingTanks() : null;
        FluidTankNTM[] sending = be instanceof IFluidStandardSenderMK2 s ? s.getSendingTanks() : null;
        if (!all.isEmpty()) tanks(ctx, all.toArray(new FluidTankNTM[0]), receiving, sending, port, where);
        CompoundTag attachments = port.getCompound("neoforge:attachments");
        if (attachments.contains(MUFFLED) && be instanceof TileEntityLoadedBase loaded) {
            loaded.setMuffled(attachments.getBoolean(MUFFLED));
            attachments.remove(MUFFLED);
        }
        // a machine that is not muffled holds nothing to keep
        if (!attachments.getBoolean(MUFFLED)) attachments.remove(MUFFLED);
        if (attachments.isEmpty()) port.remove("neoforge:attachments");
        recipes(port);
    }

    /** A machine's selected recipe (one per module), by 1.7's recipe name as Continuum's modules save it. */
    private static void recipes(CompoundTag port) {
        for (String key : List.copyOf(port.getAllKeys())) {
            Matcher m = RECIPE.matcher(key);
            if (!m.matches()) continue;
            String name = ReinhardtTables.recipes().get(port.getString(key));
            if (name == null) continue;
            if (!port.contains(KNOWN, Tag.TAG_COMPOUND)) port.put(KNOWN, new CompoundTag());
            port.getCompound(KNOWN).putString("recipe" + (m.group(1).isEmpty() ? "0" : m.group(1)), name);
            port.remove(key);
        }
    }

    private static void stacks(ReinhardtCtx ctx, Container container, CompoundTag port, String where) {
        for (String key : List.copyOf(port.getAllKeys())) {
            Matcher m = SLOT.matcher(key);
            if (m.matches() && port.get(key) instanceof CompoundTag saved) {
                put(ctx, container, Integer.parseInt(m.group(1)), saved, where + " " + key);
                port.remove(key);
            }
        }
        // a crate's or capsule's {slot<i>: stack} compound
        if (port.get("Items") instanceof CompoundTag slots) {
            for (String key : List.copyOf(slots.getAllKeys())) {
                if (!key.toLowerCase(Locale.ROOT).startsWith("slot") || !(slots.get(key) instanceof CompoundTag saved)) continue;
                try {
                    put(ctx, container, Integer.parseInt(key.substring(4)), saved, where + " Items." + key);
                    slots.remove(key);
                } catch (NumberFormatException e) {
                    // a key that only starts like a slot stays with the port's data
                }
            }
            // older releases keep the crate's lock beside its slots
            for (String key : List.copyOf(slots.getAllKeys())) if (!port.contains(key)) port.put(key, slots.get(key));
            port.remove("Items");
        }
        for (String key : List.of("Items", "items")) {
            if (!port.contains(key, Tag.TAG_LIST)) continue;
            ListTag list = port.getList(key, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag saved = list.getCompound(i);
                int slot = saved.get("Slot") instanceof NumericTag n ? n.getAsInt() : i;
                put(ctx, container, slot, saved, where + " " + key + "[" + slot + "]");
            }
            port.remove(key);
        }
    }

    /** One port stack into a Continuum slot; a stack with no slot of its own is parked. */
    static void put(ReinhardtCtx ctx, Container container, int slot, CompoundTag saved, String where) {
        CompoundTag stack = saved.copy();
        stack.remove("Slot");
        ItemStack item = ctx.item(stack, where);
        if (item.isEmpty()) return;
        if (slot < 0 || slot >= container.getContainerSize() || !container.getItem(slot).isEmpty()) {
            ctx.park("stack", where + " (no slot " + slot + ")", saved.getString("id"), ctx.encode(item));
            ctx.report.count("stacks parked");
            return;
        }
        container.setItem(slot, item);
    }

    private static void energy(ReinhardtCtx ctx, IEnergyHandlerMK2 energy, CompoundTag port, String where) {
        for (String key : ENERGY) {
            if (!(port.get(key) instanceof NumericTag value)) continue;
            long he = value.getAsLong();
            long max = energy.getMaxPower();
            energy.setPower(Math.max(0L, Math.min(he, max)));
            if (he > max) ctx.park("energy", where, "over capacity", port.get(key).copy());
            port.remove(key);
            port.remove("EnergyCapacity");
            return;
        }
    }

    /** A port tank as {@code HbmFluidTank} saves it: {type, amount, capacity, pressure}. */
    record PortTank(String key, String type, int amount) {}

    static List<PortTank> portTanks(CompoundTag port) {
        List<PortTank> out = new ArrayList<>();
        for (String key : port.getAllKeys()) {
            if (port.get(key) instanceof CompoundTag tank && tank.contains("type", Tag.TAG_STRING) && tank.contains("amount"))
                out.add(new PortTank(key, tank.getString("type"), tank.getInt("amount")));
        }
        out.sort(Comparator.comparingInt((PortTank t) -> rank(t.key)).thenComparing(PortTank::key));
        return out;
    }

    /** Inputs before others before outputs, the order 1.7's machines declare their tanks in. */
    private static int rank(String key) {
        String k = key.toLowerCase(Locale.ROOT);
        if (k.contains("output") || k.startsWith("out") || k.contains("steam") || k.contains("hot")) return 2;
        if (k.contains("input") || k.startsWith("in") || k.contains("water") || k.contains("cold") || k.contains("fuel")) return 0;
        return 1;
    }

    /**
     * Each port tank goes into the Continuum tank of its fluid, else the first untyped one; a fluid Continuum does not
     * know, or a tank with no place, is parked. A machine's {@code InputTank<i>} and {@code OutputTank<i>} keep their
     * role and position, an empty one too, since a recipe resets the input tanks it does not use.
     */
    static void tanks(ReinhardtCtx ctx, FluidTankNTM[] tanks, FluidTankNTM @Nullable [] receiving, FluidTankNTM @Nullable [] sending,
                      CompoundTag port, String where) {
        Set<FluidTankNTM> used = new HashSet<>();
        List<PortTank> all = portTanks(port);
        Map<String, FluidTankNTM> positional = new HashMap<>();
        for (PortTank tank : all) {
            Matcher m = ROLE_TANK.matcher(tank.key);
            FluidTankNTM[] group = group(tank.key, receiving, sending);
            if (group == null || !m.matches()) continue;
            int i = Integer.parseInt(m.group(2));
            if (i < group.length && used.add(group[i])) positional.put(tank.key, group[i]);
        }
        for (PortTank tank : all) {
            CompoundTag saved = port.getCompound(tank.key);
            port.remove(tank.key);
            FluidType type = fluid(ctx, tank.type);
            if (type == null) {
                ctx.park("tank", where + " " + tank.key, tank.type, saved);
                continue;
            }
            if (type == Fluids.NONE) continue;
            FluidTankNTM[] group = group(tank.key, receiving, sending);
            FluidTankNTM target = positional.get(tank.key);
            if (target != null && target.getTankType() != type && (target.getTankType() != Fluids.NONE || target.isStrict())) target = null;
            if (target == null) target = free(group != null ? group : tanks, used, type);
            if (target == null) {
                if (tank.amount > 0) ctx.park("tank", where + " " + tank.key + " (no tank for it)", tank.type, saved);
                continue;
            }
            used.add(target);
            target.setTankType(type);
            target.setFill(Math.min(tank.amount, target.getMaxFill()));
            if (tank.amount > target.getMaxFill()) ctx.park("tank", where + " " + tank.key + " (over capacity)", tank.type, saved);
        }
    }

    /** The machine's tanks of a port tank's role, or null when its key names none or the machine has no such side. */
    private static FluidTankNTM @Nullable [] group(String key, FluidTankNTM @Nullable [] receiving, FluidTankNTM @Nullable [] sending) {
        Matcher m = ROLE_TANK.matcher(key);
        if (!m.matches()) return null;
        return m.group(1).equalsIgnoreCase("input") ? receiving : sending;
    }

    /** An unused tank of {@code type}, else an unused untyped one. */
    private static @Nullable FluidTankNTM free(FluidTankNTM[] tanks, Set<FluidTankNTM> used, FluidType type) {
        for (FluidTankNTM t : tanks) if (!used.contains(t) && t.getTankType() == type) return t;
        for (FluidTankNTM t : tanks) if (!used.contains(t) && t.getTankType() == Fluids.NONE && !t.isStrict()) return t;
        return null;
    }

    /** {@code value} in the tag type of Continuum's {@code like}: a number of another width is converted; null when the shapes differ. */
    private static @Nullable Tag sameType(Tag value, Tag like) {
        if (value.getId() == like.getId()) return value.copy();
        if (!(value instanceof NumericTag n) || !(like instanceof NumericTag)) return null;
        return switch (like.getId()) {
            case Tag.TAG_BYTE -> ByteTag.valueOf(n.getAsByte());
            case Tag.TAG_SHORT -> ShortTag.valueOf(n.getAsShort());
            case Tag.TAG_INT -> IntTag.valueOf(n.getAsInt());
            case Tag.TAG_LONG -> LongTag.valueOf(n.getAsLong());
            case Tag.TAG_FLOAT -> FloatTag.valueOf(n.getAsFloat());
            case Tag.TAG_DOUBLE -> DoubleTag.valueOf(n.getAsDouble());
            default -> null;
        };
    }

    /** Continuum's key that differs from the port's only in case ({@code Progress}, {@code progress}), or null. */
    private static @Nullable String sameIgnoringCase(CompoundTag continuum, String key) {
        for (String own : continuum.getAllKeys()) if (own.equalsIgnoreCase(key)) return own;
        return null;
    }

    /** Continuum's fluid for a port fluid name; NONE for the port's empty tank, null when Continuum has none. */
    static @Nullable FluidType fluid(TableCtx ctx, String name) {
        if (name.isEmpty() || name.equalsIgnoreCase("none")) return Fluids.NONE;
        String to = ctx.tables.fluids.byName(name.toLowerCase(Locale.ROOT));
        if (to == null) return null;
        FluidType type = Fluids.byRegistryName(to);
        return type == Fluids.NONE && !to.equals("hbm:none") ? null : type;
    }

    /**
     * Continuum's save of {@code be}, then once more with every port key Continuum saves under the same name and tag
     * type laid over it, loaded and saved again by Continuum.
     */
    static CompoundTag save(TableCtx ctx, BlockEntity be, CompoundTag port) {
        CompoundTag out = be.saveWithId(ctx.registries);
        CompoundTag laid = out.copy();
        Set<String> taken = new HashSet<>();
        // keys a family knows Continuum reads although a fresh block entity leaves them out
        CompoundTag known = port.getCompound(KNOWN);
        port.remove(KNOWN);
        for (String key : known.getAllKeys()) laid.put(key, known.get(key).copy());
        for (String key : port.getAllKeys()) {
            if (FRAME.contains(key)) continue;
            String same = out.contains(key) ? key : sameIgnoringCase(out, key);
            if (same == null) continue;
            Tag value = sameType(port.get(key), out.get(same));
            if (value == null) continue;
            laid.put(same, value);
            taken.add(key);
        }
        if (taken.isEmpty() && known.isEmpty()) return out;
        try {
            be.loadWithComponents(laid, ctx.registries);
            CompoundTag again = be.saveWithId(ctx.registries);
            // a list or compound Continuum reads in another shape comes back empty: it stays with the port's data
            for (String key : taken) {
                Tag value = port.get(key);
                String same = again.contains(key) ? key : sameIgnoringCase(again, key);
                boolean emptied = (value instanceof CompoundTag || value instanceof CollectionTag<?>) && !isDefault(value)
                        && (same == null || isDefault(again.get(same)));
                if (!emptied) port.remove(key);
            }
            return again;
        } catch (RuntimeException e) {
            // a same-named key Continuum reads differently: those keys stay with the port's data
            ctx.report.line(be.getType() + " refused the port's values " + taken + known.getAllKeys() + ": " + e);
            for (String key : known.getAllKeys()) port.put(key, known.get(key));
            return out;
        }
    }
}
