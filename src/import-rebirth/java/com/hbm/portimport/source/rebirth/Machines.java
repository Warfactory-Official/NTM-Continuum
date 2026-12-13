package com.hbm.portimport.source.rebirth;

import com.hbm.Constants;
import com.hbm.api.energymk2.IEnergyHandlerMK2;
import com.hbm.api.fluidmk2.IFluidUserMK2;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import com.hbm.inventory.material.NTMMaterial;
import com.hbm.portimport.engine.NbtDiff;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.tileentity.machine.TileEntityCrucible;
import com.hbm.tileentity.machine.TileEntityMachineArcFurnaceLarge;
import dev.golem.core.registry.BlockEntities;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Rebirth's block entities into Continuum's. Rebirth saves 1.7's keys and slot layout, so most data copies by name:
 * its inventory list becomes Continuum's {@code inventory.Items}, numeric tank fluids and material ids become names,
 * {@code Energy.Power} becomes {@code power}. The result is loaded into a fresh Continuum block entity and saved again;
 * the tanks only in {@code hbm_fluids} and the energy are set on it there. Whatever that save does not keep is parked.
 */
final class Machines {
    /** 1.7's last FluidType number (TITANIUM_TETRACHLORIDE). */
    private static final int LAST_17_FLUID = 156;
    /** The converted block's state, for the mapper; set by {@link RebirthChunks} around each block entity. */
    static final ThreadLocal<BlockState> STATE = new ThreadLocal<>();
    /** Engine and vanilla keys, never compared. */
    private static final Set<String> META = Set.of("id", "x", "y", "z", "keepPacked", "ForgeData", "ForgeCaps");
    /** A crane's sides, which {@link CraneSides} moved into the block state. */
    private static final Set<String> CRANE_SIDES = Set.of("inputSide", "CraneOutputOverride");
    /** Inventory keys Rebirth writes, each a slot list or a compound holding one. */
    private static final List<String> INVENTORIES = List.of("items", "Items", "Inventory", "inventory", "heaterItems", "outgasserItems");
    /** Rebirth keys whose 1.7 name Continuum reads instead, for the bedrock ore deposit. */
    private static final Map<String, String> RENAMES = Map.of("required_fluid", "fluid", "required_fluid_amount", "amount");
    /**
     * Rebirth's one RBMK column block entity names every column's tanks apart; Continuum's column types use 1.7's names.
     * By Continuum block entity type, tank prefix to tank prefix.
     */
    private static final Map<String, Map<String, String>> TANK_RENAMES = Map.of(
            "hbm:rbmk_heater", Map.of("heater_feed", "feed", "heater_output", "steam"),
            "hbm:rbmk_cooler", Map.of("t0", "cold", "t1", "hot"),
            "hbm:machine_crystallizer", Map.of("tank", "tankNew"),
            "hbm:machine_pump_electric", Map.of("0", "water"),
            "hbm:machine_pump_steam", Map.of("0", "water", "1", "steam", "2", "lps"));
    /** Keys Rebirth spells otherwise, by Continuum block entity type: the blast door leaf names its door as 1.7's dummy does. */
    private static final Map<String, Map<String, String>> KEY_RENAMES = Map.of(
            "hbm:blast_door_dummy", Map.of("targetX", "tx", "targetY", "ty", "targetZ", "tz"));
    /** Tanks of pseudo fluids (the gas centrifuge's uranium hexafluoride stages), saved by their own names on both sides. */
    private static final Set<String> PSEUDO_TANKS = Set.of("inputTank", "outputTank");
    /** 1.7's RBMK automatic control rod curves, in their saved number's order. */
    private static final List<String> RBMK_FUNCTIONS = List.of("LINEAR", "QUAD_UP", "QUAD_DOWN");
    /** Rebirth-only display flags whose false is Continuum's only state. */
    private static final Set<String> FALSE_FLAGS = Set.of("tilted");

    /** Types whose check failed, each logged once. */
    private static final Set<String> UNCHECKED = ConcurrentHashMap.newKeySet();

    private Machines() {}

