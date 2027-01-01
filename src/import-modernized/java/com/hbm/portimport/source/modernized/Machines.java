package com.hbm.portimport.source.modernized;

import com.hbm.inventory.material.MaterialShapes;
import com.hbm.inventory.material.Mats;
import com.hbm.inventory.material.NTMMaterial;
import com.hbm.inventory.recipes.GasCentrifugeRecipes.PseudoFluidType;
import com.hbm.portimport.toolkit.IdTable;
import com.hbm.tileentity.machine.TileEntityCrucible;
import com.hbm.tileentity.machine.TileEntityMachineGasCent;
import com.hbm.tileentity.machine.TileEntityMachineGasCent.PseudoFluidTank;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Every port block entity type with data Continuum keeps, by port id. Slot maps follow each port class's slot constants
 * onto 1.7's layout, which Continuum keeps. A port type with no spec here gets an empty one: its stacks move by index and
 * its other values are parked.
 */
final class Machines {
    private static final Map<String, Spec> SPECS = new LinkedHashMap<>();
    /** The port's battery modes (both, input, output, off) as 1.7's numbers (input 0, buffer 1, output 2, none 3). */
    private static final String[] BATTERY_MODES = {"1", "0", "2", "3"};
    private static final String[] PRIORITIES = {"LOW", "NORMAL", "HIGH"};
    /** The port's {@code MaterialStack.MB_PER_INGOT}. */
    static final int PORT_PER_INGOT = 1_000;
    /** The port's own material numbers ({@code MaterialType}), saved in a crucible's {@code molten} list. */
    private static final Map<Integer, String> PORT_MATERIALS = Map.ofEntries(Map.entry(2600, "iron"), Map.entry(7900, "gold"),
            Map.entry(2900, "copper"), Map.entry(2200, "titanium"), Map.entry(1300, "aluminium"), Map.entry(7400, "tungsten"),
            Map.entry(4000, "zirconium"), Map.entry(7699, "osmiridium"), Map.entry(30, "steel"), Map.entry(32, "alloy"),
            Map.entry(33, "dura_steel"), Map.entry(42, "desh"), Map.entry(35, "star_metal"), Map.entry(36, "tcalloy"),
            Map.entry(43, "cdalloy"), Map.entry(39, "cmb"), Map.entry(12626, "schrabidium"), Map.entry(46, "bbronze"),
            Map.entry(47, "abronze"), Map.entry(34, "saturnite"), Map.entry(8200, "lead"), Map.entry(8300, "bismuth"),
            Map.entry(400, "beryllium"), Map.entry(2700, "cobalt"), Map.entry(2800, "nickel"), Map.entry(50001, "carbon"),
            Map.entry(50002, "arsenic"), Map.entry(50003, "technetium"), Map.entry(50004, "redstone"), Map.entry(50005, "mingrade"));
    /** Port material names 1.7 spells otherwise; advanced alloy and nickel have no 1.7 material. */
    private static final Map<String, String> MATERIAL_NAMES = Map.of("star_metal", "starmetal", "cmb", "combine_steel",
            "bbronze", "bismuth_bronze", "abronze", "arsenic_bronze", "mingrade", "red_copper");

