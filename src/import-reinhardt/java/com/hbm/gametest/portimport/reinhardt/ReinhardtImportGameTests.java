package com.hbm.gametest.portimport.reinhardt;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hbm.Constants;
import com.hbm.api.energymk2.IBatteryItem;
import com.hbm.api.energymk2.IEnergyHandlerMK2;
import com.hbm.api.fluidmk2.IFluidUserMK2;
import com.hbm.blocks.generic.BlockBobble;
import com.hbm.blocks.generic.BlockSnowglobe;
import com.hbm.handler.pollution.PollutionHandler;
import com.hbm.handler.pollution.PollutionType;
import com.hbm.entity.missile.EntityMissileBaseNT;
import com.hbm.handler.radiation.RadiationSystemNT;
import com.hbm.inventory.FluidContainers;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import com.hbm.items.ModDataComponents;
import com.hbm.items.machine.ItemRBMKRod;
import com.hbm.items.machine.RBMKFuelData;
import com.hbm.portimport.Env;
import com.hbm.portimport.PortImport;
import com.hbm.portimport.Source;
import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.source.reinhardt.ReinhardtSource;
import com.hbm.portimport.target.Continuum;
import com.hbm.portimport.toolkit.BlockTable;
import com.hbm.portimport.toolkit.IdTable;
import com.hbm.portimport.toolkit.ItemTable;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.portimport.toolkit.Tables;
import com.hbm.saveddata.AnnihilatorSavedData;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.tileentity.deco.TileEntityTrinket;
import com.mojang.serialization.DynamicOps;
import dev.golem.core.gametest.GameTests;
import dev.golem.core.world.ItemStacks;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Reinhardt importer on synthetic saves written in the port's own shapes, one test per save surface: blocks and
 * machines, item data, entities, players with their stats and advancements, saved data, the older RBMK save and the
 * NTM: Space gate; and its tables against the running registries.
 */
public final class ReinhardtImportGameTests {
    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    private static final Env GONE = new Env(id -> false, Map.of(), "test");
    private static final String NS = PortWorld.NS;
    private static final String PLAYER = "00000000-0000-0000-0000-0000000c0de5";
    private static final String STRANDED = "00000000-0000-0000-0000-0000000c0de6";

    static {
        TESTS.function("reinhardtimport_tables_resolve", 20, () -> ReinhardtImportGameTests::tablesResolve);
        TESTS.function("reinhardtimport_registry_dump", 20, () -> ReinhardtImportGameTests::registryDump);
        TESTS.function("reinhardtimport_blocks_and_machines", 40, () -> ReinhardtImportGameTests::blocksAndMachines);
        TESTS.function("reinhardtimport_machine_settings", 40, () -> ReinhardtImportGameTests::machineSettings);
        TESTS.function("reinhardtimport_item_data", 40, () -> ReinhardtImportGameTests::itemData);
        TESTS.function("reinhardtimport_entities", 40, () -> ReinhardtImportGameTests::entities);
        TESTS.function("reinhardtimport_player", 40, () -> ReinhardtImportGameTests::player);
        TESTS.function("reinhardtimport_saved_data", 40, () -> ReinhardtImportGameTests::savedData);
        TESTS.function("reinhardtimport_older_rbmk", 40, () -> ReinhardtImportGameTests::olderRbmk);
        TESTS.function("reinhardtimport_space_data", 40, () -> ReinhardtImportGameTests::spaceData);
        TESTS.function("reinhardtimport_space_gate", 40, () -> ReinhardtImportGameTests::spaceGate);
        TESTS.function("reinhardtimport_space_deferred", 40, () -> ReinhardtImportGameTests::spaceDeferred);
        TESTS.function("reinhardtimport_decisions", 40, () -> ReinhardtImportGameTests::decisions);
        TESTS.function("reinhardtimport_rbmk_steam", 40, () -> ReinhardtValueTests::rbmkSteam);
        TESTS.function("reinhardtimport_block_states", 40, () -> ReinhardtValueTests::blockStates);
        TESTS.function("reinhardtimport_renamed_block_states", 40, () -> ReinhardtValueTests::renamedBlockStates);
        TESTS.function("reinhardtimport_body_ores_and_plants", 40, () -> ReinhardtImportGameTests::bodyOresAndPlants);
        TESTS.function("reinhardtimport_loot_pile_items", 40, () -> ReinhardtValueTests::lootPileItems);
        TESTS.function("reinhardtimport_carried_items", 40, () -> ReinhardtValueTests::carriedItems);
        TESTS.function("reinhardtimport_satellites_and_annihilator", 40, () -> ReinhardtValueTests::satellitesAndAnnihilator);
        TESTS.function("reinhardtimport_body_data_without_space", 40, () -> ReinhardtValueTests::bodyDataWithout);
        TESTS.function("reinhardtimport_tank_roles", 20, () -> ReinhardtMachineTests::tankRoles);
        TESTS.function("reinhardtimport_named_stacks", 20, () -> ReinhardtMachineTests::namedStacks);
        TESTS.function("reinhardtimport_foundry_metal", 20, () -> ReinhardtMachineTests::foundryMetal);
        TESTS.function("reinhardtimport_charges_and_compasses", 20, () -> ReinhardtMachineTests::chargesAndCompasses);
        TESTS.function("reinhardtimport_icf_pellet_depletion", 20, () -> ReinhardtMachineTests::icfPelletDepletion);
    }

    private ReinhardtImportGameTests() {}

    private static final int DEFERRED_RELAY = 734_455;

    static ReinhardtSource source() {
        return (ReinhardtSource) PortImport.source("reinhardt");
    }

    static boolean withSpace() {
        return source().addons().stream().anyMatch(a -> a.modId().equals("ntmspace"));
    }

    /** Every table target is in the running registries: a typo or a removed id fails here, not in a player's world. */
    public static void tablesResolve(GameTestHelper helper) {
        Tables tables = source().tables();
        MinecraftServer server = helper.getLevel().getServer();
        List<String> missing = new ArrayList<>();
        tables.blocks.rows().forEach((id, rows) -> {
            for (BlockTable.Row row : rows) {
                boolean block = row.action() == BlockTable.Action.MAP || row.action() == BlockTable.Action.CORE;
                if (block && !Continuum.hasBlock(row.target())) missing.add("block " + id + " -> " + row.target());
                if (row.action() == BlockTable.Action.REFUND && !Continuum.hasItem(row.target())) missing.add("refund " + id + " -> " + row.target());
                if (row.action() == BlockTable.Action.CORE && !Continuum.isMultiblockCore(row.target())) missing.add("core " + id + " -> " + row.target());
            }
        });
        tables.items.rows().forEach((id, rows) -> {
            for (ItemTable.Row row : rows) if (!row.parks() && !Continuum.hasItem(row.target())) missing.add("item " + id + " -> " + row.target());
        });
        check(missing, "block_entity", tables.blockEntities, BuiltInRegistries.BLOCK_ENTITY_TYPE::containsKey);
        check(missing, "entity", tables.entities, BuiltInRegistries.ENTITY_TYPE::containsKey);
        check(missing, "biome", tables.biomes, id -> server.registryAccess().registryOrThrow(Registries.BIOME).containsKey(id));
        check(missing, "advancement", tables.advancements, id -> server.getAdvancements().get(id) != null);
        if (!missing.isEmpty()) helper.fail(missing.size() + " table target(s) missing: " + String.join("; ", missing.subList(0, Math.min(20, missing.size()))));
        if (tables.blocks.rows().size() < 1000 || tables.items.rows().size() < 3000)
            helper.fail("tables not loaded: " + tables.blocks.rows().size() + " blocks, " + tables.items.rows().size() + " items");
        if (withSpace() && !tables.blocks.rows().containsKey(NS + "air_scrubber")) helper.fail("NTM: Space is loaded but its rows were not merged");
        helper.succeed();
    }

    private static void check(List<String> missing, String kind, IdTable table, Predicate<ResourceLocation> has) {
        for (Map.Entry<String, String> row : table.rows().entrySet()) {
            String to = row.getValue();
            if (to.equals(IdTable.PARK) || to.equals(IdTable.DERIVED)) continue;
            ResourceLocation id = ResourceLocation.tryParse(to);
            if (id == null || !has.test(id)) missing.add(kind + " " + row.getKey() + " -> " + to);
        }
    }

