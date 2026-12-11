package com.hbm.portimport.source.reinhardt;

import com.hbm.api.energymk2.IEnergyHandlerMK2.ConnectionPriority;
import com.hbm.blocks.generic.BlockBobble;
import com.hbm.blocks.generic.BlockDynamicSlag;
import com.hbm.blocks.generic.BlockLoot;
import com.hbm.blocks.generic.BlockPlushie;
import com.hbm.blocks.generic.BlockSnowglobe;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.material.Mats;
import com.hbm.tileentity.deco.TileEntityBobble;
import com.hbm.tileentity.deco.TileEntityPlushie;
import com.hbm.tileentity.deco.TileEntitySnowglobe;
import com.hbm.tileentity.deco.TileEntityTrinket;
import com.hbm.tileentity.machine.TileEntityCrucible;
import com.hbm.tileentity.machine.TileEntityFireboxBase;
import com.hbm.tileentity.machine.TileEntityFoundryBase;
import com.hbm.tileentity.machine.TileEntityHeaterHeatex;
import com.hbm.tileentity.machine.TileEntityHeaterOilburner;
import com.hbm.tileentity.machine.TileEntityForceField;
import com.hbm.tileentity.machine.TileEntityMachineMiningLaser;
import com.hbm.tileentity.machine.TileEntityMachineRadarNT;
import com.hbm.tileentity.machine.TileEntityMachineTeleporter;
import com.hbm.tileentity.machine.rbmk.BlockEntityRBMKBoiler;
import com.hbm.tileentity.machine.storage.TileEntityBatteryBase;
import com.hbm.tileentity.machine.storage.TileEntityBatteryREDD;
import com.hbm.tileentity.network.TileEntityFluidPump;
import com.hbm.tileentity.network.TileEntityPylonBase;
import com.hbm.util.SavedIds;
import java.math.BigInteger;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Port block entities whose values Continuum keeps under other names or shapes, by port block-entity id. Each family
 * renames or reshapes the port's keys in place, before the generic conversion, which then finds them under
 * Continuum's names.
 */
final class Families {
    static final String LIDS = "rbmk_lids";
    private static final Map<String, Machines.Family> FAMILIES = new HashMap<>();
    /** The port's RBMK lids, 1.7's {@code LidType}, as Continuum's block state. */
    private static final Map<String, String> LIDS_BY_NAME = Map.of("NONE", "none", "NORMAL", "concrete", "GLASS", "glass");
    private static final String[] COLORS = {"red", "yellow", "green", "blue", "purple"};
    private static final String[] STEAM = {"steam", "hotsteam", "superhotsteam", "ultrahotsteam"};

    static {
        FAMILIES.put(ReinhardtSource.NAMESPACE + ":ore_bedrock_block", Families::bedrockOre);
        FAMILIES.put(ReinhardtSource.NAMESPACE + ":mass_storage", Families::massStorage);
        for (String id : List.of("fluid_barrel", "fluid_tank", "machine_bat9000", "machine_bigasstank")) FAMILIES.put(ReinhardtSource.NAMESPACE + ":" + id, Families::tankMode);
        for (String id : List.of("fluid_pipe", "pipe_anchor")) FAMILIES.put(ReinhardtSource.NAMESPACE + ":" + id, Families::duct);
        // 1.7's siren keeps its cassette in slot 0
        FAMILIES.put(ReinhardtSource.NAMESPACE + ":machine_siren", (ctx, port, be, where) -> named(port, "Track", 0));
        // 1.7's microwave slots: input, output, battery
        FAMILIES.put(ReinhardtSource.NAMESPACE + ":machine_microwave", (ctx, port, be, where) -> named(port, "Input", 0, "Output", 1, "Battery", 2));
        // 1.7's electric furnace slots: battery, input, output, upgrade
        FAMILIES.put(ReinhardtSource.NAMESPACE + ":machine_electric_furnace", (ctx, port, be, where) -> named(port, "Battery", 0, "Input", 1, "Output", 2, "Upgrade", 3));
        // 1.7's blast furnace slots: fuel, two inputs, output, byproduct; the port's container slots have no place
        FAMILIES.put(ReinhardtSource.NAMESPACE + ":machine_blast_furnace", (ctx, port, be, where) -> named(port, "FuelStack", 0, "UpperInput", 1,
                "LowerInput", 2, "Output", 3, "Byproduct", 4));
        // a casting block's installed mold and finished cast
        FAMILIES.put(ReinhardtSource.NAMESPACE + ":foundry_casting", (ctx, port, be, where) -> named(port, "Mold", 0, "Output", 1));
        FAMILIES.put(ReinhardtSource.NAMESPACE + ":machine_conveyor_press", (ctx, port, be, where) -> named(port, "Stamp", 0));
        for (String id : List.of("rbmk_component", "rbmk_fuel_rod", "rbmk_control_rod", "rbmk_boiler", "rbmk_heater", "rbmk_cooler",
                "rbmk_outgasser", "rbmk_storage", "rbmk_loader", "rbmk_autoloader", "rbmk_passive_column", "rbmk_steam_port",
                "rbmk_console", "rbmk_display", "rbmk_mini_panel", "rbmk_crane_console"))
            FAMILIES.put(ReinhardtSource.NAMESPACE + ":" + id, Families::rbmk);
    }