    static {
        // assembly: 0 battery, 1 blueprint, 2-3 upgrades, 4-15 inputs, 16 output in both
        add("advanced_assembly_machine_be").power().tank("i", "c:input_tank").tank("o", "c:output_tank")
                .derived("AllowedEnergySides", "AllowedFluidSides", "FluidSidesFromMbStructure", "last_use_tick", "is_crafting", "HasRecipe");
        // the legacy assembler: 0 battery, 1-3 upgrades, 4 template, 5 output, 6-17 inputs
        add("machine_assembler_be").slots(0, 2, 3, -1, -1, 16, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15).power().derived("isCrafting");
        add("arc_furnace_be").slots(5, 6).power();
        add("arc_welder_be").power().tank("t", "p:tank").field("progress", "progress", 'i').field("processTime", "processTime", 'i');
        add("barrel_steel_be").inventory("Inventory").tank("tank", "p:tank").field("mode", "mode", 's');
        // the port's iron barrel becomes 1.7's steel barrel, which holds the same 16,000 mB
        add("barrel_iron_be").inventory("Inventory").tank("tank", "p:tank").field("mode", "mode", 's');
        add("bat9000_be").inventory("Inventory").tank("tank", "p:tank").field("mode", "mode", 's');
        add("battery_socket_be").ordinal("modeOnNoSignal", "redLow", 's', BATTERY_MODES).ordinal("modeOnSignal", "redHigh", 's', BATTERY_MODES)
                .ordinal("priority", "priority", 'S', PRIORITIES).derived("lastEnergySample", "averagedEnergyDelta", "energy");
        // both drain the item in slot 0 into the block and charge the item in slot 1
        add("machine_battery_be").power().ordinal("modeOnNoSignal", "redLow", 's', BATTERY_MODES)
                .ordinal("modeOnSignal", "redHigh", 's', BATTERY_MODES).ordinal("priority", "priority", 'S', PRIORITIES)
                .derived("lastEnergySample", "averagedEnergyDelta");
        add("blast_furnace_be").field("blast_furnace.fuel", "fuel", 'i').field("blast_furnace.progress", "progress", 'f');
        add("breeder").slots(0, -1, 1, -1, -1, -1, -1, -1);
        add("cargo_elevator_be").field("extension", "extension", 'd').field("height", "height", 'i').derived("isExtending", "muffled");
        add("catalytic_reformer_be").slots().power();
        // centrifuge: port 0 battery, 1 input; 1.7 0 input, 1 battery
        add("centrifuge_be").slots(1, 0, 2, 3, 4, 5).power();
        add("chemical_factory_be").slots().power();
        add("chemical_plant_be").power().tank("i0", "c:inputTank0").tank("i1", "c:inputTank1").tank("i2", "c:inputTank2")
                .tank("o0", "c:outputTank0").tank("o1", "c:outputTank1").tank("o2", "c:outputTank2").derived("HasRecipe", "didProcess");
        add("combination_oven_be").tank("tank", "p:tank").field("progress", "progress", 'i');
        add("cooling_tower_be").tank("input", "p:tank_0").tank("output", "p:tank_1").derived("isCooling");
        add("tower_small_be").tank("input", "p:tank_0").tank("output", "p:tank_1").derived("isCooling");
        add("core_emitter_be").slots().power();
        add("core_injector_be").slots();
        add("core_receiver_be").slots().power();
        add("crystallizer").power().tank("tankNew", "c:tank").field("progress", "progress", 'i').derived("isOn");
        add("cyclotron_be").power().tank("t0", "p:t0").tank("t1", "p:t1").tank("t2", "p:t2").field("progress", "progress", 'i');
        // derrick: port 0 battery, 1-7 its own extra slots; 1.7 0 battery
        add("derrick_be").slots(0, -1, -1, -1, -1, -1, -1, -1).power().tank("t0", "p:t0").tank("t1", "p:t1").derived("power");
        add("pumpjack_be").slots().power();
        add("deuterium_tower_be").slots().power();
        add("hydrotreater_be").slots().power();
        add("liquefactor_be").slots().power();
        add("vacuum_distill_be").slots().power();
        add("watz_powerplant_be").slots().power();
        add("turbofan_be").slots().power();
        add("fel_be").slots().power();
        add("silex_be").slots().power();
        add("flare_stack_be").slots().power();
        add("substation_be").slots();
        add("door").field("state", "state", 'B').field("openTicks", "openTicks", 'i').field("animStartTime", "animStartTime", 'l')
                .derived("controllerPos", "partRole", "doorDeclId");
        add("electric_furnace_be").power().field("progress", "progress", 'i');
        add("fluid_duct_be").field("FluidType", "type", 'F');
        // the valve's open flag is Continuum's block state, set by ModernizedChunks
        add("fluid_valve_be").field("FluidType", "type", 'F').derived("ValveOpen");
        add("fluid_pump_be").tank("t", "p:t").field("bufferSize", "buffer", 'i');
        add("fluid_tank_be").inventory("Inventory").tank("tank", "p:tank").field("mode", "mode", 's')
                .field("exploded", "exploded", 'b').field("onFire", "onFire", 'b').derived("AllowedFluidSides", "FluidSidesFromMbStructure");
        // the basin's mold and cast are single stacks in the port, Continuum's slots 0 and 1
        add("foundry_basin_be").reshape(port -> {
            material020(port);
            basinSlots(port);
        }).field("mat_type", "type", 'M').field("mat_amount", "amount", 'q')
                .derived("fillColor", "fillLevel");
        add("foundry_channel_be").field("mat_type", "type", 'M').field("mat_amount", "amount", 'q').derived("lastFlow");
        add("foundry_outlet_be").field("invertRedstone", "invert", 'b').field("invertFilter", "invertFilter", 'b').field("filter", "filter", 'M');
        // 0.2.0 kept the input and output tanks without a type when empty
        add("gas_centrifuge_be").power().tank("tank", "p:tank").field("progress", "progress", 'i').prepare(Machines::pseudoTanks)
                .derived("anim", "prevAnim", "isProgressing", "didProcess", "maxProgress");
        add("hydraulic_frackining_tower_be").power().tank("t0", "c:oilTank").tank("t1", "c:gasTank").tank("t2", "c:fracksolTank");
        add("heating_oven_be").field("burnTime", "burnTime", 'i').derived("doorAngle", "doorOpen", "isOn");
        add("industrial_boiler_be").tank("water", "n:WaterTank/water", "p:water").tank("steam", "n:SteamTank/steam", "p:steam")
                .field("Heat", "heat", 'i').derived("IsOn");
        add("industrial_turbine_be").power().tank("input", "p:steam").tank("output", "p:spent").field("spin", "spin", 'd')
                .derived("active", "anim", "prevAnim", "flywheelEnergy", "maxPower");
        add("machine_chungus_be").power().tank("steam", "p:steam").tank("water", "p:spent")
                .derived("active", "anim", "prevAnim", "flywheelEnergy", "maxPower", "spin", "operational");
        add("landmine_be").field("primed", "primed", 'b').field("waiting", "waiting", 'b');
        add("launch_pad_be").power().tank("t0", "p:T0").tank("t1", "p:T1").field("launchpad_delay", "delay", 'i')
                .derived("missile_preview_id", "launchpad_redstone", "launchpad_prev_redstone");
        add("launch_pad_rusted_be").slots(0, 1, 2, 3, -1, -1, -1).power().tank("t0", "p:T0").tank("t1", "p:T1")
                .derived("missile_preview_id", "launchpad_redstone", "launchpad_prev_redstone", "launchpad_delay");
        add("large_pylon");
        add("machine_satlinker_be");
        // drill: port 0 bit, 1-9 output, 10 battery; 1.7 excavator 0 battery, 1 fluid id, 2-3 upgrades, 4 bit, 5-13 output
        add("mining_drill_be").slots(4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 0).power("p").tank("tank", "p:tank")
                .field("enable_drill", "d", 'b').field("enable_crusher", "c", 'b').field("enable_walling", "w", 'b')
                .field("enable_veinminer", "v", 'b').field("enable_silktouch", "s", 'b').field("target_depth", "t", 'i')
                .derived("operational", "active");
        add("missile_assembly_be");
        add("mixer_be").power().tank("tank0", "c:tank_0").tank("tank1", "c:tank_1").tank("tank2", "c:tank_2")
                .field("progress", "progress", 'i').derived("active", "max_progress");
        add("nuke_fat_man_be").inventory("").field("CustomName", "customName", 'N');
        add("nuke_prototype_be").inventory("").field("CustomName", "customName", 'N');
        // a deposit that needs no acid saves the empty fluid or no amount; Continuum leaves both out
        add("ore_bedrock_mineral").reshape(Machines::noAcid).stack("resource", "resource").field("tier", "tier", 'i')
                .field("acid_type", "fluid", 'F').field("acid_amount", "amount", 'i');
        // slopper: port 0 input, 1-6 output, 7 battery; 1.7 0 battery, 1 fluid id, 2 input, 3-8 output
        add("ore_slopper_be").slots(2, 3, 4, 5, 6, 7, 8, 0).power().tank("water", "p:tank").field("progress", "progress", 'i')
                .derived("active");
        add("press_be").field("burnTime", "burnTime", 'i').field("delay", "delay", 'i').field("speed", "speed", 'i')
                .field("press", "progress", 'i').field("isRetracting", "isRetracting", 'b').derived("pressPosition", "heatState", "energy");
        add("radar_be").power().field("scan_missiles", "scanMissiles", 'b').field("scan_players", "scanPlayers", 'b')
                .field("scan_shells", "scanShells", 'b').field("smart_mode", "smartMode", 'b').field("red_mode", "redMode", 'b')
                .field("show_map", "showMap", 'b').derived("active", "jammed", "map", "contacts", "progress", "max_progress");
        add("refinery_be").power().tank("input", "p:tank_0").tank("heavy", "p:tank_1").tank("naphtha", "p:tank_2")
                .tank("light", "p:tank_3").tank("petroleum", "p:tank_4").field("sulfurProgress", "sulfur", 'i').derived("isOn");
        add("shredder").power().field("progress", "progress", 'i').derived("active");
        add("solar_boiler_be").tank("tank0", "p:tank_0", "n:WaterTank/water").tank("tank1", "p:tank_1", "n:SteamTank/steam").derived("SolarBrightness", "ActiveMirrorCount");
        add("soldering_station_be").power().tank("tank", "p:tank").field("progress", "progress", 'i')
                .field("processTime", "processTime", 'i').field("collision", "collisionPrevention", 'b');
        add("soyuz_launcher_be").power().tank("fuel", "p:fuel").tank("oxidizer", "p:oxidizer").field("soyuz_mode", "mode", 'B')
                .derived("soyuz_starting", "soyuz_countdown");
        add("steam_condenser_be").tank("input", "p:input_steam").tank("output", "p:output_water").derived("age", "water_timer", "throughput");
        add("turbine_be").power().tank("steam", "p:input").tank("water", "p:output").derived("active");
        add("wood_burner_be").slots(0, 1, 5).power().field("burnTime", "burnTime", 'i').field("maxBurnTime", "maxBurnTime", 'i')
                .field("enabled", "isOn", 'b');
        add("zirnox_be").tank("water", "n:WaterTank/water", "p:water").tank("steam", "n:SteamTank/steam", "p:steam")
                .tank("carbondioxide", "n:Co2Tank/co2", "p:co2", "v:co2=hbm_m:carbondioxide").field("heat", "heat", 'i').field("pressure", "pressure", 'i')
                .field("isOn", "isOn", 'b').field("redstonePowered", "redstonePowered", 'b').derived("output");
        add("crucible_be").range(9, new int[]{0, 1, 9}).field("heat", "heat", 'i').field("progress", "progress", 'i')
                .derived("fillLevel", "fillColor").prepare(Machines::molten);
        // turrets: port 0-8 ammo, 9 battery; 1.7 0 chip, 1-9 ammo, 10 battery
        for (String turret : new String[]{"arty", "chekhov", "friendly", "fritz", "himars", "howard", "jeremy", "maxwell", "richard", "sentry", "tauon"}) {
            add("turret_" + turret + "_be").slots(1, 2, 3, 4, 5, 6, 7, 8, 9, 10).power().field("is_on", "isOn", 'b')
                    .field("target_players", "targetPlayers", 'b').field("target_animals", "targetAnimals", 'b')
                    .field("target_mobs", "targetMobs", 'b').field("target_machines", "targetMachines", 'b')
                    .derived("cooldown", "yaw", "prev_yaw", "pitch", "prev_pitch", "spin", "barrel_spin_angle", "howard_loaded",
                            "howard_reload_cooldown", "richard_loaded", "richard_reload_cooldown", "himars_crane_progress");
        }
        for (String crate : new String[]{"iron", "steel", "desh", "tungsten", "template"}) add(crate + "_crate_be").prepare(Machines::loot);

        // RBMK columns keep heat and their ReaSim water and steam; lidState is the block's own state here
        add("rbmk_rod_be").reshape(port -> intoSlot(port, "fuelSlot", 0)).field("hasRod", "hasRod", 'b')
                .field("fluxQuantity", "fluxQuantity", 'd').field("fluxMod", "fluxMod", 'd');
        add("rbmk_control_be").field("level", "level", 'd').field("targetLevel", "targetLevel", 'd')
                .ordinal("color", "color", 'S', "RED", "YELLOW", "GREEN", "BLUE", "PURPLE");
        add("rbmk_control_auto_be").field("level", "level", 'd').field("targetLevel", "targetLevel", 'd')
                .field("levelLower", "levelLower", 'd').field("levelUpper", "levelUpper", 'd').field("heatLower", "heatLower", 'd')
                .field("heatUpper", "heatUpper", 'd').ordinal("function", "function", 'S', "LINEAR", "QUAD_UP", "QUAD_DOWN").derived("color");
        add("rbmk_boiler_be").tank("feed", "p:water").tank("steam", "p:steam").derived("steamGrade");
        add("rbmk_cooler_be").tank("cold", "p:t0").tank("hot", "p:t1");
        add("rbmk_heater_be").tank("feed", "p:input").tank("steam", "p:output");
        add("rbmk_outgasser_be").reshape(port -> intoSlot(port, "rodSlot", 0)).derived("fluxBuffer");
        add("rbmk_storage_be").reshape(port -> listIntoSlots(port, "slots"));
        add("rbmk_autoloader_be").reshape(port -> listIntoSlots(port, "slots"));
        add("rbmk_steam_inlet_be").tank("tank", "p:tank");
        add("rbmk_steam_outlet_be").tank("tank", "p:tank");
        // a panel names the column it reads
        add("rbmk_panel_be").field("lx", "tX", 'i').field("ly", "tY", 'i').field("lz", "tZ", 'i');
        for (String column : new String[]{"rbmk_absorber_be", "rbmk_blank_be", "rbmk_moderator_be", "rbmk_reflector_be", "rbmk_crane_console_be"}) add(column);
        for (Spec spec : SPECS.values()) {
            if (spec.port.startsWith("hbm_m:rbmk_") && !spec.port.contains("steam_")) {
                spec.field("heat", "heat", 'd').field("reasimWater", "reasimWater", 'i').field("reasimSteam", "reasimSteam", 'i').derived("lidState");
            }
        }
    }