    static @Nullable CompoundTag map(CompoundTag port, String type, TableCtx ctx, String where) {
        BlockState state = STATE.get();
        if (state == null) return null;
        return convert(port, state, ctx, where);
    }

    /** One Rebirth block entity as {@code state}'s Continuum block entity saves it; null when it has none. */
    static @Nullable CompoundTag convert(CompoundTag port, BlockState state, TableCtx ctx, String where) {
        if (!(state.getBlock() instanceof EntityBlock entityBlock)) return null;
        BlockPos pos = new BlockPos(port.getInt("x"), port.getInt("y"), port.getInt("z"));
        BlockEntity fresh = entityBlock.newBlockEntity(pos, state);
        if (fresh == null) return null;
        CompoundTag shape = BlockEntities.saveWithoutMetadata(fresh, ctx.registries);
        Set<String> consumed = new HashSet<>(META);
        if (port.getString("id").equals(RebirthSource.MOD + ":crane_logistics")) consumed.addAll(CRANE_SIDES);
        if (PileCore.is(port.getString("id"))) consumed.addAll(PileCore.KEYS);
        CompoundTag out = new CompoundTag();

        ListTag items = inventory(port, consumed, ctx, where);
        // an RBMK fuel column's rod: Continuum keeps it in the column's one slot
        if (port.get("rod") instanceof CompoundTag rod && rod.contains("id")) {
            CompoundTag stack = rod.copy();
            stack.putByte("Slot", (byte) 0);
            if (items == null) items = new ListTag();
            items.add(stack);
            consumed.add("rod");
        }
        long power = Math.max(port.getCompound("Energy").getLong("Power"), port.get("power") instanceof NumericTag n ? n.getAsLong() : 0);
        consumed.add("Energy");
        CompoundTag fluids = port.getCompound("hbm_fluids");
        consumed.add("hbm_fluids");

        for (String key : port.getAllKeys()) {
            if (consumed.contains(key)) continue;
            Tag value = port.get(key);
            if (FALSE_FLAGS.contains(key) && value instanceof NumericTag flag) {
                consumed.add(key);
                if (flag.getAsByte() != 0) ctx.park("block_entity_field", where + " " + key, port.getString("id"), value.copy());
                continue;
            }
            Tag copy = value.copy();
            if (copy instanceof CompoundTag c && c.contains("id") && c.contains("Count")) {
                copy = ctx.stack(c, where + " " + key);
                if (copy == null) continue;
            } else if (ctx instanceof RebirthCtx rebirth) {
                rebirth.nested(copy, where + " " + key);
            }
            out.put(RENAMES.getOrDefault(key, key), copy);
        }
        Map<String, String> tankNames = TANK_RENAMES.getOrDefault(typeId(fresh), Map.of());
        for (Map.Entry<String, String> e : tankNames.entrySet())
            for (String suffix : List.of("", "_max", "_type", "_p")) {
                Tag value = out.get(e.getKey() + suffix);
                if (value == null) continue;
                out.put(e.getValue() + suffix, value);
                out.remove(e.getKey() + suffix);
            }
        KEY_RENAMES.getOrDefault(typeId(fresh), Map.of()).forEach((from, to) -> {
            Tag value = out.get(from);
            if (value == null) return;
            out.put(to, value);
            out.remove(from);
        });
        if (out.get("function") instanceof NumericTag function && typeId(fresh).equals("hbm:rbmk_control_auto")) {
            int i = function.getAsInt();
            if (i >= 0 && i < RBMK_FUNCTIONS.size()) out.putString("function", RBMK_FUNCTIONS.get(i));
        }
        if (port.get("required_fluid") instanceof StringTag acid) {
            FluidType fluid = fluid(acid, null, ctx);
            if (fluid != null) {
                Fluids.write(out, "fluid", fluid);
            } else {
                ctx.park("block_entity_field", where + " required_fluid", port.getString("id"), acid.copy());
                out.remove("fluid");
                out.remove("amount");
            }
        }
        if (typeId(fresh).equals("hbm:furnace_steel") && out.get("steelProgress") instanceof IntArrayTag progress) {
            // Rebirth's one furnace block entity keeps the steel furnace's three slots apart from the iron furnace's one
            if (out.get("progress") instanceof NumericTag single && single.getAsInt() != 0)
                ctx.park("block_entity_field", where + " progress", port.getString("id"), single.copy());
            out.put("progress", progress);
            out.remove("steelProgress");
        }
        tanks(out, port, ctx, where);
        typedFluid(out, ctx, where);
        material(out, shape, ctx, where);
        moltenStacks(out, fresh, ctx, where);
        if (PileCore.is(port.getString("id"))) PileCore.convert(port, out, ctx, where);
        LegacyFields.convert(out, shape, power, typeId(fresh), ctx, where, port.getString("id"));
        if (items != null) placeItems(out, shape, items, ctx, where);
        Map<String, Tag> narrowed = NbtDiff.conformNumbers(out, shape);
        narrowed.forEach((path, original) -> ctx.park("block_entity_field", where + " " + path, port.getString("id"), original));

        CompoundTag saved;
        long kept;
        try {
            CompoundTag load = out.copy();
            // the load reads the type from the data
            load.putString("id", typeId(fresh));
            BlockEntity be = BlockEntities.load(pos, state, load, ctx.registries);
            if (be == null) throw new IllegalStateException("Continuum refused the data");
            // an RBMK column's hbm_fluids lists every column type's tanks; its own keys hold the ones it uses
            if (!port.getString("id").equals(RebirthSource.MOD + ":rbmk_column")) hbmFluids(be, fluids, ctx, where, port.getString("id"));
            if (power > 0 && be instanceof IEnergyHandlerMK2 energy && energy.getPower() == 0)
                energy.setPower(Math.min(power, energy.getMaxPower()));
            saved = BlockEntities.saveWithoutMetadata(be, ctx.registries);
            kept = be instanceof IEnergyHandlerMK2 energy ? energy.getPower() : 0;
            if (saved.get("power") instanceof StringTag big) kept = new BigInteger(big.getAsString()).min(BigInteger.valueOf(Long.MAX_VALUE)).longValue();
        } catch (RuntimeException e) {
            // a block entity whose load or save needs a level: kept as written, counted as unchecked
            ctx.report.count("block entities not checked");
            if (UNCHECKED.add(port.getString("id"))) Constants.LOG.warn("Rebirth import: {} could not be checked", port.getString("id"), e);
            if (!fluids.isEmpty()) ctx.park("tank", where + " hbm_fluids", port.getString("id"), fluids.copy());
            parkEnergy(power, out.getLong("power"), ctx, where, port.getString("id"));
            out.putString("id", typeId(fresh));
            return out;
        }
        Map<String, Tag> lost = NbtDiff.withoutDefaults(NbtDiff.lost(out, saved, consumed), shape);
        dropRepresentedTanks(lost, out, saved);
        dropEmptyTanks(lost, out);
        lost.forEach((path, value) -> ctx.park("block_entity_field", where + " " + path, port.getString("id"), value));
        if (!lost.isEmpty()) ctx.report.count("block entity fields parked", lost.size());
        parkEnergy(power, Math.max(kept, saved.getLong("power")), ctx, where, port.getString("id"));
        saved.putString("id", typeId(fresh));
        return saved;
    }