    private Families() {}

    static @Nullable Machines.Family of(String portType) {
        return FAMILIES.get(portType);
    }

    /** Values whose shape follows Continuum's block entity class rather than the port's id. */
    static void byTarget(ReinhardtCtx ctx, CompoundTag port, BlockEntity be, String where) {
        if (be instanceof TileEntityBobble trinket) trinket(port, trinket, BOBBLES, BlockBobble.BobbleType.values());
        else if (be instanceof TileEntityPlushie trinket) trinket(port, trinket, PLUSHIES, BlockPlushie.PlushieType.values());
        else if (be instanceof TileEntitySnowglobe trinket) trinket(port, trinket, SNOWGLOBES, BlockSnowglobe.SnowglobeType.values());
        else if (be instanceof TileEntityPylonBase) pylon(port);
        else if (be instanceof TileEntityCrucible) crucible(port);
        else if (be instanceof TileEntityFoundryBase) foundry(port);
        else if (be instanceof BlockDynamicSlag.TileEntitySlag) slag(port);
        else if (be instanceof TileEntityFireboxBase) named(port, "FuelA", 0, "FuelB", 1);
        else if (be instanceof TileEntityHeaterHeatex) named(port, "FluidIdentifier", 0);
        else if (be instanceof TileEntityHeaterOilburner) named(port, "FuelA", 0, "FuelB", 1, "FluidIdentifier", 2, "OilburnerUpgrade", 3);
        else if (be instanceof TileEntityBatteryBase) battery(port);
        else if (be instanceof TileEntityFluidPump) pump(port);
        else if (be instanceof TileEntityMachineRadarNT) renames(port, "radar_scan_missiles", "scanMissiles", "radar_scan_shells", "scanShells",
                "radar_scan_players", "scanPlayers", "radar_smart_mode", "smartMode", "radar_red_mode", "redMode", "radar_show_map", "showMap");
        else if (be instanceof TileEntityForceField) renames(port, "forcefield_health", "health", "forcefield_max_health", "maxHealth",
                "forcefield_cooldown", "cooldown", "forcefield_radius", "radius", "forcefield_on", "isOn", "forcefield_blink", "blink");
        else if (be instanceof TileEntityMachineMiningLaser) renames(port, "Enabled", "isOn");
        else if (be instanceof TileEntityMachineTeleporter) teleporter(port);
        else if (be instanceof BlockLoot.TileEntityLoot pile) loot(ctx, port, pile, where);
        if (be instanceof TileEntityBatteryREDD && port.get("power") instanceof ByteArrayTag power) {
            // the REDD's BigInteger, as the port's bytes and Continuum's decimal string
            known(port).putString("power", new BigInteger(power.getAsByteArray()).toString());
            port.remove("power");
            port.remove("delta");
        }
    }

    /** Port keys renamed to Continuum's; {@link Machines} then takes each in Continuum's tag type. */
    private static void renames(CompoundTag port, String... pairs) {
        for (int i = 0; i < pairs.length; i += 2) rename(port, pairs[i], pairs[i + 1]);
    }