    private Machines() {}

    private static Spec add(String port) {
        Spec spec = new Spec("hbm_m:" + port);
        SPECS.put(spec.port, spec);
        return spec;
    }

    /**
     * The spec for a port type; one with no settings Continuum reads gets an empty spec, so its stacks still move and
     * every value of its own is parked rather than carried into Continuum's save unread.
     */
    static Spec get(String portType) {
        Spec spec = SPECS.get(portType);
        return spec != null ? spec : new Spec(portType);
    }

    static Map<String, Spec> all() {
        return SPECS;
    }

    /** A lone saved stack under {@code key} as slot {@code slot} of an {@code inventory} list. */
    private static void intoSlot(CompoundTag port, String key, int slot) {
        if (!port.contains(key, Tag.TAG_COMPOUND)) return;
        CompoundTag stack = port.getCompound(key).copy();
        port.remove(key);
        if (stack.getString("id").isEmpty() || stack.getString("id").equals("minecraft:air")) return;
        stack.putByte("Slot", (byte) slot);
        inventory(port).add(stack);
    }

    /** The port's RBMK {@code [{s, item}]} slot lists as an {@code inventory} list. */
    private static void listIntoSlots(CompoundTag port, String key) {
        if (!port.contains(key, Tag.TAG_LIST)) return;
        ListTag list = port.getList(key, Tag.TAG_COMPOUND);
        port.remove(key);
        ListTag items = inventory(port);
        for (Tag t : list) {
            CompoundTag entry = (CompoundTag) t;
            CompoundTag stack = entry.getCompound("item").copy();
            stack.putByte("Slot", entry.getByte("s"));
            items.add(stack);
        }
    }

