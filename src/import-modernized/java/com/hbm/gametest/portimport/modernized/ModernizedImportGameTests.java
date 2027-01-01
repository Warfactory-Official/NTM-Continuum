package com.hbm.gametest.portimport.modernized;

import static com.hbm.gametest.portimport.modernized.ModernizedFixtures.compound;
import static com.hbm.gametest.portimport.modernized.ModernizedFixtures.fluidStack;
import static com.hbm.gametest.portimport.modernized.ModernizedFixtures.handler;
import static com.hbm.gametest.portimport.modernized.ModernizedFixtures.inSlot;
import static com.hbm.gametest.portimport.modernized.ModernizedFixtures.stack;
import static com.hbm.gametest.portimport.modernized.ModernizedFixtures.tank;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hbm.Constants;
import com.hbm.handler.radiation.RadiationSystemNT;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ModDataComponents;
import com.hbm.portimport.Env;
import com.hbm.portimport.Era;
import com.hbm.portimport.Names;
import com.hbm.portimport.PortImport;
import com.hbm.portimport.PortImport.Run;
import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.engine.ImportState;
import com.hbm.portimport.engine.NbtDiff;
import com.hbm.portimport.target.Continuum;
import com.hbm.portimport.toolkit.BlockTable;
import com.hbm.portimport.toolkit.ChunkRadiation;
import com.hbm.portimport.toolkit.IdTable;
import com.hbm.portimport.toolkit.ItemTable;
import com.hbm.portimport.toolkit.PortStacks;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.portimport.toolkit.TableSource;
import com.hbm.portimport.toolkit.Tsv;
import com.hbm.saveddata.SatelliteSavedData;
import dev.golem.core.gametest.GameTests;
import dev.golem.core.platform.Platform;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import dev.golem.core.registry.BlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import dev.golem.core.Ids;
import dev.golem.core.world.ItemStacks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The Modernized importer on synthetic saves, one test per save surface: machines and their round trip through
 * Continuum, multiblock facing, item data forms, entities, players, chunk radiation and saved data, 0.2.0 layouts.
 */
public final class ModernizedImportGameTests {
    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    private static final String PLAYER = "00000000-0000-0000-0000-0000000d0d0d";
    private static final Env GONE = new Env(id -> false, Map.of(), "test");
    /** Keys a block entity save carries besides its data. */
    private static final Set<String> BE_KEYS = Set.of("id", "x", "y", "z", "keepPacked");

    static {
        TESTS.function("modernizedimport_table_targets_exist", 20, () -> ModernizedImportGameTests::tableTargets);
        TESTS.function("modernizedimport_machines", 40, () -> ModernizedImportGameTests::machines);
        TESTS.function("modernizedimport_multiblock_facing", 40, () -> ModernizedImportGameTests::multiblockFacing);
        TESTS.function("modernizedimport_item_forms", 20, () -> ModernizedImportGameTests::itemForms);
        TESTS.function("modernizedimport_entities", 20, () -> ModernizedImportGameTests::entities);
        TESTS.function("modernizedimport_entity_state", 20, () -> ModernizedImportGameTests::entityState);
        TESTS.function("modernizedimport_player", 20, () -> ModernizedImportGameTests::player);
        TESTS.function("modernizedimport_radiation_and_saved_data", 40, () -> ModernizedImportGameTests::radiationAndSavedData);
        TESTS.function("modernizedimport_older_020", 20, () -> ModernizedImportGameTests::older020);
        TESTS.function("modernizedimport_beta4", 40, () -> ModernizedBetaTests::world);
        TESTS.function("modernizedimport_loot_redone", 40, () -> ModernizedImportGameTests::lootRedone);
        TESTS.function("modernizedimport_left_alone_while_loaded", 20, () -> ModernizedImportGameTests::leftAlone);
        TESTS.function("modernizedimport_decisions", 20, () -> ModernizedDecisionTests::decisions);
        TESTS.function("modernizedimport_carried_values", 20, () -> ModernizedValueTests::items);
        TESTS.function("modernizedimport_foundry_and_nukes", 20, () -> ModernizedValueTests::foundryAndNukes);
        TESTS.function("modernizedimport_slot_maps", 20, () -> ModernizedMachineTests::slotMaps);
        TESTS.function("modernizedimport_energy_over_capacity", 20, () -> ModernizedMachineTests::energyOverCapacity);
        TESTS.function("modernizedimport_gas_centrifuge_pseudo_tanks", 20, () -> ModernizedMachineTests::gasCentrifugePseudoTanks);
        TESTS.function("modernizedimport_bedrock_ore_acid", 20, () -> ModernizedMachineTests::bedrockOreAcid);
        // the port's own saves, where a checkout has them beside it
        if (ModernizedFixtureWorlds.root() != null) TESTS.function("modernizedimport_fixture_worlds", 100, () -> ModernizedFixtureWorlds::run);
    }

    private ModernizedImportGameTests() {}

    static TableSource source() {
        if (PortImport.source("modernized") instanceof TableSource source) return source;
        throw new IllegalStateException("the Modernized source is not listed");
    }

    private static void finish(Run<TableCtx> run, MinecraftServer server) throws IOException {
        while (!run.advance(server, Long.MAX_VALUE)) {
            // one record at least per slice; the deadline never stops a slice early here
        }
    }

    /** Converts a fixture world end to end; the world folder, its backup deleted. */
    static Path convert(GameTestHelper helper, ModernizedFixtures fixture) throws IOException {
        Path world = fixture.write();
        TableSource source = source();
        Run<TableCtx> run = PortImport.start(source, world, helper.getLevel().getServer(), GONE);
        helper.assertTrue(run != null, "a world naming hbm_m, which is not loaded, is converted");
        finish(run, helper.getLevel().getServer());
        ImportState state = ImportState.read(world, source.names());
        helper.assertTrue(state != null && "done".equals(state.status()), "the import finished: " + (state == null ? null : state.status()));
        Path record = world.resolve(source.names().backupRecord());
        if (Files.exists(record)) ModernizedFixtures.delete(world.resolveSibling(Files.readString(record).trim()));
        return world;
    }

    static Names names() {
        return source().names();
    }