    /** Writes the registry dump the table generator reads, when {@code HBM_IMPORT_DUMP} names a file. */
    public static void registryDump(GameTestHelper helper) {
        String file = System.getenv("HBM_IMPORT_DUMP");
        if (file != null && !file.isEmpty()) {
            try {
                RegistryDump.write(helper.getLevel().getServer(), Path.of(file));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        helper.succeed();
    }

    /** Imports {@code world} to the end, live phase included. */
    static void importAll(GameTestHelper helper, PortWorld world) throws IOException {
        Path dir = world.write();
        MinecraftServer server = helper.getLevel().getServer();
        PortImport.Run<TableCtx> run = PortImport.start(source(), dir, server, GONE);
        helper.assertTrue(run != null, "a world naming reinhardtshbm, which is not loaded, is converted");
        while (!run.advance(server, Long.MAX_VALUE)) {
            // a slice does one record at least; with no deadline it does them all
        }
    }

    /** The leftovers file's records. */
    static List<CompoundTag> leftovers(PortWorld world) throws IOException {
        CompoundTag root = AtomicNbt.read(world.dir.resolve(source().names().leftovers()));
        List<CompoundTag> out = new ArrayList<>();
        if (root != null) for (Tag t : root.getList("records", Tag.TAG_COMPOUND)) out.add((CompoundTag) t);
        return out;
    }

    /** Kind, id and place of each leftover, for failure messages. */
    static String summary(PortWorld world) throws IOException {
        StringBuilder out = new StringBuilder();
        for (CompoundTag r : leftovers(world)) out.append(r.getString("kind")).append(' ').append(r.getString("id")).append(" @").append(r.getString("where")).append("; ");
        Path report = world.dir.resolve(source().names().report());
        if (Files.isRegularFile(report)) out.append(Files.readString(report));
        return out.toString();
    }

    static boolean parked(List<CompoundTag> records, String kind, String idOrKey) {
        return records.stream().anyMatch(r -> r.getString("kind").equals(kind) && (r.getString("id").equals(idOrKey) || r.toString().contains(idOrKey)));
    }

    private static String prop(CompoundTag state, String key) {
        return state.getCompound("Properties").getString(key);
    }

    private static ListTag position(double x, double y, double z) {
        ListTag pos = new ListTag();
        pos.add(DoubleTag.valueOf(x));
        pos.add(DoubleTag.valueOf(y));
        pos.add(DoubleTag.valueOf(z));
        return pos;
    }

    static void cleanup(PortWorld world) {
        if (world == null) return;
        try {
            Path record = world.dir.resolve(source().names().backupRecord());
            if (Files.isRegularFile(record)) delete(world.dir.resolveSibling(Files.readString(record).trim()));
            delete(world.dir);
        } catch (IOException e) {
            // a temp folder left behind is harmless; the next run makes a new one
        }
    }

    private static void delete(Path dir) throws IOException {
        if (!Files.exists(dir)) return;
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
        }
    }

    /** A converted block entity loaded by Continuum, as the world will load it. */
    static BlockEntity load(GameTestHelper helper, PortWorld world, BlockPos pos, Map<BlockPos, CompoundTag> bes) throws IOException {
        CompoundTag tag = bes.get(pos);
        helper.assertTrue(tag != null, "a block entity at " + pos.toShortString() + " " + summary(world));
        BlockEntity be = BlockEntity.loadStatic(pos, Continuum.state(world.stateAt(pos)), tag, helper.getLevel().registryAccess());
        helper.assertTrue(be != null, "Continuum loads the block entity " + tag.getString("id"));
        return be;
    }

    static CompoundTag data(String... pairs) {
        CompoundTag tag = new CompoundTag();
        for (int i = 0; i < pairs.length; i += 2) tag.putString(pairs[i], pairs[i + 1]);
        return tag;
    }

    /**
     * Blocks by state, split families, a machine with stacks, energy and progress, a tank, a multiblock cell, a parked
     * fluid block: Continuum's blocks, its block entities loading what the port held, the rest in the leftovers.
     */
    private static void blocksAndMachines(GameTestHelper helper) {
        PortWorld world = null;
        try {
            world = new PortWorld(helper.absolutePos(new BlockPos(1, 1, 1)));
            BlockPos steel = world.block(0, 0, NS + "block_steel", Map.of());
            BlockPos coke = world.block(1, 0, NS + "block_coke", Map.of("variant", "1"));
            BlockPos centrifuge = world.block(3, 0, NS + "machine_centrifuge", Map.of("facing", "east", "lit", "true"));
            CompoundTag machine = world.blockEntity(NS + "machine_centrifuge", centrifuge);
            machine.put("Slot0", PortWorld.stack("minecraft:iron_ore", 5, null));
            CompoundTag charge = data("variant", "battery_lithium");
            charge.putLong("charge", 4000L);
            machine.put("Slot1", PortWorld.stack(NS + "battery_pack", 1, charge, -1));
            machine.put("Slot2", new CompoundTag());
            machine.putLong("Power", 5000L);
            machine.putLong("LastInput", 3L);
            machine.putInt("Progress", 7);
            machine.putInt("CompletedCycles", 2);
            BlockPos tank = world.block(6, 0, NS + "barrel_steel", Map.of());
            CompoundTag barrel = world.blockEntity(NS + "fluid_barrel", tank);
            barrel.put("Tank", PortWorld.tank("oil", 8000, 16000));
            barrel.putShort("Mode", (short) 1);
            BlockPos cell = world.block(4, 0, NS + "machine_dummy", Map.of());
            CompoundTag dummy = world.blockEntity(NS + "machine_dummy", cell);
            dummy.putInt("CoreX", centrifuge.getX());
            BlockPos fluid = world.block(8, 0, NS + "fluid_alumina", Map.of("level", "0"));
            BlockPos ore = world.block(10, 0, NS + "ore_deepslate_iodine", Map.of());
            importAll(helper, world);

            helper.assertTrue(world.stateAt(steel).getString("Name").equals("hbm:block_steel"), "a plain block keeps its path");
            helper.assertTrue(world.stateAt(coke).getString("Name").equals("hbm:block_coke_lignite"), "a variant becomes its own block: " + world.stateAt(coke));
            CompoundTag core = world.stateAt(centrifuge);
            helper.assertTrue(core.getString("Name").equals("hbm:machine_centrifuge") && core.getCompound("Properties").getString("facing").equals("east"),
                    "the machine keeps its facing: " + core);
            helper.assertTrue(world.stateAt(cell).getString("Name").equals("minecraft:air"), "a cell is air until its core rebuilds it");
            helper.assertTrue(world.stateAt(fluid).getString("Name").equals("minecraft:air"), "a fluid Continuum cannot place leaves the chunk");
            helper.assertTrue(world.stateAt(ore).getString("Name").equals("minecraft:deepslate"), "a parked ore leaves its host rock: " + world.stateAt(ore));

            Map<BlockPos, CompoundTag> bes = world.blockEntities();
            BlockEntity converted = load(helper, world, centrifuge, bes);
            Container container = (Container) converted;
            helper.assertTrue(container.getItem(0).getItem() == BuiltInRegistries.ITEM.get(ResourceLocation.parse("minecraft:iron_ore")) && container.getItem(0).getCount() == 5,
                    "slot 0 keeps its stack: " + container.getItem(0));
            ItemStack battery = container.getItem(1);
            helper.assertTrue(battery.getItem() instanceof IBatteryItem b && b.getCharge(battery) == 4000L, "slot 1 keeps the battery and its charge: " + battery + " " + summary(world));
            helper.assertTrue(((IEnergyHandlerMK2) converted).getPower() == 5000L, "the machine keeps its energy");
            BlockEntity barrelBe = load(helper, world, tank, bes);
            FluidTankNTM held = ((IFluidUserMK2) barrelBe).getAllTanks()[0];
            helper.assertTrue(held.getTankType() == Fluids.byRegistryName("hbm:oil") && held.getFill() == 8000, "the barrel keeps its oil: " + held.getFill());
            helper.assertTrue(!bes.containsKey(cell), "the cell's link to its core is not kept");
            helper.assertTrue(!world.readChunk("region").toString().contains(NS), "nothing of the port's is left in the chunk");

            List<CompoundTag> left = leftovers(world);
            helper.assertTrue(parked(left, "block", NS + "fluid_alumina"), "the fluid block is in the leftovers");
            helper.assertTrue(parked(left, "block", NS + "ore_deepslate_iodine"), "the ore is in the leftovers");
            helper.assertTrue(barrelBe.saveWithoutMetadata(helper.getLevel().registryAccess()).getShort("mode") == 1 && !parked(left, "block_entity_data", "Mode"),
                    "the barrel keeps its mode");
            helper.assertTrue(parked(left, "block_entity_data", "LastInput"), "what Continuum keeps no place for is in the leftovers: " + left);
            helper.assertTrue(!parked(left, "block_entity", NS + "machine_dummy"), "a cell's link is not parked");
            helper.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            cleanup(world);
        }
    }

    /**
     * Values Continuum keeps under other names or shapes: a figure's type by name, a crate's slot compound and the lock
     * older releases keep beside it, a siren's named cassette; a value that holds nothing is not parked.
     */
    private static void machineSettings(GameTestHelper helper) {
        PortWorld world = null;
        try {
            world = new PortWorld(helper.absolutePos(new BlockPos(1, 1, 1)));
            BlockPos bobble = world.block(0, 0, NS + "bobblehead", Map.of());
            world.blockEntity(NS + "bobblehead", bobble).putInt("type", 3);
            BlockPos globe = world.block(1, 0, NS + "snowglobe", Map.of());
            world.blockEntity(NS + "snowglobe", globe).putInt("type", 3);
            BlockPos lastGlobe = world.block(4, 0, NS + "snowglobe", Map.of());
            world.blockEntity(NS + "snowglobe", lastGlobe).putInt("type", 5);
            BlockPos crate = world.block(2, 0, NS + "crate_steel", Map.of("facing", "north"));
            CompoundTag items = new CompoundTag();
            items.put("slot5", PortWorld.stack("minecraft:diamond", 3, null));
            items.putInt("lock", 4242);
            items.putBoolean("isLocked", true);
            CompoundTag crateBe = world.blockEntity(NS + "storage_crate", crate);
            crateBe.put("Items", items);
            crateBe.putInt("HeatTimer", 0);
            BlockPos siren = world.block(3, 0, NS + "machine_siren", Map.of());
            CompoundTag track = new CompoundTag();
            track.putInt("track", 10);
            world.blockEntity(NS + "machine_siren", siren).put("Track", PortWorld.stack(NS + "siren_track", 1, track, -1));
            importAll(helper, world);

            Map<BlockPos, CompoundTag> bes = world.blockEntities();
            RegistryAccess access = helper.getLevel().registryAccess();
            helper.assertTrue(((TileEntityTrinket) load(helper, world, bobble, bes)).typeOrdinal() == BlockBobble.BobbleType.ENDURANCE.ordinal(), "the bobblehead keeps its figure");
            helper.assertTrue(((TileEntityTrinket) load(helper, world, globe, bes)).typeOrdinal() == BlockSnowglobe.SnowglobeType.LUCKY38.ordinal(),
                    "the snowglobe keeps its scene by name");
            helper.assertTrue(((TileEntityTrinket) load(helper, world, lastGlobe, bes)).typeOrdinal() == BlockSnowglobe.SnowglobeType.PRYDWEN.ordinal(),
                    "the port's last snowglobe scene is Continuum's Prydwen");
            BlockEntity crateOut = load(helper, world, crate, bes);
            helper.assertTrue(((Container) crateOut).getItem(5).getCount() == 3, "the crate keeps its slot 5");
            CompoundTag saved = crateOut.saveWithoutMetadata(access);
            helper.assertTrue(saved.getInt("lock") == 4242 && saved.getBoolean("isLocked"), "the crate keeps its lock: " + saved);
            ItemStack cassette = ((Container) load(helper, world, siren, bes)).getItem(0);
            helper.assertTrue(BuiltInRegistries.ITEM.getKey(cassette.getItem()).toString().equals("hbm:siren_track_classic"), "the siren keeps its cassette: " + cassette);
            List<CompoundTag> left = leftovers(world);
            helper.assertTrue(!parked(left, "block_entity_data", "HeatTimer") && !parked(left, "block_entity_data", "type"), "nothing of these is parked: " + summary(world));
            helper.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            cleanup(world);
        }
    }

    /** Every item data form Continuum keeps, read back from a chest; an unknown key is parked with its stack's place. */
    private static void itemData(GameTestHelper helper) {
        PortWorld world = null;
        try {
            world = new PortWorld(helper.absolutePos(new BlockPos(1, 1, 1)));
            BlockPos chest = world.block(0, 0, "minecraft:chest", Map.of("facing", "north"));
            CompoundTag be = world.blockEntity("minecraft:chest", chest);
            ListTag items = new ListTag();
            CompoundTag charge = data("variant", "battery_lithium");
            charge.putLong("charge", 50000L);
            items.add(slot(0, PortWorld.stack(NS + "battery_pack", 1, charge, -1)));
            items.add(slot(1, PortWorld.stack(NS + "canister_full", 2, data("fluid", "diesel"), -1)));
            // a migrated rod keeps 1.7's yield beside the port's own state; the port reads only the latter
            CompoundTag rod = new CompoundTag();
            rod.putDouble("yield", 7.3E7);
            rod.putDouble("depletion", 0.9);
            rod.putDouble("xenon", 0.4);
            rod.putDouble("coreHeat", 900.0);
            rod.putDouble("hullHeat", 700.0);
            rod.putBoolean("rbmkStateV2", true);
            items.add(slot(2, PortWorld.stack(NS + "rbmk_fuel_ueu", 1, rod, -1)));
            CompoundTag unread = new CompoundTag();
            unread.putDouble("yield", 1000.0);
            unread.putDouble("xenon", 30.0);
            unread.putDouble("core", 300.0);
            items.add(slot(9, PortWorld.stack(NS + "rbmk_fuel_ueu", 1, unread, -1)));
            items.add(slot(3, PortWorld.stack(NS + "ammo_standard", 4, null, 3)));
            items.add(slot(4, PortWorld.stack(NS + "block_coke", 1, data("type", "lignite"), 1)));
            CompoundTag crate = new CompoundTag();
            CompoundTag contents = new CompoundTag();
            contents.put("slot0", PortWorld.stack(NS + "ingot_steel", 12, null));
            contents.put("slot3", PortWorld.stack("minecraft:iron_ingot", 3, null));
            crate.put("crate_data", contents);
            items.add(slot(5, PortWorld.stack(NS + "crate_iron", 1, crate, -1)));
            CompoundTag mods = new CompoundTag();
            CompoundTag slots = new CompoundTag();
            slots.put("mod_slot_0", PortWorld.stack(NS + "night_vision", 1, null));
            mods.put("ntm_armor_mods", slots);
            items.add(slot(6, PortWorld.stack(NS + "hev_helmet", 1, mods, -1)));
            CompoundTag odd = data("mystery_key", "kept");
            odd.putInt("freq", 4242);
            items.add(slot(7, PortWorld.stack(NS + "sat_chip", 1, odd, -1)));
            CompoundTag named = new CompoundTag();
            named.putString("minecraft:custom_name", "\"Named steel\"");
            items.add(slot(8, PortWorld.stack(NS + "ingot_steel", 1, named)));
            be.put("Items", items);
            importAll(helper, world);

            CompoundTag converted = world.blockEntities().get(chest);
            DynamicOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, helper.getLevel().registryAccess());
            ItemStack[] stacks = new ItemStack[10];
            for (Tag t : converted.getList("Items", Tag.TAG_COMPOUND)) {
                CompoundTag saved = (CompoundTag) t;
                stacks[saved.getByte("Slot")] = ItemStacks.optionalCodec().parse(ops, saved).result().orElse(ItemStack.EMPTY);
            }
            helper.assertTrue(stacks[0] != null && stacks[0].getItem() instanceof IBatteryItem b && b.getCharge(stacks[0]) == 50000L, "a battery keeps its charge: " + stacks[0]);
            helper.assertTrue(stacks[1] != null && stacks[1].getCount() == 2 && id(stacks[1]).equals("hbm:canister_full")
                    && stacks[1].getComponentsPatch().toString().contains("diesel"), "a canister keeps its fluid: " + stacks[1]);
            helper.assertTrue(stacks[2] != null && rodIs(stacks[2], 0.1 * ((ItemRBMKRod) stacks[2].getItem()).stats().yield(), 40, 900, 700),
                    "a rod keeps its burn-up, xenon and heat: " + stacks[2]);
            helper.assertTrue(stacks[9] != null && rodIs(stacks[9], 1000, 30, 300, 20), "a rod the port never read keeps 1.7's values: " + stacks[9]);
            helper.assertTrue(!parked(leftovers(world), "stack_data", "rbmkStateV2") && !parked(leftovers(world), "stack_data", "depletion"),
                    "nothing of the rods is parked");
            helper.assertTrue(stacks[3] != null && id(stacks[3]).equals("hbm:ammo_standard_bmg50_ap") && stacks[3].getCount() == 4,
                    "a variant by model index takes its own id: " + stacks[3]);
            helper.assertTrue(stacks[4] != null && id(stacks[4]).equals("hbm:block_coke_lignite"), "a block item variant takes its own id: " + stacks[4]);
            ItemContainerContents crateContents = stacks[5] == null ? null : stacks[5].get(DataComponents.CONTAINER);
            helper.assertTrue(crateContents != null && crateContents.stream().anyMatch(s -> id(s).equals("hbm:ingot_steel") && s.getCount() == 12),
                    "a crate keeps its converted contents: " + stacks[5]);
            helper.assertTrue(stacks[6] != null && ModDataComponents.ARMOR_MODS.get(stacks[6]).map(c -> id(c.copies().get(0)).equals("hbm:night_vision")).orElse(false),
                    "armour keeps its mods: " + stacks[6] + " " + summary(world));
            helper.assertTrue(stacks[7] != null && stacks[7].getComponentsPatch().toString().contains("4242"), "a chip keeps its frequency: " + stacks[7]);
            helper.assertTrue(stacks[8] != null && stacks[8].getHoverName().getString().equals("Named steel"), "a vanilla name is kept: " + stacks[8]);
            helper.assertTrue(parked(leftovers(world), "stack_data", "mystery_key"), "an unknown key is in the leftovers");
            helper.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            cleanup(world);
        }
    }