    private static ListTag inventory(CompoundTag port) {
        CompoundTag inv = port.getCompound("inventory");
        ListTag items = inv.getList("Items", Tag.TAG_COMPOUND);
        inv.put("Items", items);
        port.put("inventory", inv);
        return items;
    }

    /**
     * An unopened crate's loot table: Continuum's crates keep none, so the live phase rolls the matching 1.7 pool into
     * the crate once, with the port's seed.
     */
    private static void loot(ModernizedCtx ctx, CompoundTag port, BlockEntity fresh, Set<String> used, String where) {
        if (!port.contains("LootTable", Tag.TAG_STRING)) return;
        String to = ModernizedSource.LOOT_TABLES.get(port.getString("LootTable"));
        if (to == null || to.equals(IdTable.PARK)) return;
        used.add("LootTable");
        used.add("LootTableSeed");
        CompoundTag record = new CompoundTag();
        record.putString("dim", where.substring(0, where.indexOf(' ')));
        record.putLong("pos", fresh.getBlockPos().asLong());
        record.putString("table", to);
        record.putLong("seed", port.getLong("LootTableSeed"));
        ctx.add(ModernizedSource.LOOT, record);
    }

    private static void basinSlots(CompoundTag port) {
        ListTag items = new ListTag();
        for (String key : List.of("mold", "output")) {
            if (!port.contains(key, Tag.TAG_COMPOUND)) continue;
            CompoundTag stack = port.getCompound(key).copy();
            stack.putByte("Slot", (byte) (key.equals("mold") ? 0 : 1));
            items.add(stack);
            port.remove(key);
        }
        if (items.isEmpty()) return;
        CompoundTag inventory = new CompoundTag();
        inventory.put("Items", items);
        port.put("inventory", inventory);
    }