    /** The teleporter's link, which Continuum still reads from 1.7's {@code x1/y1/z1/dim}. */
    private static void teleporter(CompoundTag port) {
        if (!port.contains("teleporter_target_y") || port.getInt("teleporter_target_y") == -1) {
            // unlinked: the port's -1 coordinates hold nothing
            for (String key : List.of("x", "y", "z", "dimension")) port.remove("teleporter_target_" + key);
            return;
        }
        String dim = port.getString("teleporter_target_dimension");
        // the port's bodies are NTM: Space's under the same names
        String to = dim.startsWith(ReinhardtSource.NAMESPACE + ":") ? "ntmspace" + dim.substring(ReinhardtSource.NAMESPACE.length()) : dim;
        known(port).putInt("x1", port.getInt("teleporter_target_x"));
        known(port).putInt("y1", port.getInt("teleporter_target_y"));
        known(port).putInt("z1", port.getInt("teleporter_target_z"));
        known(port).putString("dim", to);
        for (String key : List.of("x", "y", "z", "dimension")) port.remove("teleporter_target_" + key);
    }

    /** The port's figure types by ordinal; Continuum's constants are the same names without underscores. */
    private static final List<String> BOBBLES = List.of("NONE", "STRENGTH", "PERCEPTION", "ENDURANCE", "CHARISMA", "INTELLIGENCE", "AGILITY",
            "LUCK", "BOB", "FRIZZLE", "PU238", "VT", "DOC", "BLUEHAT", "PHEO", "ADAM29", "UFFR", "VAER", "NOS", "DRILLGON", "CIRNO",
            "MICROWAVE", "PEEP", "MELLOW", "ABEL");
    private static final List<String> PLUSHIES = List.of("NONE", "YOMI", "NUMBER_NINE", "HUNDUN", "DERG", "TETO", "FATO");
    private static final List<String> SNOWGLOBES = List.of("NONE", "RIVET_CITY", "TENPENNY_TOWER", "LUCKY_38", "SIERRA_MADRE", "PRYDWEN");

    /** A figure's type: the port's ordinal, by name, to Continuum's; a type Continuum lacks stays with the port's data. */
    private static void trinket(CompoundTag port, TileEntityTrinket trinket, List<String> names, Enum<?>[] continuum) {
        if (!(port.get("type") instanceof NumericTag type)) return;
        int i = type.getAsInt();
        if (i < 0 || i >= names.size()) return;
        String name = names.get(i).replace("_", "");
        for (Enum<?> e : continuum) {
            if (!e.name().equals(name)) continue;
            trinket.setTypeOrdinal(e.ordinal());
            port.remove("type");
            return;
        }
    }

    /** A pylon's wires, which Continuum saves as a count and one position array each. */
    private static void pylon(CompoundTag port) {
        if (!port.contains("Connections", Tag.TAG_LIST)) return;
        ListTag wires = port.getList("Connections", Tag.TAG_COMPOUND);
        known(port).putInt("conCount", wires.size());
        for (int i = 0; i < wires.size(); i++) {
            CompoundTag wire = wires.getCompound(i);
            known(port).putIntArray("con" + i, new int[]{wire.getInt("X"), wire.getInt("Y"), wire.getInt("Z")});
        }
        port.remove("Connections");
    }

    /** The crucible's molten stacks, by material name in both. */
    private static void crucible(CompoundTag port) {
        for (String[] keys : new String[][]{{"RecipeStack", "rec"}, {"WasteStack", "was"}}) {
            if (!port.contains(keys[0], Tag.TAG_LIST)) continue;
            ListTag from = port.getList(keys[0], Tag.TAG_COMPOUND);
            ListTag to = new ListTag();
            ListTag unknown = new ListTag();
            for (Tag t : from) {
                CompoundTag stack = (CompoundTag) t;
                String mat = material(stack.getString("material"));
                if (mat == null) {
                    unknown.add(stack);
                    continue;
                }
                CompoundTag out = new CompoundTag();
                out.putString("mat", mat);
                out.putInt("amount", stack.getInt("amount"));
                to.add(out);
            }
            known(port).put(keys[1], to);
            if (unknown.isEmpty()) port.remove(keys[0]);
            else port.put(keys[0], unknown);
        }
    }

    /**
     * A foundry block's molten metal, by material name in both. Continuum always saves an amount but a material only when
     * it has one, so an amount whose material it lacks is parked with it and never taken alone.
     */
    private static void foundry(CompoundTag port) {
        String type = port.getString("Type");
        int amount = port.getInt("Amount");
        String mat = material(type);
        if (mat != null) {
            known(port).putString("type", mat);
            known(port).putInt("amount", amount);
        } else if (amount != 0) {
            CompoundTag metal = new CompoundTag();
            metal.putString("Type", type);
            metal.putInt("Amount", amount);
            port.put("MoltenMetal", metal);
        }
        port.remove("Type");
        port.remove("Amount");
        String filter = material(port.getString("Filter"));
        if (filter != null) {
            known(port).putString("filter", filter);
            port.remove("Filter");
        }
    }