    static CompoundTag slot(int slot, CompoundTag stack) {
        stack.putByte("Slot", (byte) slot);
        return stack;
    }

    private static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    /**
     * The analogue decisions: a bucket as a universal tank with its 1,000 mB, the old ore chain by type, a byproduct by
     * its count rule, the energy core's HE, NTM: Space targets parked without NTM: Space, a disperser canister of a
     * fluid 1.7 cannot disperse, and the port's flying missile as Continuum's own or as its item in a chest.
     */
    public static void decisions(GameTestHelper helper) {
        PortWorld world = null;
        try {
            world = new PortWorld(helper.absolutePos(new BlockPos(1, 1, 1)));
            BlockPos chest = world.block(0, 0, "minecraft:chest", Map.of("facing", "north"));
            CompoundTag be = world.blockEntity("minecraft:chest", chest);
            ListTag items = new ListTag();
            items.add(slot(0, PortWorld.stack(NS + "oil_bucket", 3, null)));
            items.add(slot(1, PortWorld.stack(NS + "brine_bucket", 1, null)));
            items.add(slot(2, PortWorld.stack(NS + "ore_byproduct", 7, data("byproduct_type", "silicon"), -1)));
            items.add(slot(3, PortWorld.stack(NS + "ore_centrifuged", 2, data("ore_type", "hematite"), -1)));
            CompoundTag core = new CompoundTag();
            core.putLong("charge", 10_000_000L);
            items.add(slot(4, PortWorld.stack(NS + "energy_core", 1, core, -1)));
            items.add(slot(5, PortWorld.stack(NS + "clump_nitric", 4, null)));
            items.add(slot(6, PortWorld.stack(NS + "disperser_canister", 1, data("fluid", "oil"), -1)));
            be.put("Items", items);
            CompoundTag flying = world.entity(NS + "launcher_missile", 1, 2);
            flying.put("Missile", PortWorld.stack(NS + "missile_generic", 1, null));
            flying.putInt("tX", 500);
            flying.putInt("tZ", -500);
            flying.putDouble("veloc", 1.5);
            flying.putFloat("fuel", 30F);
            CompoundTag grounded = world.entity(NS + "launcher_missile", 0, 0);
            grounded.put("Missile", PortWorld.stack(NS + "missile_assembly", 1, null));
            // the refund chest goes where the missile is, which can be the test's barrier frame
            ServerLevel level = helper.getLevel();
            BlockPos refund = BlockPos.containing(world.at.getX() + 0.5, world.at.getY(), world.at.getZ() + 0.5);
            BlockState frame = level.getBlockState(refund);
            level.setBlockAndUpdate(refund, Blocks.AIR.defaultBlockState());
            // placed by a player looking east or west: the port's EAST, Continuum's Z axis
            BlockPos door = world.block(3, 3, NS + "blast_door", Map.of("facing", "east"));
            importAll(helper, world);
            CompoundTag doorState = world.stateAt(door);
            helper.assertTrue("hbm:blast_door".equals(doorState.getString("Name")) && "z".equals(doorState.getCompound("Properties").getString("axis")),
                    "a blast door keeps its axis: " + doorState);

            DynamicOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, helper.getLevel().registryAccess());
            ItemStack[] stacks = new ItemStack[7];
            for (Tag t : world.blockEntities().get(chest).getList("Items", Tag.TAG_COMPOUND))
                stacks[((CompoundTag) t).getByte("Slot")] = ItemStacks.optionalCodec().parse(ops, t).result().orElse(ItemStack.EMPTY);
            boolean space = withSpace();
            helper.assertTrue(stacks[0] != null && id(stacks[0]).equals("hbm:fluid_tank") && stacks[0].getCount() == 3
                    && ModDataComponents.fluid(stacks[0]) == Fluids.OIL && ModDataComponents.fluidAmount(stacks[0]) == 1000, "a bucket is a full universal tank: " + stacks[0]);
            helper.assertTrue(space ? stacks[1] != null && id(stacks[1]).equals("hbm:fluid_tank") : stacks[1] == null && parked(leftovers(world), "stack", NS + "brine_bucket"),
                    "a bucket of an NTM: Space fluid needs NTM: Space: " + stacks[1]);
            helper.assertTrue(stacks[2] != null && id(stacks[2]).equals("hbm:nugget_silicon") && stacks[2].getCount() == 2, "three silicon byproducts are a nugget: " + stacks[2]);
            helper.assertTrue(stacks[3] != null && id(stacks[3]).equals("hbm:bedrock_ore_fragment_iron") && stacks[3].getCount() == 2, "an old chain stage is its element's fragment: " + stacks[3]);
            helper.assertTrue(stacks[4] != null && stacks[4].getItem() instanceof IBatteryItem b && id(stacks[4]).equals("hbm:battery_lead") && b.getCharge(stacks[4]) == 10_000_000L,
                    "the energy core is a lead battery pack with its HE: " + stacks[4]);
            helper.assertTrue(space ? stacks[5] != null && id(stacks[5]).equals("ntmspace:mineral_fragment_nitric") : stacks[5] == null,
                    "an NTM: Space item needs NTM: Space: " + stacks[5]);
            boolean plain = !Fluids.OIL.isDispersable() && FluidContainers.hasCanister(Fluids.OIL);
            helper.assertTrue(stacks[6] != null && id(stacks[6]).equals(plain ? "hbm:canister_full" : "hbm:disperser_canister"),
                    "a disperser canister of a fluid 1.7 cannot disperse is a plain canister: " + stacks[6]);

            Entity missile = level.getEntity(flying.getUUID("UUID"));
            helper.assertTrue(missile instanceof EntityMissileBaseNT && BuiltInRegistries.ENTITY_TYPE.getKey(missile.getType()).toString().equals("hbm:entity_missile_generic"),
                    "a flying missile is Continuum's missile of its item: " + missile + " " + summary(world));
            CompoundTag saved = missile.saveWithoutId(new CompoundTag());
            missile.discard();
            helper.assertTrue(saved.getInt("tX") == 500 && saved.getInt("tZ") == -500 && saved.getDouble("veloc") == 1.5, "it keeps its target and speed: " + saved);
            helper.assertTrue(parked(leftovers(world), "entity_data", "fuel"), "the port's fuel is in the leftovers");
            boolean refunded = level.getBlockEntity(refund) instanceof ChestBlockEntity box && id(box.getItem(0)).equals("hbm:missile_assembly");
            level.setBlockAndUpdate(refund, frame);
            helper.assertTrue(refunded, "a missile Continuum cannot fly is its item in a chest: " + summary(world));
            helper.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            cleanup(world);
        }
    }

    /** A port mob with the port's living data, a vanilla mob with port effects, an item entity and a parked projectile. */
    private static void entities(GameTestHelper helper) {
        PortWorld world = null;
        try {
            world = new PortWorld(helper.absolutePos(new BlockPos(1, 1, 1)));
            CompoundTag glyphid = world.entity(NS + "entity_glyphid", 0, 0);
            glyphid.putFloat("Health", 10F);
            CompoundTag attachments = new CompoundTag();
            CompoundTag radiation = new CompoundTag();
            radiation.putFloat("radiation", 123F);
            radiation.putFloat("chunk_radiation", 5F);
            attachments.put(NS + "living_radiation", radiation);
            attachments.putInt(NS + "mku_contagion", 77);
            glyphid.put("neoforge:attachments", attachments);
            CompoundTag zombie = world.entity("minecraft:zombie", 1, 0);
            zombie.putFloat("Health", 20F);
            ListTag effects = new ListTag();
            CompoundTag radx = new CompoundTag();
            radx.putString("id", NS + "radx");
            radx.putInt("duration", 600);
            effects.add(radx);
            zombie.put("active_effects", effects);
            CompoundTag persistent = new CompoundTag();
            persistent.putInt("reinhardtshbm_oil_ticks", 40);
            zombie.put("NeoForgeData", persistent);
            CompoundTag item = world.entity("minecraft:item", 2, 0);
            item.put("Item", PortWorld.stack(NS + "ingot_steel", 7, null));
            world.entity(NS + "entity_bomblet", 3, 0);
            CompoundTag mist = world.entity(NS + "entity_mist", 4, 0);
            mist.putInt("fluid_id", 2);
            mist.putInt("type", 0);
            mist.putFloat("width", 3F);
            world.entity(NS + "entity_rbmk_debris", 5, 0).putInt("debtype", 2);
            importAll(helper, world);

            ListTag list = world.readChunk("entities").getList("Entities", Tag.TAG_COMPOUND);
            CompoundTag mob = list.getCompound(0);
            CompoundTag props = mob.getCompound("neoforge:attachments").getCompound("hbm:living_props");
            helper.assertTrue(mob.getString("id").equals("hbm:entity_glyphid") && props.getDouble("rads") == 123D && props.getInt("contagion") == 77,
                    "a port mob takes Continuum's id and living data: " + mob);
            CompoundTag undead = list.getCompound(1);
            helper.assertTrue(undead.getList("active_effects", Tag.TAG_COMPOUND).getCompound(0).getString("id").equals("hbm:radx")
                    && undead.getCompound("neoforge:attachments").getCompound("hbm:living_props").getInt("oil") == 40,
                    "a vanilla mob keeps the port's effects and oil: " + undead);
            helper.assertTrue(list.getCompound(2).getCompound("Item").getString("id").equals("hbm:ingot_steel"), "an item entity's stack converts");
            helper.assertTrue(list.size() == 5 && parked(leftovers(world), "entity", NS + "entity_bomblet"), "a projectile Continuum has no counterpart for is parked");
            CompoundTag steam = list.getCompound(3);
            helper.assertTrue(steam.getString("type").equals("hbm:steam") && steam.getFloat("width") == 3F, "the mist's 1.7 fluid number is its fluid by name: " + steam);
            helper.assertTrue(list.getCompound(4).getString("debtype").equals("fuel"), "the debris type is saved by name: " + list.getCompound(4));
            helper.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            cleanup(world);
        }
    }

    /** A player's inventory, ender chest, attachments, persistent data, effects, advancements and stats. */
    private static void player(GameTestHelper helper) {
        PortWorld world = null;
        try {
            world = new PortWorld(helper.absolutePos(new BlockPos(1, 1, 1)));
            world.block(0, 0, NS + "block_steel", Map.of());
            CompoundTag player = world.player(PLAYER);
            ListTag inventory = new ListTag();
            inventory.add(slot(0, PortWorld.stack(NS + "ingot_steel", 3, null)));
            player.put("Inventory", inventory);
            ListTag ender = new ListTag();
            ender.add(slot(2, PortWorld.stack(NS + "ingot_uranium", 1, null)));
            player.put("EnderItems", ender);
            CompoundTag attachments = new CompoundTag();
            CompoundTag radiation = new CompoundTag();
            radiation.putFloat("radiation", 12.5F);
            radiation.putFloat("digamma", 0.25F);
            attachments.put(NS + "living_radiation", radiation);
            CompoundTag hazards = new CompoundTag();
            hazards.putInt("asbestos", 900);
            hazards.putInt("black_lung", 300);
            attachments.put(NS + "living_hazards", hazards);
            CompoundTag shield = new CompoundTag();
            shield.putFloat("shield", 4F);
            shield.putFloat("max_shield", 10F);
            shield.putInt("last_damage", 5);
            attachments.put(NS + "player_shield", shield);
            attachments.putInt(NS + "player_reputation", 3);
            CompoundTag spawn = new CompoundTag();
            spawn.putLong("fbiMark", 1234L);
            spawn.putBoolean("hasDucked", true);
            attachments.put(NS + "legacy_mob_spawn_state", spawn);
            player.put("neoforge:attachments", attachments);
            CompoundTag persistent = new CompoundTag();
            persistent.putInt("reinhardtshbm_dash_cooldown", 4);
            player.put("NeoForgeData", persistent);
            Files.createDirectories(world.dir.resolve("advancements"));
            Files.writeString(world.dir.resolve("advancements/" + PLAYER + ".json"),
                    "{\"reinhardtshbm:root\":{\"criteria\":{\"tick\":\"then\"},\"done\":true},\"DataVersion\":3955}");
            Files.createDirectories(world.dir.resolve("stats"));
            Files.writeString(world.dir.resolve("stats/" + PLAYER + ".json"),
                    "{\"stats\":{\"minecraft:mined\":{\"reinhardtshbm:block_steel\":4},\"minecraft:used\":{\"reinhardtshbm:ingot_steel\":2}},\"DataVersion\":3955}");
            importAll(helper, world);

            CompoundTag converted = AtomicNbt.readCompressed(world.dir.resolve("playerdata/" + PLAYER + ".dat"));
            helper.assertTrue(converted.getList("Inventory", Tag.TAG_COMPOUND).getCompound(0).getString("id").equals("hbm:ingot_steel"), "the inventory converts");
            helper.assertTrue(converted.getList("EnderItems", Tag.TAG_COMPOUND).getCompound(0).getString("id").equals("hbm:ingot_uranium"), "the ender chest converts");
            CompoundTag props = converted.getCompound("neoforge:attachments").getCompound("hbm:living_props");
            helper.assertTrue(props.getDouble("rads") == 12.5D && props.getInt("asbestos") == 900 && props.getInt("blacklung") == 300
                    && props.getFloat("maxShield") == 10F && props.getInt("reputation") == 3 && props.getLong("fbiMark") == 1234L
                    && props.getBoolean("hasDucked"), "the attachments become Continuum's living data: " + props);
            helper.assertTrue(!converted.toString().contains(NS), "nothing of the port's is left on the player: " + converted);
            List<CompoundTag> left = leftovers(world);
            helper.assertTrue(parked(left, "living_data", "last_damage") && parked(left, "living_data", "reinhardtshbm_dash_cooldown"),
                    "what Continuum keeps no place for is parked");
            String stats = Files.readString(world.dir.resolve("stats/" + PLAYER + ".json"));
            helper.assertTrue(stats.contains("hbm:block_steel") && stats.contains("hbm:ingot_steel") && !stats.contains(NS), "stats are renamed: " + stats);
            String advancements = Files.readString(world.dir.resolve("advancements/" + PLAYER + ".json"));
            helper.assertTrue(!advancements.contains(NS + "root") || advancements.contains("hbm:"), "advancements are renamed or parked: " + advancements);
            helper.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            cleanup(world);
        }
    }

    /** Chunk radiation, pollution, satellites and the annihilator, written through Continuum's saved data; job files parked. */
    private static void savedData(GameTestHelper helper) {
        PortWorld world = null, again = null;
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        int freq = 987_654;
        try {
            world = new PortWorld(at);
            world.block(0, 0, NS + "block_steel", Map.of());
            ListTag chunks = new ListTag();
            CompoundTag chunk = new CompoundTag();
            chunk.putLong("chunk", new ChunkPos(at).toLong());
            chunk.putDouble("radiation", 250D);
            chunks.add(chunk);
            world.data("", "reinhardtshbm_radiation").put("chunks", chunks);
            ListTag regions = new ListTag();
            CompoundTag region = new CompoundTag();
            region.putInt("x", at.getX() >> 6);
            region.putInt("z", at.getZ() >> 6);
            region.putDouble("soot", 40D);
            regions.add(region);
            world.data("", "reinhardtshbm_pollution").put("regions", regions);
            ListTag sats = new ListTag();
            CompoundTag sat = new CompoundTag();
            sat.putString("kind", "radar");
            sat.putInt("frequency", freq);
            sat.putInt("targetX", 10);
            sats.add(sat);
            world.data("", "reinhardtshbm_satellites").put("satellites", sats);
            ListTag pools = new ListTag();
            CompoundTag pool = new CompoundTag();
            pool.putString("name", "reinhardt_test");
            ListTag entries = new ListTag();
            CompoundTag entry = new CompoundTag();
            entry.putString("key", "item:" + NS + "ingot_steel");
            entry.put("amount", new ByteArrayTag(BigInteger.valueOf(123_456_789L).toByteArray()));
            entries.add(entry);
            pool.put("entries", entries);
            pools.add(pool);
            world.data("", "reinhardtshbm_annihilator").put("pools", pools);
            world.data("", "reinhardtshbm_mk5_nuke_tasks").put("tasks", new ListTag());
            importAll(helper, world);

            helper.assertTrue(RadiationSystemNT.getRadForCoord(level, at) > 0D, "the chunk's radiation is set");
            helper.assertTrue(PollutionHandler.getPollution(level, at, PollutionType.SOOT) >= 40F, "the region's soot is set");
            helper.assertTrue(SatelliteSavedData.get(level).getSatFromFreq(freq) != null, "the satellite is in orbit");
            BigInteger count = AnnihilatorSavedData.getData(level).grabPool("reinhardt_test").items.get(BuiltInRegistries.ITEM.get(ResourceLocation.parse("hbm:ingot_steel")));
            helper.assertTrue(BigInteger.valueOf(123_456_789L).equals(count), "the annihilator counter is kept: " + count);
            helper.assertTrue(parked(leftovers(world), "saved_data", "reinhardtshbm_mk5_nuke_tasks"), "a job file is parked whole");
            // the same records again, as a live phase redone after a crash does them: the counter does not grow
            again = new PortWorld(at);
            again.block(0, 0, NS + "block_steel", Map.of());
            again.data("", "reinhardtshbm_annihilator").put("pools", pools.copy());
            importAll(helper, again);
            count = AnnihilatorSavedData.getData(level).grabPool("reinhardt_test").items.get(BuiltInRegistries.ITEM.get(ResourceLocation.parse("hbm:ingot_steel")));
            helper.assertTrue(BigInteger.valueOf(123_456_789L).equals(count), "a redone annihilator record sets the same counter: " + count);
            helper.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            RadiationSystemNT.setRadForCoord(level, at, 0D);
            PollutionHandler.setPollution(level, at, PollutionType.SOOT, 0F);
            SatelliteSavedData.get(level).sats.remove(freq);
            AnnihilatorSavedData.getData(level).pools.remove("reinhardt_test");
            cleanup(world);
            cleanup(again);
        }
    }

    private static boolean rodIs(ItemStack stack, double yield, double xenon, double core, double hull) {
        RBMKFuelData fuel = ModDataComponents.RBMK_FUEL.get(stack).orElse(null);
        return fuel != null && Math.abs(fuel.yield() - yield) < 1e-6 * Math.max(1, yield) && Math.abs(fuel.xenon() - xenon) < 1e-9
                && fuel.coreHeat() == core && fuel.hullHeat() == hull;
    }

    /** R26112201 kept every RBMK part on one block-entity type, {@code rbmk_component}; its rod and settings carry over. */
    private static void olderRbmk(GameTestHelper helper) {
        PortWorld world = null;
        try {
            world = new PortWorld(helper.absolutePos(new BlockPos(1, 1, 1))).version("1.0.0-R26112201");
            BlockPos rod = world.block(0, 0, NS + "rbmk_rod", Map.of("facing", "north"));
            CompoundTag be = world.blockEntity(NS + "rbmk_component", rod);
            ListTag items = new ListTag();
            CompoundTag fuel = new CompoundTag();
            fuel.putDouble("depletion", 0.9);
            fuel.putDouble("xenon", 0.4);
            fuel.putDouble("coreHeat", 900.0);
            fuel.putDouble("hullHeat", 700.0);
            items.add(slot(0, PortWorld.stack(NS + "rbmk_fuel_ueu", 1, fuel, -1)));
            be.put("Items", items);
            be.putDouble("heat", 120D);
            be.putString("lidType", "NONE");
            be.putInt("consoleScreenColumns0", 1);
            BlockPos control = world.block(1, 0, NS + "rbmk_control", Map.of("facing", "north"));
            CompoundTag rodBe = world.blockEntity(NS + "rbmk_component", control);
            rodBe.putDouble("controlLevel", 0.5D);
            rodBe.putInt("colorGroup", 2);
            importAll(helper, world);

            Map<BlockPos, CompoundTag> bes = world.blockEntities();
            CompoundTag converted = bes.get(rod);
            helper.assertTrue(converted != null && converted.getString("id").startsWith("hbm:rbmk"), "the old shared type takes Continuum's: " + converted + " " + summary(world));
            BlockEntity loaded = load(helper, world, rod, bes);
            ItemStack fuelRod = ((Container) loaded).getItem(0);
            helper.assertTrue(rodIs(fuelRod, 0.1 * ((ItemRBMKRod) fuelRod.getItem()).stats().yield(), 40, 900, 700), "the fuel rod keeps its burn-up: " + fuelRod);
            CompoundTag rodTag = bes.get(control);
            helper.assertTrue(rodTag != null && rodTag.getDouble("level") == 0.5D && "green".equalsIgnoreCase(rodTag.getString("color")),
                    "the control rod keeps its level and colour group: " + rodTag);
            helper.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            cleanup(world);
        }
    }

    /**
     * A world with a celestial body is refused without NTM: Space unless the override is set; with it, the body is
     * left in the port's shape for a later import. With NTM: Space the body moves to NTM: Space's folder.
     */
    public static void spaceGate(GameTestHelper helper) {
        PortWorld world = null;
        String before = System.getProperty("hbm.portimport.without");
        try {
            world = new PortWorld(helper.absolutePos(new BlockPos(1, 1, 1)));
            world.block(0, 0, NS + "block_steel", Map.of());
            Path dir = world.write();
            Source.Detection found = Source.Detection.of("1.0.0-R26120201", "test");
            // the port makes every body's folder with vanilla's data files in every world
            Path empty = dir.resolve("dimensions/reinhardtshbm/minmus/data");
            Files.createDirectories(empty);
            Files.write(empty.resolve("raids.dat"), new byte[0]);
            helper.assertTrue(withSpace() || source().refuse(dir, found, GONE) == null, "a body nobody visited is no space content");
            Path body = dir.resolve("dimensions/reinhardtshbm/mun/region");
            Files.createDirectories(body);
            Files.write(body.resolve("r.0.0.mca"), new byte[0]);
            String refusal = source().refuse(dir, found, GONE);
            if (withSpace()) {
                helper.assertTrue(refusal == null, "with NTM: Space the world converts");
                importAll(helper, world);
                helper.assertTrue(Files.isDirectory(dir.resolve("dimensions/ntmspace/mun")) && !Files.exists(dir.resolve("dimensions/reinhardtshbm")),
                        "the body moved to NTM: Space's folder");
            } else {
                helper.assertTrue(refusal != null && refusal.contains("NTM: Space"), "without NTM: Space the world is refused: " + refusal);
                System.setProperty("hbm.portimport.without", "ntmspace");
                helper.assertTrue(source().refuse(dir, found, GONE) == null, "the override converts the rest");
                importAll(helper, world);
                helper.assertTrue(Files.isDirectory(body), "the body stays in the port's shape");
            }
            helper.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            if (before == null) System.clearProperty("hbm.portimport.without");
            else System.setProperty("hbm.portimport.without", before);
            cleanup(world);
        }
    }

    /**
     * An import begun without NTM: Space records that it left the space content for later; once NTM: Space is there, the
     * bodies it left in the port's shape are converted as they move, and the space saved data with them.
     */
    /**
     * A celestial ore keeps its host rock as NTM: Space's body, Laythe coral its kind and the rubber plant its type;
     * without NTM: Space an ore on another body is parked and the overworld's maps as before.
     */
    public static void bodyOresAndPlants(GameTestHelper helper) {
        PortWorld world = null;
        try {
            world = new PortWorld(helper.absolutePos(new BlockPos(1, 1, 1)));
            BlockPos iron = world.block(0, 0, NS + "ore_iron", Map.of("host_rock", "mun"));
            BlockPos uranium = world.block(1, 0, NS + "ore_uranium", Map.of("host_rock", "duna"));
            BlockPos home = world.block(2, 0, NS + "ore_uranium", Map.of("host_rock", "overworld"));
            BlockPos cinnabar = world.block(3, 0, NS + "ore_cinnabar", Map.of("host_rock", "eve"));
            BlockPos coral = world.block(4, 0, NS + "laythe_coral_block", Map.of("variant", "3"));
            BlockPos plant = world.block(5, 0, NS + "rubber_plant", Map.of("kind", "shrub"));
            importAll(helper, world);
            helper.assertTrue("hbm:ore_uranium".equals(world.stateAt(home).getString("Name")), "an overworld uranium ore stays HBM's: " + world.stateAt(home));
            if (!withSpace()) {
                helper.assertTrue("minecraft:stone".equals(world.stateAt(uranium).getString("Name")) && parked(leftovers(world), "block", NS + "ore_uranium"),
                        "an ore on another body waits in the leftovers: " + world.stateAt(uranium));
                helper.succeed();
                return;
            }
            CompoundTag a = world.stateAt(iron), b = world.stateAt(uranium), c = world.stateAt(cinnabar);
            helper.assertTrue("ntmspace:ore_iron".equals(a.getString("Name")) && "mun".equals(prop(a, "body")), "an iron ore in Mun rock: " + a);
            helper.assertTrue("ntmspace:ore_uranium".equals(b.getString("Name")) && "duna".equals(prop(b, "body")), "a uranium ore in Duna rock: " + b);
            helper.assertTrue("ntmspace:ore_cinnebar".equals(c.getString("Name")) && "eve".equals(prop(c, "body")), "a cinnabar ore in Eve rock: " + c);
            helper.assertTrue("fire".equals(prop(world.stateAt(coral), "type")), "variant 3 is fire coral: " + world.stateAt(coral));
            helper.assertTrue("shrub".equals(prop(world.stateAt(plant), "type")), "the rubber plant keeps its kind: " + world.stateAt(plant));
            helper.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            cleanup(world);
        }
    }

    public static void spaceDeferred(GameTestHelper helper) {
        PortWorld world = null, body = null;
        String before = System.getProperty("hbm.portimport.without");
        try {
            world = new PortWorld(helper.absolutePos(new BlockPos(1, 1, 1)));
            world.block(0, 0, NS + "block_steel", Map.of());
            Path stateFile = world.dir.resolve(source().names().stateFile());
            Path asideFile = world.dir.resolve("data/" + source().names().prefix() + "_deferred_satellites.dat");
            Path playersAside = world.dir.resolve("data/" + source().names().prefix() + "_deferred_players.dat");
            CompoundTag stranded = world.player(STRANDED);
            stranded.putUUID("UUID", UUID.fromString(STRANDED));
            if (!withSpace()) {
                System.setProperty("hbm.portimport.without", "ntmspace");
                stranded.putString("Dimension", "reinhardtshbm:duna");
                stranded.put("Pos", position(120.5D, 70D, -40.5D));
                CompoundTag relay = data("kind", "dyson_relay");
                relay.putInt("frequency", DEFERRED_RELAY);
                ListTag sats = new ListTag();
                sats.add(relay);
                world.data("", "reinhardtshbm_satellites").put("satellites", sats);
                importAll(helper, world);
                JsonObject state = JsonParser.parseString(Files.readString(stateFile)).getAsJsonObject();
                helper.assertTrue(state.has("deferred_addons") && "ntmspace".equals(state.get("deferred_addons").getAsString()), "the deferral is recorded: " + state);
                CompoundTag aside = AtomicNbt.read(asideFile);
                helper.assertTrue(aside != null && aside.toString().contains("dyson_relay") && !parked(leftovers(world), "satellite", "dyson_relay"),
                        "NTM: Space's satellite waits for it, not in the leftovers: " + aside + " " + summary(world));
                CompoundTag safe = AtomicNbt.readCompressed(world.dir.resolve("playerdata/" + STRANDED + ".dat"));
                int spawnX = AtomicNbt.readCompressed(world.dir.resolve("level.dat")).getCompound("Data").getInt("SpawnX");
                helper.assertTrue("minecraft:overworld".equals(safe.getString("Dimension")) && safe.getList("Pos", Tag.TAG_DOUBLE).getDouble(0) == spawnX + 0.5D,
                        "a player on a body no level names stands at the overworld spawn: " + safe);
                CompoundTag kept = AtomicNbt.read(playersAside);
                helper.assertTrue(kept != null && "reinhardtshbm:duna".equals(kept.getCompound(STRANDED).getString("Dimension")),
                        "where the player stood is kept for NTM: Space: " + kept);
                helper.succeed();
                return;
            }
            stranded.putString("Dimension", "minecraft:overworld");
            CompoundTag player = world.player(PLAYER);
            player.putString("Dimension", "reinhardtshbm:mun");
            player.putString("SpawnDimension", "reinhardtshbm:mun");
            player.put("LastDeathLocation", data("dimension", "reinhardtshbm:mun"));
            importAll(helper, world);
            Path playerFile = world.dir.resolve("playerdata/" + PLAYER + ".dat");
            CompoundTag moved = AtomicNbt.readCompressed(playerFile);
            helper.assertTrue("ntmspace:mun".equals(moved.getString("Dimension")) && "ntmspace:mun".equals(moved.getString("SpawnDimension"))
                    && "ntmspace:mun".equals(moved.getCompound("LastDeathLocation").getString("dimension")), "a player on a body follows it: " + moved);
            // what an import begun without NTM: Space leaves: its regions and saved data done, the body in the port's shape
            AtomicNbt.writeCompressed(player, playerFile);
            JsonObject state = JsonParser.parseString(Files.readString(stateFile)).getAsJsonObject();
            state.getAsJsonObject("steps").remove("reinhardtbodies@1");
            state.addProperty("addons", "");
            state.addProperty("deferred_addons", "ntmspace");
            Files.writeString(stateFile, state.toString());
            body = new PortWorld(helper.absolutePos(new BlockPos(1, 1, 1)));
            body.block(0, 0, NS + "block_steel", Map.of());
            body.write();
            Path mun = world.dir.resolve("dimensions/reinhardtshbm/mun");
            Files.createDirectories(mun);
            Files.move(body.dir.resolve("region"), mun.resolve("region"));
            CompoundTag environment = new CompoundTag();
            environment.putString("body", "mun");
            environment.putBoolean("temperatureSet", true);
            environment.putFloat("temperature", 21.5F);
            ListTag bodies = new ListTag();
            bodies.add(environment);
            CompoundTag data = new CompoundTag();
            data.put("bodies", bodies);
            CompoundTag file = new CompoundTag();
            file.put("data", data);
            file.putInt("DataVersion", 3955);
            AtomicNbt.writeCompressed(file, world.dir.resolve("data/reinhardtshbm_celestial_environment.dat"));
            CompoundTag radiation = new CompoundTag();
            ListTag chunks = new ListTag();
            CompoundTag chunk = new CompoundTag();
            chunk.putLong("chunk", new ChunkPos(helper.absolutePos(new BlockPos(1, 1, 1))).toLong());
            chunk.putDouble("radiation", 250D);
            chunks.add(chunk);
            radiation.put("chunks", chunks);
            CompoundTag radiationFile = new CompoundTag();
            radiationFile.put("data", radiation);
            Files.createDirectories(mun.resolve("data"));
            AtomicNbt.writeCompressed(radiationFile, mun.resolve("data/reinhardtshbm_radiation.dat"));

            // what a run without NTM: Space set aside: a Dyson relay on the overworld
            CompoundTag relay = data("kind", "dyson_relay", "dim", "minecraft:overworld");
            relay.putInt("frequency", DEFERRED_RELAY);
            CompoundTag aside = new CompoundTag();
            aside.put("minecraft:overworld " + DEFERRED_RELAY, relay);
            AtomicNbt.write(aside, asideFile);
            // a player a run without NTM: Space moved off Duna
            CompoundTag stood = new CompoundTag();
            stood.putString("Dimension", "reinhardtshbm:duna");
            stood.put("Pos", position(120.5D, 70D, -40.5D));
            CompoundTag players = new CompoundTag();
            players.put(STRANDED, stood);
            AtomicNbt.write(players, playersAside);
            // a second name for the player file: one rewritten in place would change under it too
            Path link = playerFile.resolveSibling(PLAYER + ".link");
            Files.createLink(link, playerFile);
            byte[] original = Files.readAllBytes(link);

            MinecraftServer server = helper.getLevel().getServer();
            PortImport.Run<TableCtx> run = PortImport.start(source(), world.dir, server, GONE);
            helper.assertTrue(run != null, "NTM: Space's step reopens the import");
            while (!run.advance(server, Long.MAX_VALUE)) {
                // a slice does one record at least; with no deadline it does them all
            }
            ListTag palette = world.readChunk("dimensions/ntmspace/mun/region").getList("sections", Tag.TAG_COMPOUND).getCompound(0)
                    .getCompound("block_states").getList("palette", Tag.TAG_COMPOUND);
            helper.assertTrue(!palette.toString().contains(NS) && palette.toString().contains("hbm:"), "the moved body is converted: " + palette);
            CompoundTag solar = AtomicNbt.readCompressed(world.dir.resolve("data/ntmspace_solar_system.dat")).getCompound("data").getCompound("bodies");
            helper.assertTrue(solar.getCompound("mun").getCompound("temperature").getFloat("c") == 21.5F, "the space saved data is converted: " + solar);
            CompoundTag late = AtomicNbt.readCompressed(playerFile);
            helper.assertTrue("ntmspace:mun".equals(late.getString("Dimension")) && "ntmspace:mun".equals(late.getCompound("LastDeathLocation").getString("dimension")),
                    "a player converted before NTM: Space follows the body too: " + late);
            ServerLevel munLevel = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse("ntmspace:mun")));
            helper.assertTrue(munLevel != null, "NTM: Space's Mun is a level");
            BlockPos onMun = helper.absolutePos(new BlockPos(1, 1, 1)).atY(munLevel.getMinBuildHeight() + 8);
            helper.assertTrue(RadiationSystemNT.getRadForCoord(munLevel, onMun) > 0D, "the body's own radiation is set in NTM: Space's level");
            RadiationSystemNT.setRadForCoord(munLevel, onMun, 0D);
            helper.assertTrue(Arrays.equals(original, Files.readAllBytes(link)), "the player file is replaced whole, never rewritten in place");
            CompoundTag back = AtomicNbt.readCompressed(world.dir.resolve("playerdata/" + STRANDED + ".dat"));
            helper.assertTrue("ntmspace:duna".equals(back.getString("Dimension")) && back.getList("Pos", Tag.TAG_DOUBLE).getDouble(0) == 120.5D
                    && !Files.exists(playersAside), "a player set aside goes back where it stood on Duna: " + back);
            helper.assertTrue(SatelliteSavedData.get(server.overworld()).getSatFromFreq(DEFERRED_RELAY) != null,
                    "the satellite set aside for NTM: Space is in orbit: " + summary(world));
            JsonObject done = JsonParser.parseString(Files.readString(stateFile)).getAsJsonObject();
            helper.assertTrue("done".equals(done.get("status").getAsString()), "the resumed import finishes: " + done);
            helper.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            SatelliteSavedData.get(helper.getLevel().getServer().overworld()).sats.remove(DEFERRED_RELAY);
            if (before == null) System.clearProperty("hbm.portimport.without");
            else System.setProperty("hbm.portimport.without", before);
            cleanup(world);
            cleanup(body);
        }
    }

    /**
     * The port's space saved data: with NTM: Space, its solar-system traits (environment, Dyson swarm, invasion) and
     * stations in NTM: Space's files; without it, only the leftovers.
     */
    public static void spaceData(GameTestHelper helper) {
        PortWorld world = null;
        String before = System.getProperty("hbm.portimport.without");
        try {
            world = new PortWorld(helper.absolutePos(new BlockPos(1, 1, 1)));
            world.block(0, 0, NS + "block_steel", Map.of());
            CompoundTag mun = new CompoundTag();
            mun.putString("body", "mun");
            mun.putBoolean("atmosphereSet", true);
            mun.putBoolean("temperatureSet", true);
            mun.putFloat("temperature", 21.5F);
            CompoundTag oxygen = new CompoundTag();
            oxygen.putString("fluid", "oxygen");
            oxygen.putDouble("pressure", 0.25D);
            ListTag air = new ListTag();
            air.add(oxygen);
            mun.put("fluids", air);
            ListTag bodies = new ListTag();
            bodies.add(mun);
            // every port world: Kerbin and Eve with only the weather flagged
            for (String name : List.of("kerbin", "eve")) {
                CompoundTag weatherOnly = new CompoundTag();
                weatherOnly.putString("body", name);
                weatherOnly.putBoolean("weatherSet", true);
                weatherOnly.putBoolean("raining", true);
                bodies.add(weatherOnly);
            }
            world.data("", "reinhardtshbm_celestial_environment").put("bodies", bodies);
            CompoundTag swarm = new CompoundTag();
            swarm.putInt("id", 1001);
            swarm.putInt("members", 40);
            ListTag swarms = new ListTag();
            swarms.add(swarm);
            world.data("", "reinhardtshbm_dyson_swarms").put("swarms", swarms);
            CompoundTag invasion = new CompoundTag();
            invasion.putString("dimension", NS + "duna");
            invasion.putInt("wave", 2);
            ListTag invasions = new ListTag();
            invasions.add(invasion);
            world.data("", "reinhardtshbm_celestial_invasions").put("invasions", invasions);
            CompoundTag station = new CompoundTag();
            station.putInt("x", 3);
            station.putInt("z", -1);
            station.putString("orbiting", "duna");
            station.putString("target", "duna");
            station.putInt("state", 0);
            station.putBoolean("hasStation", true);
            ListTag stations = new ListTag();
            stations.add(station);
            world.data("", "reinhardtshbm_orbital_stations").put("stations", stations);
            Path dir = world.write();
            if (!withSpace()) System.setProperty("hbm.portimport.without", "ntmspace");
            importAll(helper, world);

            Path traits = dir.resolve("data/ntmspace_solar_system.dat");
            helper.assertTrue(parked(leftovers(world), "saved_data", "reinhardtshbm_orbital_stations"), "the port's file is in the leftovers");
            if (!withSpace()) {
                helper.assertTrue(!Files.exists(traits), "without NTM: Space no NTM: Space file is written");
                helper.succeed();
                return;
            }
            CompoundTag solar = AtomicNbt.readCompressed(traits).getCompound("data").getCompound("bodies");
            CompoundTag munAir = solar.getCompound("mun").getCompound("atmosphere").getList("fluids", Tag.TAG_COMPOUND).getCompound(0);
            helper.assertTrue(munAir.getString("type").equals("hbm:oxygen") && munAir.getDouble("percentage") == 0.25D, "Mun keeps its air: " + solar);
            helper.assertTrue(solar.getCompound("mun").getCompound("temperature").getFloat("c") == 21.5F, "Mun keeps its temperature");
            helper.assertTrue(solar.getCompound("kerbol").getCompound("dyson").getList("swarm", Tag.TAG_INT).toString().equals("[1001,40]"), "the swarm is the star's: " + solar);
            helper.assertTrue(solar.getCompound("duna").getCompound("invasion").getInt("wave") == 2, "Duna's invasion goes on");
            // a saved body is NTM: Space's whole trait set, so the traits the port did not flag keep NTM: Space's defaults
            helper.assertTrue(!solar.contains("kerbin") || solar.getCompound("kerbin").contains("atmosphere") && solar.getCompound("kerbin").contains("water"),
                    "Kerbin keeps its air and water: " + solar.get("kerbin"));
            CompoundTag eve = solar.getCompound("eve");
            helper.assertTrue(eve.contains("weather") && eve.contains("atmosphere") && eve.contains("temperature") && eve.contains("water"),
                    "Eve keeps its defaults beside its weather: " + eve);
            helper.assertTrue(solar.getCompound("duna").contains("atmosphere"), "Duna keeps its air beside the invasion: " + solar.get("duna"));
            CompoundTag own = AtomicNbt.readCompressed(dir.resolve("data/ntmspace_stations.dat")).getCompound("data").getList("stations", Tag.TAG_COMPOUND).getCompound(0);
            helper.assertTrue(own.getString("state").equals("ORBIT") && own.getInt("x") == 3, "the station is NTM: Space's: " + own);
            helper.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            if (before == null) System.clearProperty("hbm.portimport.without");
            else System.setProperty("hbm.portimport.without", before);
            cleanup(world);
        }
    }

    static String state(CompoundTag entry) {
        return NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), entry).toString();
    }

    static StringTag string(String s) {
        return StringTag.valueOf(s);
    }
}