    /** Continuum's material for a port material name, or null when 1.7 has none. */
    static @Nullable NTMMaterial material(@Nullable String port) {
        return port == null ? null : Mats.matByName.get(MATERIAL_NAMES.getOrDefault(port, port));
    }

    /** The port's material amount (1,000 per ingot) in 1.7's quanta (72 per ingot), rounded down. */
    static int quanta(int portAmount) {
        return (int) ((long) portAmount * MaterialShapes.INGOT.quantity / PORT_PER_INGOT);
    }

    /**
     * 0.2.0's basin saved its metal as one {@code material: {mat_id, mat_amount}}, with 0.2.1's material numbers and
     * units; as 0.2.1's {@code mat_type} name. An unknown number stays for the leftovers.
     */
    private static void material020(CompoundTag port) {
        if (!port.contains("material", Tag.TAG_COMPOUND) || port.contains("mat_type")) return;
        CompoundTag material = port.getCompound("material");
        String name = PORT_MATERIALS.get(material.getInt("mat_id"));
        if (name == null) return;
        port.putString("mat_type", name);
        port.putInt("mat_amount", material.getInt("mat_amount"));
        port.remove("material");
    }

    /**
     * The port's molten list ({@code mat_id} is 1.7's material number) as Continuum's waste stack, which takes any metal.
     * 0.2.0 kept a single {@code material} stack of the same form.
     */
    private static void noAcid(CompoundTag port) {
        String acid = port.getString("acid_type");
        if (acid.isEmpty() || acid.equals("minecraft:empty") || port.getInt("acid_amount") <= 0) {
            port.remove("acid_type");
            port.remove("acid_amount");
        }
    }