    /** Slag keeps its material by name and by the port's own number; an amount whose material Continuum lacks parks with it. */
    private static void slag(CompoundTag port) {
        String mat = material(port.getString("material"));
        if (mat != null) {
            known(port).putString("mat", mat);
        } else if (port.getInt("amount") != 0) {
            CompoundTag metal = new CompoundTag();
            metal.putString("material", port.getString("material"));
            metal.putInt("amount", port.getInt("amount"));
            port.put("MoltenMetal", metal);
            port.remove("amount");
        }
        port.remove("material");
        port.remove("material_id");
    }

    /** The port's names for 1.7 materials Continuum spells by their isotope. */
    private static final Map<String, String> MATERIALS = Map.of("radium", "ra226", "ghiorsium", "gh336");

    /** A port material name as Continuum's, or null when Continuum has no such material. */
    private static @Nullable String material(String port) {
        String name = MATERIALS.getOrDefault(port, port);
        return Mats.byName(name) == null ? null : name;
    }

    /** A battery's priority (an ordinal of 1.7's {@code ConnectionPriority} in both) and redstone modes. */
    private static void battery(CompoundTag port) {
        priority(port, "priority", "priority");
        for (String key : List.of("redLow", "redHigh")) {
            if (!(port.get(key) instanceof NumericTag mode)) continue;
            known(port).putShort(key, mode.getAsShort());
            port.remove(key);
        }
    }

    private static void pump(CompoundTag port) {
        priority(port, "Priority", "p");
        if (port.get("BufferSize") instanceof NumericTag buffer) {
            known(port).putInt("buffer", buffer.getAsInt());
            port.remove("BufferSize");
        }
    }

    private static void priority(CompoundTag port, String from, String to) {
        if (!(port.get(from) instanceof NumericTag p)) return;
        ConnectionPriority[] values = ConnectionPriority.VALUES;
        int i = p.getAsInt();
        if (i < 0 || i >= values.length) return;
        SavedIds.putEnum(known(port), to, values[i]);
        port.remove(from);
    }

    /** 1.7's RBMK column values under the port's names; the lid is a block state, set in the live phase. */
    private static void rbmk(ReinhardtCtx ctx, CompoundTag port, BlockEntity be, String where) {
        rename(port, "controlLevel", "level");
        rename(port, "targetControlLevel", "targetLevel");
        rename(port, "startingControlLevel", "startingLevel");
        rename(port, "autoHeatLower", "heatLower");
        rename(port, "autoHeatUpper", "heatUpper");
        rename(port, "autoLevelLower", "levelLower");
        rename(port, "autoLevelUpper", "levelUpper");
        rename(port, "autoControlFunction", "function");
        rename(port, "outgasserProgress", "progress");
        if (port.get("colorGroup") instanceof NumericTag color) {
            int c = color.getAsInt();
            if (c >= 0 && c < COLORS.length) known(port).putString("color", COLORS[c]);
            port.remove("colorGroup");
        }
        if (port.contains("water") && port.contains("steam") && port.contains("steamCompression")) {
            // HbmFluidTank compounds; Machines places them by fluid once the boiler's steam tank has the port's steam type
            int compression = Math.max(0, Math.min(3, port.getInt("steamCompression")));
            CompoundTag water = port.getCompound("water").copy(), steam = port.getCompound("steam").copy();
            if (Machines.fluid(ctx, steam.getString("type")) == Fluids.NONE) steam.putString("type", STEAM[compression]);
            FluidType steamType = Machines.fluid(ctx, steam.getString("type"));
            if (be instanceof BlockEntityRBMKBoiler boiler && steamType != null && steamType != Fluids.NONE) boiler.steam.setTankType(steamType);
            port.put("feed", water);
            port.put("steamTank", steam);
            port.remove("water");
            port.remove("steam");
            port.remove("steamCompression");
        }
        if (port.contains("lidType", Tag.TAG_STRING)) {
            String lid = LIDS_BY_NAME.get(port.getString("lidType").toUpperCase(Locale.ROOT));
            BlockPos pos = be.getBlockPos();
            if (lid != null && !lid.equals("none")) {
                CompoundTag record = new CompoundTag();
                record.putString("dim", where.substring(0, where.indexOf(' ')));
                record.putLong("pos", pos.asLong());
                record.putString("lid", lid);
                ctx.add(LIDS, record);
            }
            if (lid != null) port.remove("lidType");
        }
    }