    /**
     * A tank Rebirth saved under its own key that Continuum names differently is also in {@code hbm_fluids}, which filled
     * Continuum's tank: when a saved tank holds the same fluid and amount, the own-key copy is not lost.
     */
    private static void dropRepresentedTanks(Map<String, Tag> lost, CompoundTag out, CompoundTag saved) {
        List<String> savedTanks = savedTanks(saved);
        for (String key : List.copyOf(lost.keySet())) {
            String tank = key;
            for (String suffix : List.of("_type", "_max", "_p")) if (key.endsWith(suffix)) tank = key.substring(0, key.length() - suffix.length());
            if (!(out.get(tank + "_type") instanceof StringTag type)) continue;
            if (savedTanks.contains(type.getAsString() + "@" + out.getInt(tank))) lost.remove(key);
        }
    }

    /** An empty tank's type, size and pressure: a tank holding nothing loses nothing. */
    private static void dropEmptyTanks(Map<String, Tag> lost, CompoundTag out) {
        for (String key : List.copyOf(lost.keySet())) {
            for (String suffix : List.of("_type", "_max", "_p")) {
                if (!key.endsWith(suffix)) continue;
                String tank = key.substring(0, key.length() - suffix.length());
                if (out.get(tank) instanceof NumericTag fill && fill.getAsInt() == 0) lost.remove(key);
            }
        }
    }