    /** The centrifuge's two pseudo-fluid tanks: the port's lower-case ids are Continuum's upper-case names. */
    private static void pseudoTanks(ModernizedCtx ctx, CompoundTag port, BlockEntity fresh, Set<String> used, String where) {
        if (!(fresh instanceof TileEntityMachineGasCent centrifuge)) return;
        CompoundTag lost = new CompoundTag();
        for (String key : List.of("inputTank", "outputTank")) {
            if (!port.contains(key + "_type") && !port.contains(key + "_amount")) continue;
            used.add(key + "_type");
            used.add(key + "_amount");
            String name = port.getString(key + "_type").toUpperCase(Locale.ROOT);
            int amount = port.getInt(key + "_amount");
            PseudoFluidType type = PseudoFluidType.fromName(name);
            if (type == PseudoFluidType.NONE && !name.isEmpty() && !name.equals("NONE")) {
                if (amount != 0) {
                    lost.putString(key + "_type", port.getString(key + "_type"));
                    lost.putInt(key + "_amount", amount);
                }
                continue;
            }
            PseudoFluidTank tank = key.equals("inputTank") ? centrifuge.inputTank : centrifuge.outputTank;
            tank.setTankType(type);
            tank.setFill(amount);
            if (amount > tank.getMaxFill()) lost.putInt(key + " over Continuum's capacity " + tank.getMaxFill(), amount - tank.getMaxFill());
        }
        if (!lost.isEmpty()) ctx.park("block_entity_data", where, "hbm_m:gas_centrifuge_be pseudo tanks", lost);
    }

    private static void molten(ModernizedCtx ctx, CompoundTag port, BlockEntity fresh, Set<String> used, String where) {
        if (!(fresh instanceof TileEntityCrucible crucible)) return;
        if (!port.contains("molten", Tag.TAG_LIST) && port.contains("material", Tag.TAG_COMPOUND)) {
            ListTag single = new ListTag();
            single.add(port.getCompound("material"));
            port.put("molten", single);
            port.remove("material");
        }
        if (!port.contains("molten", Tag.TAG_LIST)) return;
        used.add("molten");
        ListTag lost = new ListTag();
        for (Tag t : port.getList("molten", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) t;
            NTMMaterial mat = material(PORT_MATERIALS.get(entry.getInt("mat_id")));
            int amount = entry.getInt("mat_amount");
            int quanta = quanta(amount);
            if (mat == null || quanta == 0) {
                lost.add(entry.copy());
                continue;
            }
            crucible.wasteStack.add(new Mats.MaterialStack(mat, quanta));
            int rest = amount - quanta * PORT_PER_INGOT / MaterialShapes.INGOT.quantity;
            if (rest > 0) {
                CompoundTag left = entry.copy();
                left.putInt("mat_amount", rest);
                lost.add(left);
            }
        }
        if (!lost.isEmpty()) ctx.park("block_entity_data", where, "hbm_m:crucible_be molten", lost);
    }
}