    /** Values under Continuum's keys that a fresh block entity does not save. */
    private static CompoundTag known(CompoundTag port) {
        if (!port.contains(Machines.KNOWN, Tag.TAG_COMPOUND)) port.put(Machines.KNOWN, new CompoundTag());
        return port.getCompound(Machines.KNOWN);
    }

    /** A bedrock deposit's resource, acid and look: generated in every port world's bedrock. */
    private static void bedrockOre(ReinhardtCtx ctx, CompoundTag port, BlockEntity be, String where) {
        if (port.get("Resource") instanceof CompoundTag resource && !resource.isEmpty()) {
            CompoundTag out = ctx.stack(resource, where + " Resource");
            if (out != null) {
                out.remove("Slot");
                known(port).put("resource", out);
            }
            port.remove("Resource");
        }
        if (port.get("Acid") instanceof CompoundTag acid) {
            var type = Machines.fluid(ctx, acid.getString("type").isEmpty() ? acid.getString("fluid") : acid.getString("type"));
            if (type != null) {
                known(port).putString("fluid", type.getRegistryName());
                known(port).putInt("amount", acid.getInt("amount"));
                port.remove("Acid");
            }
        }
    }

    /** The mass storage's count, which Continuum saves as {@code stack}, and its redstone mode as a byte. */
    private static void massStorage(ReinhardtCtx ctx, CompoundTag port, BlockEntity be, String where) {
        rename(port, "stockpile", "stack");
        if (port.get("redstone") instanceof NumericTag mode) {
            known(port).putByte("redstone", mode.getAsByte());
            port.remove("redstone");
        }
    }

    /** A tank's or barrel's mode (1.7's 0..3, receive to disabled), which Continuum saves as a short. */
    private static void tankMode(ReinhardtCtx ctx, CompoundTag port, BlockEntity be, String where) {
        if (port.get("Mode") instanceof NumericTag mode) {
            known(port).putShort("mode", mode.getAsShort());
            port.remove("Mode");
        }
    }

    /** A duct's fluid, by the port's name, which Continuum saves by registry name. */
    private static void duct(ReinhardtCtx ctx, CompoundTag port, BlockEntity be, String where) {
        // a duct is always open; only a valve closes, and Continuum's valve keeps that in its block state
        if (port.getByte("Open") == 1) port.remove("Open");
        port.remove("last_transfer");
        if (!port.contains("Fluid", Tag.TAG_STRING)) return;
        var type = Machines.fluid(ctx, port.getString("Fluid"));
        if (type == null) return;
        known(port).putString("type", type.getRegistryName());
        port.remove("Fluid");
    }

    /** A loot pile's {@code {stack, x, y, z}} entries; a stack with no counterpart is parked by its conversion. */
    private static void loot(ReinhardtCtx ctx, CompoundTag port, BlockLoot.TileEntityLoot pile, String where) {
        ListTag items = port.getList("items", Tag.TAG_COMPOUND);
        for (int i = 0; i < items.size(); i++) {
            CompoundTag entry = items.getCompound(i);
            ItemStack stack = ctx.item(entry.getCompound("stack"), where + " items[" + i + "]");
            if (!stack.isEmpty()) pile.addItem(stack, entry.getDouble("x"), entry.getDouble("y"), entry.getDouble("z"));
        }
        port.remove("items");
    }

    /** Single stacks the port keeps under names, moved to the 1.7 slot each name stands for. */
    private static void named(CompoundTag port, Object... pairs) {
        for (int i = 0; i < pairs.length; i += 2) {
            String key = (String) pairs[i];
            if (port.get(key) instanceof CompoundTag stack) {
                port.put("Slot" + pairs[i + 1], stack);
                port.remove(key);
            }
        }
    }

    private static void rename(CompoundTag tag, String from, String to) {
        if (!tag.contains(from)) return;
        tag.put(to, tag.get(from));
        tag.remove(from);
    }
}