    /** Every tank in a save as {@code fluid@fill}. */
    private static List<String> savedTanks(CompoundTag saved) {
        List<String> tanks = new ArrayList<>();
        for (String key : saved.getAllKeys()) {
            if (!key.endsWith("_type") || !(saved.get(key) instanceof StringTag)) continue;
            String tank = key.substring(0, key.length() - "_type".length());
            tanks.add(saved.getString(key) + "@" + saved.getInt(tank));
        }
        return tanks;
    }

    /** Energy Continuum did not take (a machine that stores none, or less than Rebirth's): the port's whole value. */
    private static void parkEnergy(long power, long kept, TableCtx ctx, String where, String id) {
        if (power <= kept) return;
        CompoundTag energy = new CompoundTag();
        energy.putLong("Power", power);
        energy.putLong("kept", kept);
        ctx.park("block_entity_field", where + " Energy", id, energy);
    }

    private static String typeId(BlockEntity be) {
        return BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType()).toString();
    }

    /**
     * Rebirth's slot list, under any of its keys, as vanilla slot entries; null when it has none. Some classes write the
     * same list under two keys: an equal second copy is dropped, a different one parked.
     */
    private static @Nullable ListTag inventory(CompoundTag port, Set<String> consumed, TableCtx ctx, String where) {
        ListTag first = null;
        for (String key : INVENTORIES) {
            Tag t = port.get(key);
            ListTag list = null;
            if (t instanceof ListTag l) list = l;
            else if (t instanceof CompoundTag c) {
                for (String inner : List.of("items", "Items")) if (c.get(inner) instanceof ListTag l) list = l;
            }
            if (list == null) continue;
            consumed.add(key);
            ListTag out = new ListTag();
            for (Tag e : list) {
                if (!(e instanceof CompoundTag entry)) continue;
                CompoundTag stack = entry.copy();
                if (stack.contains("slot")) {
                    stack.putByte("Slot", (byte) stack.getInt("slot"));
                    stack.remove("slot");
                }
                out.add(stack);
            }
            if (first == null || first.isEmpty()) first = out;
            else if (out.isEmpty()) continue;
            else if (!new HashSet<>(first).equals(new HashSet<>(out))) ctx.park("inventory", where + " " + key, port.getString("id"), t.copy());
        }
        return first;
    }

    /** Every stack goes where the fresh block entity keeps its slots; a slot past its size is parked. */
    private static void placeItems(CompoundTag out, CompoundTag shape, ListTag items, TableCtx ctx, String where) {
        int size = slotCount(shape);
        ListTag kept = new ListTag();
        for (Tag t : items) {
            CompoundTag stack = (CompoundTag) t;
            int slot = stack.getByte("Slot") & 255;
            CompoundTag converted = ctx.stack(stack, where + " slot " + slot);
            if (converted == null) continue;
            if (size >= 0 && slot >= size) {
                ctx.park("stack", where + " slot " + slot + " (no such slot)", converted.getString("id"), converted);
                continue;
            }
            kept.add(converted);
        }
        if (shape.contains("inventory", Tag.TAG_COMPOUND)) {
            CompoundTag inv = new CompoundTag();
            inv.put("Items", kept);
            out.put("inventory", inv);
        } else if (shape.contains("Items", Tag.TAG_LIST) || !kept.isEmpty() && !shape.contains("items")) {
            out.put("Items", kept);
        } else {
            out.put("items", kept);
        }
    }

    /** Continuum's slot count from a fresh save: only known where the list is saved with every slot. */
    private static int slotCount(CompoundTag shape) {
        CompoundTag inv = shape.getCompound("inventory");
        if (inv.contains("Size")) return inv.getInt("Size");
        return -1;
    }

    /** Every 1.7 tank triple ({@code k}, {@code k_max}, {@code k_type}) with the fluid by Continuum's name. */
    private static void tanks(CompoundTag out, CompoundTag port, TableCtx ctx, String where) {
        for (String key : List.copyOf(out.getAllKeys())) {
            if (!key.endsWith("_type") || key.equals("_type")) continue;
            String tank = key.substring(0, key.length() - "_type".length());
            if (!(out.get(tank) instanceof NumericTag) || !out.contains(tank + "_max") || PSEUDO_TANKS.contains(tank)) continue;
            FluidType fluid = fluid(out.get(key), out.get(tank + "_type_id"), ctx);
            out.remove(tank + "_type_id");
            if (fluid == null) {
                CompoundTag kept = new CompoundTag();
                for (String part : List.of(tank, tank + "_max", tank + "_type", tank + "_p")) {
                    if (out.contains(part)) kept.put(part, out.get(part));
                    out.remove(part);
                }
                ctx.park("tank", where + " " + tank, port.getString("id"), kept);
                continue;
            }
            Fluids.write(out, key, fluid);
        }
    }

    /** A fluid duct's {@code type} (name) and {@code type_id} (number). */
    private static void typedFluid(CompoundTag out, TableCtx ctx, String where) {
        if (!out.contains("type_id") || !(out.get("type") instanceof StringTag)) return;
        FluidType fluid = fluid(out.get("type"), out.get("type_id"), ctx);
        out.remove("type_id");
        if (fluid == null) {
            ctx.park("block_entity_field", where + " type", out.getString("type"), out.get("type").copy());
            out.remove("type");
        } else {
            Fluids.write(out, "type", fluid);
        }
    }

    /** A foundry part's {@code type}, 1.7's material id, by Continuum's material name. */
    private static void material(CompoundTag out, CompoundTag shape, TableCtx ctx, String where) {
        if (!(out.get("type") instanceof NumericTag id) || !out.contains("amount") || shape.get("type") instanceof NumericTag) return;
        NTMMaterial mat = RebirthSource.material(id.getAsInt());
        out.remove("type");
        if (mat == null) {
            if (id.getAsInt() >= 0) ctx.park("material", where + " type", Integer.toString(id.getAsInt()), id.copy());
            return;
        }
        out.putString("type", mat.name);
    }

    /**
     * Molten metal lists, {@code {mat: number, name, amount}} in 1.7's quanta as in Rebirth: the crucible's recipe and
     * waste stacks by material name, the arc furnace's liquids as Continuum's {@code count}, {@code m<i>}, {@code a<i>}.
     */
    private static void moltenStacks(CompoundTag out, BlockEntity fresh, TableCtx ctx, String where) {
        if (fresh instanceof TileEntityCrucible) {
            for (String key : List.of("rec", "was")) if (out.get(key) instanceof ListTag list) out.put(key, molten(list, ctx, where + " " + key));
        } else if (fresh instanceof TileEntityMachineArcFurnaceLarge && out.get("liquids") instanceof ListTag list) {
            ListTag named = molten(list, ctx, where + " liquids");
            out.remove("liquids");
            out.putInt("count", named.size());
            for (int i = 0; i < named.size(); i++) {
                out.putString("m" + i, named.getCompound(i).getString("mat"));
                out.putInt("a" + i, named.getCompound(i).getInt("amount"));
            }
        }
    }

    /** Each entry by Continuum's material name; one whose number names none is parked. */
    private static ListTag molten(ListTag list, TableCtx ctx, String where) {
        ListTag out = new ListTag();
        for (Tag t : list) {
            CompoundTag entry = (CompoundTag) t;
            NTMMaterial mat = RebirthSource.material(entry.getInt("mat"));
            if (mat == null) {
                ctx.park("material", where, entry.getString("name"), entry.copy());
                continue;
            }
            CompoundTag named = new CompoundTag();
            named.putString("mat", mat.name);
            named.putInt("amount", entry.getInt("amount"));
            out.add(named);
        }
        return out;
    }

    /**
     * A fluid saved by Rebirth: its name (upper case) or number, by the port's fluid table, else by 1.7's own name or
     * number, which Rebirth keeps for every fluid it took from 1.7. A custom fluid of Rebirth's config is null.
     */
    static @Nullable FluidType fluid(@Nullable Tag type, @Nullable Tag typeId, TableCtx ctx) {
        String name = null;
        if (type instanceof NumericTag n) name = ctx.tables.fluids.byId(ctx.portVersion, n.getAsInt());
        else if (type instanceof StringTag s) name = ctx.tables.fluids.byName(s.getAsString());
        if (name == null && typeId instanceof NumericTag n) name = ctx.tables.fluids.byId(ctx.portVersion, n.getAsInt());
        if (name != null) return name.equals("park") ? null : Fluids.byRegistryNameExact(name);
        // only 1.7's own numbers: a Rebirth custom fluid (157 and up) would meet whatever Continuum registered next
        Tag number = type instanceof NumericTag ? type : typeId;
        if (number instanceof NumericTag n) {
            if (n.getAsInt() < 0 || n.getAsInt() > LAST_17_FLUID) return null;
            FluidType legacy = Fluids.byLegacyId(n.getAsInt());
            return legacy == Fluids.NONE && n.getAsInt() != 0 || legacy.isForeign() ? null : legacy;
        }
        if (type instanceof StringTag s) {
            FluidType legacy = Fluids.fromName(s.getAsString());
            return legacy == Fluids.NONE && !s.getAsString().equals("NONE") ? null : legacy;
        }
        return null;
    }

    /**
     * Rebirth also writes every tank as {@code hbm_fluids.tank_<i>} in its tank order, which is 1.7's; a Continuum tank
     * left empty by the machine's own keys takes tank {@code i}. What fits no tank is parked.
     */
    private static void hbmFluids(BlockEntity be, CompoundTag fluids, TableCtx ctx, String where, String id) {
        if (fluids.isEmpty()) return;
        FluidTankNTM[] tanks = be instanceof IFluidUserMK2 user ? user.getAllTanks() : new FluidTankNTM[0];
        // tanks the machine's own keys filled; an hbm_fluids entry equal to one of them is that tank again
        List<FluidTankNTM> loaded = new ArrayList<>();
        for (FluidTankNTM tank : tanks) if (tank != null && tank.getFill() > 0) loaded.add(tank);
        // a machine that is no fluid user still saves its tanks by 1.7's keys
        List<String> saved = tanks.length == 0 ? savedTanks(BlockEntities.saveWithoutMetadata(be, ctx.registries)) : new ArrayList<>();
        for (int i = 0; fluids.contains("tank_" + i); i++) {
            String key = "tank_" + i;
            int fill = fluids.getInt(key);
            FluidType fluid = fluid(fluids.get(key + "_type"), fluids.get(key + "_type_id"), ctx);
            // an empty tank carries only a type: nothing of it is lost
            if (fill <= 0) continue;
            FluidTankNTM same = null;
            for (FluidTankNTM t : loaded) if (t.getFill() == fill && t.getTankType() == fluid) same = t;
            if (same != null) {
                loaded.remove(same);
                continue;
            }
            if (fluid != null && saved.remove(fluid.getRegistryName() + "@" + fill)) continue;
            FluidTankNTM tank = i < tanks.length ? tanks[i] : null;
            if (tank != null && fluid != null && tank.getFill() == 0) {
                if (tank.getTankType() != fluid) tank.setTankType(fluid);
                tank.setFill(Math.min(fill, tank.getMaxFill()));
                if (fill > tank.getMaxFill()) ctx.park("tank", where + " hbm_fluids." + key + " (overfull)", id, fluids.copy());
                continue;
            }
            CompoundTag kept = new CompoundTag();
            for (String part : List.of(key, key + "_max", key + "_type", key + "_p")) if (fluids.contains(part)) kept.put(part, fluids.get(part).copy());
            ctx.park("tank", where + " hbm_fluids." + key, id, kept);
        }
    }
}