    private static void tableTargets(GameTestHelper helper) {
        TableSource source = source();
        List<String> missing = new ArrayList<>();
        source.tables().blocks.rows().forEach((port, rows) -> {
            for (BlockTable.Row row : rows) {
                if (absentAddon(row.target())) continue;
                boolean needsBlock = row.action() == BlockTable.Action.MAP || row.action() == BlockTable.Action.CORE;
                if (needsBlock && !Continuum.hasBlock(row.target())) missing.add("block " + port + " -> " + row.target());
                if (row.action() == BlockTable.Action.REFUND && !Continuum.hasItem(row.target())) missing.add("refund " + port + " -> " + row.target());
                if (source.tables().blocks.action(row) == BlockTable.Action.MAP && Continuum.hasBlock(row.target()) && Continuum.isMultiblockCore(row.target()))
                    missing.add("block " + port + " maps onto the multiblock core " + row.target() + " without placing its cells");
            }
        });
        source.tables().items.rows().forEach((port, rows) -> {
            for (ItemTable.Row row : rows)
                if (!row.parks() && !absentAddon(row.target()) && !Continuum.hasItem(row.target())) missing.add("item " + port + " -> " + row.target());
        });
        check(source.tables().entities, BuiltInRegistries.ENTITY_TYPE::containsKey, "entity", missing);
        check(source.tables().blockEntities, BuiltInRegistries.BLOCK_ENTITY_TYPE::containsKey, "block entity", missing);
        check(source.tables().biomes, id -> helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME).containsKey(id), "biome", missing);
        check(IdTable.load("/hbm_portimport/modernized/effects.tsv"), BuiltInRegistries.MOB_EFFECT::containsKey, "effect", missing);
        MinecraftServer server = helper.getLevel().getServer();
        check(source.tables().advancements, id -> Era.CURRENT.advancementCriteria(server, id.toString()) != null, "advancement", missing);
        // a target names a vanilla fluid (fluid ticks) and, unless empty or flowing, an HBM fluid (tanks, stacks); none parks
        for (String[] row : Tsv.read("/hbm_portimport/modernized/fluids.tsv", 4)) {
            if (row[3].isEmpty()) continue;
            ResourceLocation to = ResourceLocation.tryParse(row[3]);
            boolean still = !row[3].equals("minecraft:empty") && !to.getPath().startsWith("flowing_");
            if (!BuiltInRegistries.FLUID.containsKey(to) || still && Fluids.byRegistryName(row[3]) == Fluids.NONE)
                missing.add("fluid " + row[2] + " -> " + row[3]);
        }
        helper.assertTrue(missing.isEmpty(), "every table target exists here: " + missing);
        helper.succeed();
    }

    /** An NTM: Space target without NTM: Space: the importer parks it at conversion time. */
    private static boolean absentAddon(String target) {
        return target.startsWith("ntmspace:") && !Platform.isModLoaded("ntmspace");
    }

    private static void check(IdTable table, Predicate<ResourceLocation> exists, String kind, List<String> missing) {
        table.rows().forEach((port, to) -> {
            if (to.equals(IdTable.PARK)) return;
            ResourceLocation id = ResourceLocation.tryParse(to);
            if (id == null || !exists.test(id)) missing.add(kind + " " + port + " -> " + to);
        });
    }

    /** Machines in their 0.2.1 shapes, then every converted block entity loaded and saved again by Continuum. */
    private static void machines(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        Path world = null;
        try {
            ModernizedFixtures f = new ModernizedFixtures("0.2.1-alpha");
            BlockPos press = at, tank = at.east(), battery = at.east(2), centrifuge = at.east(3), duct = at.east(4), crate = at.east(5);
            BlockPos rod = at.south(), storage = at.south().east(), zirnox = at.south().east(2), nuke = at.south().east(3), crucible = at.south().east(4);
            BlockPos valve = at.south().east(5);
            CompoundTag pressBe = compound("burnTime", 1600, "speed", 0, "delay", 0, "press", 12, "isRetracting", false, "pressPosition", 0,
                    "heatState", 0, "energy", 0L, "capacity", 0L, "lastEnergy", 0L, "energyDelta", 0L);
            pressBe.put("inventory", handler(4, inSlot(0, stack("minecraft:coal", 31, null)), inSlot(1, stack("hbm_m:stamp_iron_flat", 1, null)),
                    inSlot(3, stack("hbm_m:plate_iron", 5, null))));
            f.machine(press, "hbm_m:press", "hbm_m:press_be", pressBe, "facing", "north");
            CompoundTag tankBe = compound("mode", (short) 2, "exploded", true, "onFire", true, "AllowedFluidSides", 0, "FluidSidesFromMbStructure", true);
            tank(tankBe, "tank", "hbm_m:crude_oil", 128000, 256000);
            tankBe.put("Inventory", handler(6, inSlot(0, stack("minecraft:iron_ingot", 4, null))));
            f.machine(tank, "hbm_m:fluid_tank", "hbm_m:fluid_tank_be", tankBe, "facing", "north");
            CompoundTag batteryBe = compound("energy", 86716L, "capacity", 1000000L, "modeOnNoSignal", 0, "modeOnSignal", 2, "priority", 2,
                    "lastEnergySample", 86706L, "averagedEnergyDelta", 1L);
            batteryBe.put("inventory", handler(2, inSlot(1, stack("hbm_m:battery_lithium", 1, compound("energy", 2500L)))));
            f.machine(battery, "hbm_m:machine_battery", "hbm_m:machine_battery_be", batteryBe, "facing", "north");
            CompoundTag centrifugeBe = compound("energy", 50000L, "capacity", 50000L);
            centrifugeBe.put("inventory", handler(6, inSlot(0, stack("hbm_m:battery_lithium", 1, null)), inSlot(1, stack("minecraft:iron_ore", 3, null))));
            f.machine(centrifuge, "hbm_m:centrifuge", "hbm_m:centrifuge_be", centrifugeBe, "facing", "north");
            f.machine(duct, "hbm_m:fluid_duct", "hbm_m:fluid_duct_be", compound("FluidType", "hbm_m:crude_oil"));
            CompoundTag crateBe = new CompoundTag();
            crateBe.put("inventory", handler(36, inSlot(0, stack("hbm_m:uranium_ingot", 16, null)), inSlot(5, stack("hbm_m:advanced_alloy_ingot", 2, null))));
            f.machine(crate, "hbm_m:crate_iron", "hbm_m:iron_crate_be", crateBe);
            CompoundTag rodBe = compound("heat", 250.0, "reasimWater", 0, "reasimSteam", 0, "lidState", 1, "fluxQuantity", 4.5, "fluxMod", 0.25,
                    "hasRod", true, "explodeOnBroken", true);
            rodBe.put("fuelSlot", stack("hbm_m:rbmk_fuel_ueu", 1, compound("yield", 1000.0, "xenon", 3.5, "core", 250.0, "hull", 240.0)));
            f.machine(rod, "hbm_m:rbmk_element", "hbm_m:rbmk_rod_be", rodBe);
            CompoundTag storageBe = compound("heat", 20.0, "reasimWater", 0, "reasimSteam", 0, "lidState", 1);
            ListTag slots = new ListTag();
            slots.add(compound("s", (Object) ByteTag.valueOf((byte) 2), "item", stack("hbm_m:rbmk_fuel_ueu", 1, null)));
            storageBe.put("slots", slots);
            f.machine(storage, "hbm_m:rbmk_storage", "hbm_m:rbmk_storage_be", storageBe);
            CompoundTag zirnoxBe = compound("heat", 200, "pressure", 30, "isOn", false, "redstonePowered", false, "output", 0);
            CompoundTag water = new CompoundTag();
            tank(water, "water", "minecraft:water", 20000, 64000);
            zirnoxBe.put("WaterTank", water);
            CompoundTag co2 = new CompoundTag();
            tank(co2, "co2", "hbm_m:carbondioxide", 9000, 16000);
            zirnoxBe.put("Co2Tank", co2);
            zirnoxBe.put("inventory", handler(28, inSlot(0, stack("hbm_m:rod_zirnox_les_fuel", 1, compound("life", 4914)))));
            f.machine(zirnox, "hbm_m:zirnox", "hbm_m:zirnox_be", zirnoxBe, "facing", "north");
            CompoundTag nukeBe = new CompoundTag();
            ListTag nukeItems = new ListTag();
            CompoundTag core = stack("hbm_m:fat_man_core", 1, null);
            core.putByte("Slot", (byte) 5);
            nukeItems.add(core);
            nukeBe.put("Items", nukeItems);
            f.machine(nuke, "hbm_m:nuke_fat_man", "hbm_m:nuke_fat_man_be", nukeBe, "facing", "north");
            CompoundTag crucibleBe = compound("heat", 1500, "progress", 0, "fillLevel", 0.04f, "fillColor", -4737097);
            ListTag molten = new ListTag();
            // the port counts 1,000 per ingot: 4 ingots of iron, 1 of steel and 13 more
            molten.add(compound("mat_id", 2600, "mat_amount", 4000));
            molten.add(compound("mat_id", 30, "mat_amount", 1013));
            molten.add(compound("mat_id", 999999, "mat_amount", 1));
            crucibleBe.put("molten", molten);
            crucibleBe.put("inventory", handler(9, inSlot(0, stack("minecraft:iron_ingot", 1, null))));
            f.machine(crucible, "hbm_m:crucible", "hbm_m:crucible_be", crucibleBe, "facing", "north");
            f.machine(valve, "hbm_m:fluid_valve", "hbm_m:fluid_valve_be", compound("FluidType", "hbm_m:crude_oil", "ValveOpen", true));
            world = convert(helper, f);

            Map<BlockPos, CompoundTag> bes = new HashMap<>();
            Map<BlockPos, CompoundTag> states = new HashMap<>();
            for (BlockPos pos : List.of(press, tank, battery, centrifuge, duct, crate, rod, storage, zirnox, nuke, crucible, valve)) {
                CompoundTag chunk = ModernizedFixtures.readChunk(world, "region", new ChunkPos(pos));
                bes.putAll(ModernizedFixtures.blockEntities(chunk));
                states.put(pos, ModernizedFixtures.stateAt(chunk, pos));
            }
            CompoundTag p = bes.get(press);
            helper.assertTrue(p != null && p.getInt("burnTime") == 1600 && p.getInt("progress") == 12, "press settings: " + p);
            Map<Integer, CompoundTag> pressItems = slots(p);
            helper.assertTrue("minecraft:coal".equals(id(pressItems, 0)) && "hbm:stamp_iron_flat".equals(id(pressItems, 1))
                    && "hbm:plate_iron".equals(id(pressItems, 3)), "press slots follow 1.7: " + pressItems);
            CompoundTag t = bes.get(tank);
            helper.assertTrue(t != null && t.getInt("tank") == 128000 && "hbm:oil".equals(t.getString("tank_type")) && t.getShort("mode") == 2
                    && t.getBoolean("exploded") && t.getBoolean("onFire"), "fluid tank keeps its oil, mode and its torn, burning hull: " + t);
            CompoundTag b = bes.get(battery);
            helper.assertTrue(b != null && b.getLong("power") == 86716L && b.getShort("redLow") == 1 && b.getShort("redHigh") == 2
                    && "HIGH".equalsIgnoreCase(b.getString("priority")) && slots(b).containsKey(1) && !slots(b).containsKey(0),
                    "battery: power, modes, priority, the charged item stays in slot 1: " + b);
            Map<Integer, CompoundTag> centrifugeItems = slots(bes.get(centrifuge));
            helper.assertTrue("minecraft:iron_ore".equals(id(centrifugeItems, 0)) && centrifugeItems.containsKey(1),
                    "centrifuge input and battery swap places: " + bes.get(centrifuge) + " " + states.get(centrifuge));
            helper.assertTrue("hbm:oil".equals(bes.get(duct).getString("type")), "a duct keeps its fluid: " + bes.get(duct));
            helper.assertTrue("hbm:oil".equals(bes.get(valve).getString("type")) && "true".equals(states.get(valve).getCompound("Properties").getString("open")),
                    "an open valve stays open and keeps its fluid: " + bes.get(valve) + " " + states.get(valve));
            Map<Integer, CompoundTag> crateItems = slots(bes.get(crate));
            helper.assertTrue(crateItems.size() == 1 && "hbm:ingot_uranium".equals(id(crateItems, 0)), "crate stacks: " + crateItems);
            CompoundTag r = bes.get(rod);
            helper.assertTrue(r != null && r.getBoolean("hasRod") && r.getDouble("heat") == 250.0 && slots(r).containsKey(0),
                    "rod keeps heat and its fuel in slot 0: " + r);
            CompoundTag fuel = slots(r).get(0);
            helper.assertTrue(fuel.toString().contains("1000.0") || fuel.toString().contains("1000.0d"), "the rod's depletion converts: " + fuel);
            helper.assertTrue(slots(bes.get(storage)).containsKey(2), "storage slots list into slots: " + bes.get(storage));
            CompoundTag z = bes.get(zirnox);
            helper.assertTrue(z != null && z.getInt("water") == 20000 && z.getInt("carbondioxide") == 9000 && z.getInt("heat") == 200
                    && z.getInt("pressure") == 30, "zirnox tanks from their compounds: " + z);
            helper.assertTrue(slots(bes.get(nuke)).containsKey(5), "the Fat Man keeps its core in slot 5: " + bes.get(nuke));
            CompoundTag c = bes.get(crucible);
            helper.assertTrue(c != null && c.toString().contains("iron") && c.toString().contains("steel") && slots(c).containsKey(1),
                    "crucible keeps its molten iron and steel, by the port's own material numbers, and slot 1: " + c);
            List<Integer> amounts = new ArrayList<>();
            for (Tag was : c.getList("was", Tag.TAG_COMPOUND)) amounts.add(((CompoundTag) was).getInt("amount"));
            helper.assertTrue(amounts.equals(List.of(288, 72)), "molten amounts in 1.7's quanta (72 per ingot): " + amounts);

            // what was written is what Continuum keeps
            for (Map.Entry<BlockPos, CompoundTag> e : bes.entrySet()) {
                if (!states.containsKey(e.getKey())) continue;
                BlockState state = Continuum.state(states.get(e.getKey()));
                BlockEntity loaded = BlockEntities.load(e.getKey(), state, e.getValue().copy(), helper.getLevel().registryAccess());
                helper.assertTrue(loaded != null, "Continuum loads " + e.getValue().getString("id"));
                Map<String, Tag> lost = NbtDiff.lost(e.getValue(), BlockEntities.saveWithoutMetadata(loaded, helper.getLevel().registryAccess()), BE_KEYS);
                helper.assertTrue(lost.isEmpty(), e.getValue().getString("id") + " round trip lost " + lost);
            }
            Map<String, List<CompoundTag>> parked = ModernizedFixtures.parked(world, names().leftovers());
            helper.assertTrue(parked.getOrDefault("stack", List.of()).stream().anyMatch(s -> s.getString("id").equals("hbm_m:advanced_alloy_ingot")),
                    "a port-only stack in a crate is parked: " + parked.keySet());
            helper.assertTrue(parked.getOrDefault("block_entity_data", List.of()).stream().anyMatch(s -> s.toString().contains("999999")),
                    "an unknown molten material is parked");
            helper.assertTrue(parked.getOrDefault("block_entity_data", List.of()).stream().anyMatch(s -> s.toString().contains("mat_amount:13")),
                    "molten metal short of a quantum is parked");
            helper.assertTrue(parked.getOrDefault("block_entity_data", List.of()).stream().noneMatch(s -> s.getCompound("nbt").contains("pressPosition")),
                    "derived values are not parked");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            ModernizedFixtures.delete(world);
        }
        helper.succeed();
    }

    private static String id(Map<Integer, CompoundTag> slots, int slot) {
        CompoundTag stack = slots.get(slot);
        return stack == null ? "" : stack.getString("id");
    }

    private static Map<Integer, CompoundTag> slots(CompoundTag be) {
        Map<Integer, CompoundTag> out = new HashMap<>();
        if (be == null) return out;
        for (Tag t : be.getCompound("inventory").getList("Items", Tag.TAG_COMPOUND)) out.put(((CompoundTag) t).getInt("Slot"), (CompoundTag) t);
        return out;
    }

    /** A refinery whose port cells lie where Continuum's footprint faces east, while the port's core says north. */
    private static void multiblockFacing(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(4, 1, 4));
        Path world = null;
        try {
            CompoundTag east = new CompoundTag();
            east.putString("facing", "east");
            // the first port core whose Continuum footprint is not the same under every facing
            String port = null;
            Map<Long, CompoundTag> cells = Map.of();
            BlockTable blocks = source().tables().blocks;
            for (Map.Entry<String, List<BlockTable.Row>> e : blocks.rows().entrySet()) {
                BlockTable.Row row = e.getValue().get(0);
                if (blocks.action(row) != BlockTable.Action.CORE || !Continuum.properties(row.target()).containsKey("facing")) continue;
                Map<Long, CompoundTag> turned = Continuum.footprint(row.target(), east, at.asLong(), null);
                boolean unique = !turned.isEmpty();
                for (String other : List.of("north", "south", "west")) {
                    CompoundTag p = new CompoundTag();
                    p.putString("facing", other);
                    if (turned.keySet().equals(Continuum.footprint(row.target(), p, at.asLong(), null).keySet())) unique = false;
                }
                if (!unique) continue;
                port = e.getKey();
                cells = turned;
                break;
            }
            helper.assertTrue(port != null, "some port core turns its cells with its facing");
            ModernizedFixtures f = new ModernizedFixtures("0.2.1-alpha");
            f.block(at, port, "facing", "north");
            for (long cell : cells.keySet()) {
                CompoundTag part = new CompoundTag();
                part.put("ControllerPos", compound("X", at.getX(), "Y", at.getY(), "Z", at.getZ()));
                part.putString("PartRole", "DEFAULT");
                f.machine(BlockPos.of(cell), "hbm_m:universal_machine_part", "hbm_m:universal_machine_part_be", part, "facing", "north", "passable", "false");
            }
            world = convert(helper, f);
            CompoundTag chunk = ModernizedFixtures.readChunk(world, "region", new ChunkPos(at));
            CompoundTag core = ModernizedFixtures.stateAt(chunk, at);
            helper.assertTrue("east".equals(core.getCompound("Properties").getString("facing")), "the core turns to its cells: " + core);
            for (long cell : cells.keySet()) {
                CompoundTag air = ModernizedFixtures.stateAt(ModernizedFixtures.readChunk(world, "region", new ChunkPos(BlockPos.of(cell))), BlockPos.of(cell));
                helper.assertTrue(air.getString("Name").equals("minecraft:air"), "port cell " + BlockPos.of(cell).toShortString() + " waits for the live rebuild: " + air);
            }
            String report = Files.readString(world.resolve(names().report()));
            helper.assertTrue(report.contains("multiblocks rebuilt 1") && report.contains("multiblock cores turned to their cells 1"),
                    "the report counts the rebuild and the turn");
            helper.assertTrue(!ModernizedFixtures.parked(world, names().leftovers()).containsKey("block_entity"),
                    "cell data is rebuilt, not parked");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            ModernizedFixtures.delete(world);
        }
        helper.succeed();
    }

    /** Every data form the port writes on a stack, in a chest. */
    private static void itemForms(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        Path world = null;
        try {
            ModernizedFixtures f = new ModernizedFixtures("0.2.1-alpha");
            List<CompoundTag> forms = new ArrayList<>();
            forms.add(stack("hbm_m:battery_lithium", 1, compound("energy", 125000L)));
            forms.add(stack("hbm_m:t51_helmet", 1, compound("charge", 500000L, "hbm_armor_mods",
                    compound("mod_slot_5", stack("hbm_m:cladding_rubber", 1, null), "mod_slot_8", stack("hbm_m:armor_battery_mk3", 1, null)))));
            forms.add(stack("hbm_m:fluid_barrel", 1, compound("Fluid", compound("id", "hbm_m:diesel", "amount", 8000L))));
            forms.add(stack("hbm_m:fluid_duct", 16, compound("FluidType", "hbm_m:crude_oil")));
            forms.add(stack("hbm_m:fluid_identifier", 1, compound("fluid1", "crude_oil", "fluid2", "water")));
            forms.add(stack("hbm_m:rbmk_fuel_ueu", 1, compound("yield", 99.0, "xenon", 1.0, "core", 20.0, "hull", 20.0)));
            forms.add(stack("hbm_m:rod_zirnox_les_fuel", 1, compound("life", 4914)));
            forms.add(stack("hbm_m:designator", 1, compound("xCoord", 2168, "zCoord", -2000)));
            forms.add(stack("hbm_m:detonator", 1, compound("DetPosX", 30, "DetPosY", -60, "DetPosZ", 40, "HasTarget", true)));
            forms.add(stack("hbm_m:sat_chip", 1, compound("freq", 1337)));
            forms.add(stack("hbm_m:blueprint_folder", 1, compound("blueprintPool", "steel")));
            CompoundTag crateData = new CompoundTag();
            crateData.put("inventory", handler(36, inSlot(2, stack("hbm_m:uranium_ingot", 4, null))));
            forms.add(stack("hbm_m:crate_iron", 1, compound("BlockEntityTag", crateData)));
            forms.add(stack("hbm_m:rad_absorber", 1, compound("BlockStateTag", compound("tier", "green"))));
            CompoundTag named = compound("display", compound("Name", "{\"text\":\"Spare\"}"), "Damage", 3, "AOEEnabled", true);
            if (Platform.isModLoaded("neoforge")) {
                forms.add(compound("id", "hbm_m:alloy_pickaxe", "components",
                        compound("minecraft:custom_name", "{\"text\":\"Spare\"}", "minecraft:damage", 3,
                                "minecraft:custom_data", compound("AOEEnabled", true))));
            } else {
                forms.add(stack("hbm_m:alloy_pickaxe", 1, named));
            }
            // the port reads a missing charge as empty, except on power armor with no tag at all
            forms.add(stack("hbm_m:battery_lithium", 1, null));
            forms.add(stack("hbm_m:t51_chestplate", 1, compound("Damage", 0)));
            forms.add(stack("hbm_m:t51_chestplate", 1, null));
            CompoundTag chest = new CompoundTag();
            ListTag items = new ListTag();
            for (int i = 0; i < forms.size(); i++) {
                CompoundTag s = forms.get(i);
                s.putByte("Slot", (byte) i);
                items.add(s);
            }
            chest.put("Items", items);
            f.machine(at, "minecraft:chest", "minecraft:chest", chest, "facing", "north");
            world = convert(helper, f);

            CompoundTag converted = ModernizedFixtures.blockEntities(ModernizedFixtures.readChunk(world, "region", new ChunkPos(at))).get(at);
            Map<Integer, ItemStack> out = new HashMap<>();
            for (Tag t : converted.getList("Items", Tag.TAG_COMPOUND))
                out.put((int) ((CompoundTag) t).getByte("Slot"), PortStacks.read((CompoundTag) t, helper.getLevel().registryAccess()));
            helper.assertTrue(ModDataComponents.BATTERY_CHARGE.getOr(out.get(0), 0L) == 125000L, "battery charge: " + out.get(0));
            helper.assertTrue(ModDataComponents.ARMOR_CHARGE.getOr(out.get(1), 0L) == 500000L && ModDataComponents.ARMOR_MODS.has(out.get(1)),
                    "power armor charge and modules: " + out.get(1));
            helper.assertTrue(ModDataComponents.fluid(out.get(2)) == Fluids.byRegistryName("hbm:diesel") && ModDataComponents.fluidAmount(out.get(2)) == 8000,
                    "barrel fluid and amount: " + out.get(2));
            helper.assertTrue(ModDataComponents.fluid(out.get(3)) == Fluids.byRegistryName("hbm:oil") && out.get(3).getCount() == 16, "duct fluid: " + out.get(3));
            helper.assertTrue(ModDataComponents.FLUID_IDENTIFIER.has(out.get(4)), "identifier fluids: " + out.get(4));
            helper.assertTrue(ModDataComponents.RBMK_FUEL.get(out.get(5)).map(d -> d.yield() == 99.0).orElse(false), "rod depletion: " + out.get(5));
            helper.assertTrue(ModDataComponents.zirnoxLife(out.get(6)) == 4914, "zirnox life: " + out.get(6));
            helper.assertTrue(ModDataComponents.DESIGNATOR_X.getOr(out.get(7), 0) == 2168, "designator target: " + out.get(7));
            helper.assertTrue(ModDataComponents.DETONATOR_TARGET.has(out.get(8)), "detonator target: " + out.get(8));
            helper.assertTrue(ModDataComponents.SAT_FREQUENCY.getOr(out.get(9), 0) == 1337, "chip frequency: " + out.get(9));
            helper.assertTrue(BuiltInRegistries.ITEM.getKey(out.get(10).getItem()).toString().equals("hbm:blueprints")
                    && "steel".equals(ModDataComponents.BLUEPRINT_POOL.getOr(out.get(10), "")), "the pool folder is 1.7's blueprints with its pool: " + out.get(10));
            helper.assertTrue(PortStacks.save(out.get(11), helper.getLevel().registryAccess()).toString().contains("hbm:ingot_uranium"), "crate contents: " + out.get(11));
            helper.assertTrue(BuiltInRegistries.ITEM.getKey(out.get(12).getItem()).toString().equals("hbm:rad_absorber_green"), "absorber tier: " + out.get(12));
            helper.assertTrue(ItemStacks.customName(out.get(13)) != null && out.get(13).getDamageValue() == 3, "vanilla name and damage carried: " + converted.getList("Items", Tag.TAG_COMPOUND).getCompound(13));
            helper.assertTrue(ModDataComponents.BATTERY_CHARGE.has(out.get(14)) && ModDataComponents.BATTERY_CHARGE.getOr(out.get(14), -1L) == 0L,
                    "an untagged port battery is empty: " + out.get(14));
            helper.assertTrue(ModDataComponents.ARMOR_CHARGE.getOr(out.get(15), -1L) == 0L, "tagged power armor without charge is empty: " + out.get(15));
            helper.assertTrue(!ModDataComponents.ARMOR_CHARGE.has(out.get(16)), "untagged power armor stays full: " + out.get(16));
            Map<String, List<CompoundTag>> parked = ModernizedFixtures.parked(world, names().leftovers());
            helper.assertTrue(parked.getOrDefault("stack_data", List.of()).stream().anyMatch(r -> r.getCompound("nbt").contains("AOEEnabled")),
                    "port-only tool modes are parked beside the stack: " + parked.keySet());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            ModernizedFixtures.delete(world);
        }
        helper.succeed();
    }

    private static void entities(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(2, 1, 2));
        Path world = null;
        try {
            ModernizedFixtures f = new ModernizedFixtures("0.2.1-alpha");
            f.block(at.below(), "minecraft:stone");
            CompoundTag zombie = compound("id", "minecraft:zombie", "Health", 20.0f);
            CompoundTag forgeData = new CompoundTag();
            forgeData.put("NTM_EXT_LIVING", compound("radiation", 120.0f, "radEnv", 1.0f, "radBuf", 0.5f, "asbestos", 30, "blackLung", 40, "digamma", 0.25f));
            zombie.put("ForgeData", forgeData);
            ListTag effects = new ListTag();
            effects.add(compound("Id", 33, "forge:id", "hbm_m:radaway", "Amplifier", (Object) ByteTag.valueOf((byte) 0), "Duration", 600));
            zombie.put("ActiveEffects", effects);
            ListTag hand = new ListTag();
            hand.add(stack("hbm_m:uranium_ingot", 1, null));
            hand.add(new CompoundTag());
            zombie.put("HandItems", hand);
            f.entity(at, zombie);
            CompoundTag flying = compound("id", "hbm_m:missile_generic", "TargetX", 100, "TargetZ", -50, "Velocity", 1.5, "LaunchFacing", "north");
            ListTag motion = new ListTag();
            for (double d : new double[]{0.4, 1.8, 0.2}) motion.add(DoubleTag.valueOf(d));
            flying.put("Motion", motion);
            f.entity(at, flying);
            f.entity(at, compound("id", "hbm_m:nolo"));
            world = convert(helper, f);
            ListTag list = ModernizedFixtures.readChunk(world, "entities", new ChunkPos(at)).getList("Entities", Tag.TAG_COMPOUND);
            helper.assertTrue(list.size() == 3 && list.getCompound(2).getString("id").equals("minecraft:fox"), "the nolo is a fox, the rest convert: " + list);
            CompoundTag z = list.getCompound(0);
            helper.assertTrue(z.getCompound("HbmLivingProps").getDouble("rads") == 120.0 && z.getCompound("HbmLivingProps").getInt("blacklung") == 40
                    && !z.getCompound("ForgeData").contains("NTM_EXT_LIVING"), "living props: " + z.getCompound("HbmLivingProps"));
            helper.assertTrue("hbm:radaway".equals(z.getList("ActiveEffects", Tag.TAG_COMPOUND).getCompound(0).getString("forge:id")), "effects renamed");
            helper.assertTrue("hbm:ingot_uranium".equals(z.getList("HandItems", Tag.TAG_COMPOUND).getCompound(0).getString("id")), "held stacks convert");
            CompoundTag missile = list.getCompound(1);
            helper.assertTrue(missile.getString("id").equals("hbm:entity_missile_generic") && missile.getInt("tX") == 100 && missile.getInt("tZ") == -50,
                    "missile target under Continuum's keys: " + missile);
            Vec3 moving = EntityType.create(missile, helper.getLevel()).map(Entity::getDeltaMovement).orElse(Vec3.ZERO);
            helper.assertTrue(moving.distanceTo(new Vec3(0.4, 1.8, 0.2)) < 1e-6, "the missile flies on with its motion: " + moving);
            Map<String, List<CompoundTag>> parked = ModernizedFixtures.parked(world, names().leftovers());
            helper.assertTrue(parked.getOrDefault("entity_data", List.of()).stream().anyMatch(r -> r.getCompound("nbt").contains("LaunchFacing")),
                    "a missile's own values with no Continuum key are parked");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            ModernizedFixtures.delete(world);
        }
        helper.succeed();
    }

    /** State Continuum's entities read under their own keys: Soyuz flight and cargo, fallout, vortices, airstrikes, carried blocks. */
    private static void entityState(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(2, 1, 2));
        Path world = null;
        try {
            ModernizedFixtures f = new ModernizedFixtures("0.2.1-alpha");
            f.block(at.below(), "minecraft:stone");
            CompoundTag cargo = stack("hbm_m:uranium_ingot", 5, null);
            cargo.putInt("Slot", 3);
            ListTag payload = new ListTag();
            payload.add(cargo);
            CompoundTag soyuz = compound("id", "hbm_m:soyuz", "mode", 1, "targetX", 300, "targetZ", -20, "acceleration", 0.5);
            soyuz.put("payload", payload);
            f.entity(at, soyuz);
            CompoundTag landed = cargo.copy();
            landed.putInt("Slot", 2);
            ListTag capsulePayload = new ListTag();
            capsulePayload.add(landed);
            CompoundTag capsule = compound("id", "hbm_m:soyuz_capsule");
            capsule.put("payload", capsulePayload);
            f.entity(at, capsule);
            CompoundTag rain = compound("id", "hbm_m:nuke_fallout_rain", "Scale", 200);
            rain.putIntArray("Chunks", new int[]{1, 2, 3, 4});
            rain.putIntArray("OuterChunks", new int[]{5, 6});
            f.entity(at, rain);
            f.entity(at, compound("id", "hbm_m:vortex", "Size", 3.5f, "BreaksBlocks", true, "ShrinkRate", 0.01f));
            f.entity(at, compound("id", "hbm_m:raging_vortex", "Size", 2.0f, "BreaksBlocks", false, "ShrinkRate", 0.02f, "VortexTimer", 77));
            f.entity(at, compound("id", "hbm_m:digamma_quasar", "Size", 5.0f, "BreaksBlocks", false));
            f.entity(at, compound("id", "hbm_m:airstrikenuke", "TargetX", 10, "TargetY", 64, "TargetZ", 10));
            CompoundTag rubble = compound("id", "hbm_m:rubble");
            rubble.put("BlockState", compound("Name", "hbm_m:uranium_ore"));
            f.entity(at, rubble);
            CompoundTag falling = compound("id", "hbm_m:falling_sellafit", "Time", 5);
            falling.put("BlockState", compound("Name", "hbm_m:uranium_ore"));
            f.entity(at, falling);
            world = convert(helper, f);
            Map<String, CompoundTag> byId = new HashMap<>();
            for (Tag t : ModernizedFixtures.readChunk(world, "entities", new ChunkPos(at)).getList("Entities", Tag.TAG_COMPOUND))
                byId.put(((CompoundTag) t).getString("id"), (CompoundTag) t);
            CompoundTag s1 = byId.get("hbm:entity_soyuz");
            helper.assertTrue(s1 != null && s1.getInt("targetX") == 300 && s1.getInt("targetZ") == -20 && s1.getInt("mode") == 1,
                    "the Soyuz keeps its target and mode: " + s1);
            ListTag items = s1.getList("items", Tag.TAG_COMPOUND);
            helper.assertTrue(items.size() == 18 && "hbm:ingot_uranium".equals(items.getCompound(3).getString("id")), "the Soyuz keeps its cargo by slot: " + items);
            CompoundTag c = byId.get("hbm:entity_soyuz_capsule");
            CompoundTag entry = c == null ? new CompoundTag() : c.getList("items", Tag.TAG_COMPOUND).getCompound(0);
            helper.assertTrue(entry.getByte("slot") == 2 && "hbm:ingot_uranium".equals(entry.getCompound("item").getString("id")), "the capsule lands its cargo: " + c);
            CompoundTag r = byId.get("hbm:entity_fallout_rain");
            helper.assertTrue(r != null && r.getInt("scale") == 200 && Arrays.equals(r.getIntArray("chunks"), new int[]{1, 2, 3, 4})
                    && Arrays.equals(r.getIntArray("outerChunks"), new int[]{5, 6}), "fallout keeps its scale and gathered chunks: " + r);
            CompoundTag v = byId.get("hbm:entity_vortex");
            helper.assertTrue(v != null && v.getFloat("size") == 3.5f && v.getFloat("shrinkRate") == 0.01f && v.getBoolean("breaksBlocks"), "the vortex keeps its size: " + v);
            CompoundTag rv = byId.get("hbm:entity_raging_vortex");
            helper.assertTrue(rv != null && rv.getInt("vortexTimer") == 77 && rv.getFloat("size") == 2.0f, "the raging vortex keeps its timer: " + rv);
            CompoundTag q = byId.get("hbm:entity_digamma_quasar");
            helper.assertTrue(q != null && q.getFloat("size") == 5.0f && !q.getBoolean("breaksBlocks"), "the quasar keeps its size and spares blocks: " + q);
            CompoundTag bomber = byId.get("hbm:entity_bomber");
            helper.assertTrue(bomber != null && "ABOMB".equals(bomber.getString("payload")), "the nuclear airstrike drops its bomb: " + bomber);
            CompoundTag rb = byId.get("hbm:entity_rubble");
            helper.assertTrue(rb != null && rb.getString("blockState").startsWith("hbm:ore_uranium"), "rubble carries its block: " + rb);
            CompoundTag fb = byId.get("minecraft:falling_block");
            helper.assertTrue(fb != null && "hbm:ore_uranium".equals(fb.getCompound("BlockState").getString("Name")), "a falling block carries its block: " + fb);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            ModernizedFixtures.delete(world);
        }
        helper.succeed();
    }

    private static void player(GameTestHelper helper) {
        Path world = null;
        try {
            ModernizedFixtures f = new ModernizedFixtures("0.2.1-alpha");
            CompoundTag player = new CompoundTag();
            CompoundTag forgeData = compound("hbm_m_join_motd_shown", true, "hbm_has_geiger_device", true, "hbm_geiger_check_tick", 40L);
            forgeData.put("hbm_m_player_radiation", compound("radiationLevel", 321.5f));
            // every player who ticked in the port has NTM_EXT_LIVING too, without a radiation of its own
            forgeData.put("NTM_EXT_LIVING", compound("radEnv", 2.5, "radBuf", 1.5));
            player.put("ForgeData", forgeData);
            ListTag inv = new ListTag();
            CompoundTag held = stack("hbm_m:t51_chestplate", 1, compound("charge", 1000L, "hbm_armor_mods", compound("mod_slot_5", stack("hbm_m:cladding_rubber", 1, null))));
            held.putByte("Slot", (byte) 102);
            inv.add(held);
            player.put("Inventory", inv);
            ListTag ender = new ListTag();
            CompoundTag e = stack("hbm_m:steel_ingot", 9, null);
            e.putByte("Slot", (byte) 0);
            ender.add(e);
            player.put("EnderItems", ender);
            ListTag effects = new ListTag();
            effects.add(compound("Id", 34, "forge:id", "hbm_m:taint", "Duration", 100));
            player.put("ActiveEffects", effects);
            f.player(PLAYER, player);
            f.file("advancements/" + PLAYER + ".json", "{\"hbm_m:radiation_200\":{\"criteria\":{\"rad\":\"2026-01-01 00:00:00 +0000\"},\"done\":true},"
                    + "\"hbm_m:recipes/misc/plate_steel\":{\"criteria\":{\"has\":\"2026-01-01 00:00:00 +0000\"},\"done\":true},\"DataVersion\":3465}");
            f.file("stats/" + PLAYER + ".json", "{\"stats\":{\"minecraft:mined\":{\"hbm_m:uranium_ore\":3}},\"DataVersion\":3465}");
            world = convert(helper, f);
            CompoundTag out = AtomicNbt.readCompressed(world.resolve("playerdata/" + PLAYER + ".dat"));
            helper.assertTrue(out.getCompound("HbmLivingProps").getDouble("rads") == 321.5 && out.getCompound("HbmLivingProps").getDouble("envRads") == 2.5,
                    "player radiation: " + out.getCompound("HbmLivingProps"));
            CompoundTag data = out.getCompound("ForgeData");
            helper.assertTrue(data.isEmpty(), "the port's player keys are gone from ForgeData: " + data);
            CompoundTag armor = out.getList("Inventory", Tag.TAG_COMPOUND).getCompound(0);
            ItemStack chest = PortStacks.read(armor, helper.getLevel().registryAccess());
            helper.assertTrue(armor.getByte("Slot") == 102 && ModDataComponents.ARMOR_MODS.has(chest), "worn armor keeps its modules: " + armor);
            helper.assertTrue("hbm:ingot_steel".equals(out.getList("EnderItems", Tag.TAG_COMPOUND).getCompound(0).getString("id")), "ender chest converts");
            helper.assertTrue("hbm:taint".equals(out.getList("ActiveEffects", Tag.TAG_COMPOUND).getCompound(0).getString("forge:id")), "effects renamed");
            JsonObject adv = JsonParser.parseString(Files.readString(world.resolve("advancements/" + PLAYER + ".json"))).getAsJsonObject();
            helper.assertTrue(adv.has("hbm:rad_poison") && !adv.has("hbm_m:recipes/misc/plate_steel"), "advancements: " + adv.keySet());
            JsonObject stats = JsonParser.parseString(Files.readString(world.resolve("stats/" + PLAYER + ".json"))).getAsJsonObject();
            helper.assertTrue(stats.toString().contains("hbm:ore_uranium"), "stats renamed: " + stats);
            Map<String, List<CompoundTag>> parked = ModernizedFixtures.parked(world, names().leftovers());
            helper.assertTrue(parked.getOrDefault("player_data", List.of()).size() == 3, "join flag and geiger scratch parked: " + parked.get("player_data"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            ModernizedFixtures.delete(world);
        }
        helper.succeed();
    }

    private static void radiationAndSavedData(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        Path world = null;
        try {
            ModernizedFixtures f = new ModernizedFixtures("0.2.1-alpha");
            ChunkPos chunk = new ChunkPos(at);
            f.block(at, "hbm_m:uranium_ore");
            f.radiation(chunk, 250.0f);
            CompoundTag sats = compound("satCount", 2, "sat_id_0", 0, "sat_freq_0", 87001, "sat_id_1", 0, "sat_freq_1", 87002);
            sats.put("sat_data_0", compound("used", false));
            sats.put("sat_data_1", compound("used", true));
            f.data("hbm_modernized_satellites", sats);
            CompoundTag nets = new CompoundTag();
            nets.putLongArray("nodes", new long[]{1L, 2L});
            f.data("hbm_modernized_energy_networks", nets);
            world = convert(helper, f);
            CompoundTag converted = ModernizedFixtures.readChunk(world, "region", chunk);
            helper.assertTrue(!converted.contains("ForgeCaps") || !converted.getCompound("ForgeCaps").contains("hbm_m:chunk_radiation"),
                    "the port's chunk capability is gone");
            helper.assertTrue("hbm:crater".equals(converted.getList("sections", Tag.TAG_COMPOUND).getCompound(0).getCompound("biomes")
                    .getList("palette", Tag.TAG_STRING).getString(0)), "crater biome renamed");
            double rad = RadiationSystemNT.getRadForCoord(helper.getLevel(), new BlockPos(chunk.getMiddleBlockX(), at.getY(), chunk.getMiddleBlockZ()));
            helper.assertTrue(rad > 0, "the chunk's radiation is set in its pockets: " + rad);
            ChunkRadiation.chunk(helper.getLevel(), chunk.x, chunk.z, 0, false);
            SatelliteSavedData satellites = SatelliteSavedData.get(helper.getLevel());
            helper.assertTrue(satellites.getSatFromFreq(87001) != null && satellites.getSatFromFreq(87002) != null, "both Geralds are in orbit");
            Map<String, List<CompoundTag>> parked = ModernizedFixtures.parked(world, names().leftovers());
            helper.assertTrue(parked.getOrDefault("saved_data", List.of()).size() == 2, "both port files are parked whole");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            ModernizedFixtures.delete(world);
        }
        helper.succeed();
    }

    /** 0.2.0 layouts: bare fluid names, tanks without their compounds, keys 0.2.1 dropped. */
    private static void older020(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        Path world = null;
        try {
            ModernizedFixtures f = new ModernizedFixtures("0.2.0-alpha");
            CompoundTag gascent = compound("energy", 100000L, "capacity", 100000L, "progress", 0, "didProcess", false, "maxProgress", 100,
                    "anim", 0.0f, "prevAnim", 0.0f);
            gascent.putInt("inputTank_amount", 1000);
            gascent.putString("inputTank_type", "none");
            f.machine(at, "hbm_m:gas_centrifuge", "hbm_m:gas_centrifuge_be", gascent, "facing", "north");
            // 0.2.0 kept one material stack: two ingots of iron in the port's 1,000 per ingot
            CompoundTag basin = compound("castProgress", 7, "fillLevel", 0.0f, "fillColor", -4095178);
            basin.put("material", compound("mat_id", 2600, "mat_amount", 2000));
            f.machine(at.east(), "hbm_m:foundry_basin", "hbm_m:foundry_basin_be", basin);
            CompoundTag crucibleBe = compound("heat", 1500, "progress", 0, "fillLevel", 0.04f, "fillColor", -4737097);
            crucibleBe.put("material", compound("mat_id", 30, "mat_amount", 4000));
            f.machine(at.east(4), "hbm_m:crucible", "hbm_m:crucible_be", crucibleBe, "facing", "north");
            CompoundTag zirnox = compound("heat", 50, "pressure", 10, "isOn", false, "redstonePowered", false, "output", 0, "co2", 16000L);
            tank(zirnox, "water", "water", 300, 64000);
            f.machine(at.east(2), "hbm_m:zirnox", "hbm_m:zirnox_be", zirnox, "facing", "north");
            CompoundTag boiler = new CompoundTag();
            CompoundTag water = new CompoundTag();
            tank(water, "water", "minecraft:water", 80, 100);
            boiler.put("WaterTank", water);
            CompoundTag steam = new CompoundTag();
            tank(steam, "steam", "hbm_m:steam", 4000, 16000);
            boiler.put("SteamTank", steam);
            f.machine(at.east(3), "hbm_m:solar_boiler", "hbm_m:solar_boiler_be", boiler);
            f.radiation(new ChunkPos(at), 40.0f, 600.0f);
            world = convert(helper, f);
            BlockPos middle = new BlockPos(new ChunkPos(at).getMiddleBlockX(), at.getY(), new ChunkPos(at).getMiddleBlockZ());
            double rad = RadiationSystemNT.getRadForCoord(helper.getLevel(), middle);
            ChunkRadiation.chunk(helper.getLevel(), new ChunkPos(at).x, new ChunkPos(at).z, 0, false);
            helper.assertTrue(rad > 30 && rad < 100, "0.2.0's chunk radiation is its ambient value, its blocks' sum a cache: " + rad);
            Map<BlockPos, CompoundTag> bes = new HashMap<>();
            for (ChunkPos chunk : Set.copyOf(List.of(new ChunkPos(at), new ChunkPos(at.east(4)))))
                bes.putAll(ModernizedFixtures.blockEntities(ModernizedFixtures.readChunk(world, "region", chunk)));
            helper.assertTrue(bes.get(at) != null && bes.get(at).getLong("power") == 100000L, "0.2.0 gas centrifuge converts: " + bes.get(at));
            helper.assertTrue(bes.get(at.east(2)) != null && bes.get(at.east(2)).getInt("water") == 300, "0.2.0 bare fluid names resolve: " + bes.get(at.east(2)));
            helper.assertTrue(bes.get(at.east(2)).getInt("carbondioxide") == 16000, "0.2.0's bare co2 long fills the CO2 tank: " + bes.get(at.east(2)));
            helper.assertTrue(bes.get(at.east()) != null && bes.get(at.east()).getInt("amount") == 144 && bes.get(at.east()).toString().contains("iron"),
                    "0.2.0 basin metal in 1.7's quanta: " + bes.get(at.east()));
            CompoundTag molten = bes.get(at.east(4));
            helper.assertTrue(molten != null && molten.toString().contains("steel") && molten.getList("was", Tag.TAG_COMPOUND).getCompound(0).getInt("amount") == 288,
                    "0.2.0 crucible steel in 1.7's quanta: " + molten);
            CompoundTag b = bes.get(at.east(3));
            helper.assertTrue(b != null && b.getInt("tank0") == 80 && b.getInt("tank1") == 4000, "0.2.0 solar boiler tank compounds: " + b);
            Map<String, List<CompoundTag>> parked = ModernizedFixtures.parked(world, names().leftovers());
            helper.assertTrue(parked.getOrDefault("block_entity_data", List.of()).stream().anyMatch(r -> r.getCompound("nbt").contains("castProgress")),
                    "0.2.0 values without a home are parked");
            ImportState state = ImportState.read(world, names());
            helper.assertTrue(state != null && "0.2.0-alpha".equals(state.sourceVersion()), "the state names the port version");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            ModernizedFixtures.delete(world);
        }
        helper.succeed();
    }

    /** A crate's loot record done twice, as after a crash in the live phase, fills the crate once. */
    private static void lootRedone(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        List<Path> worlds = new ArrayList<>();
        try {
            // the converted crate as the live phase finds it in the level
            helper.getLevel().setBlockAndUpdate(at, BuiltInRegistries.BLOCK.get(Ids.parse("hbm:crate_iron")).defaultBlockState());
            int[] counts = new int[2];
            for (int run = 0; run < 2; run++) {
                ModernizedFixtures f = new ModernizedFixtures("0.2.1-alpha");
                f.machine(at, "hbm_m:crate_iron", "hbm_m:iron_crate_be", compound("LootTable", "hbm_m:crates/iron_crate", "LootTableSeed", 42L));
                worlds.add(convert(helper, f));
                Container crate = (Container) helper.getLevel().getBlockEntity(at);
                for (int i = 0; i < crate.getContainerSize(); i++) counts[run] += crate.getItem(i).getCount();
            }
            helper.assertTrue(counts[0] > 0 && counts[1] == counts[0], "the crate is filled once: " + counts[0] + " then " + counts[1]);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            if (helper.getLevel().getBlockEntity(at) instanceof Container crate) crate.clearContent();
            helper.getLevel().removeBlock(at, false);
            for (Path world : worlds) ModernizedFixtures.delete(world);
        }
        helper.succeed();
    }

    private static void leftAlone(GameTestHelper helper) {
        Path world = null;
        try {
            ModernizedFixtures f = new ModernizedFixtures("0.2.1-alpha");
            f.block(helper.absolutePos(BlockPos.ZERO), "hbm_m:uranium_ore");
            world = f.write();
            Env loaded = new Env("hbm_m"::equals, Map.of(), "test");
            helper.assertTrue(PortImport.start(source(), world, helper.getLevel().getServer(), loaded) == null, "while hbm_m is loaded nothing runs");
            helper.assertTrue(!Files.exists(world.resolve(names().stateFile())), "no state file is written");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            ModernizedFixtures.delete(world);
        }
        helper.succeed();
    }
}
