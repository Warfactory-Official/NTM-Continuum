package com.hbm.gametest.portimport.neo;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hbm.Constants;
import com.hbm.blocks.ModDecoContent;
import com.hbm.handler.radiation.RadiationSystemNT;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.portimport.Env;
import com.hbm.portimport.Names;
import com.hbm.portimport.PortImport;
import com.hbm.portimport.Source;
import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.engine.ImportState;
import com.hbm.portimport.engine.PackedSection;
import com.hbm.portimport.engine.RegionIo;
import com.hbm.portimport.source.neo.NeoSource;
import com.hbm.portimport.target.Continuum;
import com.hbm.portimport.toolkit.BlockTable;
import com.hbm.portimport.toolkit.ChunkRadiation;
import com.hbm.portimport.toolkit.IdTable;
import com.hbm.portimport.toolkit.ItemTable;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.portimport.toolkit.Tables;
import com.hbm.portimport.toolkit.Tsv;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.satellites.SatelliteDeathRay;
import dev.golem.core.gametest.GameTests;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import static com.hbm.gametest.portimport.neo.NeoFixtures.be;
import static com.hbm.gametest.portimport.neo.NeoFixtures.data;
import static com.hbm.gametest.portimport.neo.NeoFixtures.items;
import static com.hbm.gametest.portimport.neo.NeoFixtures.slot;
import static com.hbm.gametest.portimport.neo.NeoFixtures.stack;
import static com.hbm.gametest.portimport.neo.NeoFixtures.tank;

/**
 * The Neo Edition importer on Neo-shaped saves ({@link NeoFixtures}): every table target exists here, a 198A world
 * converts end to end (blocks, multiblock cores, machines, every item data form, entities, players, satellites,
 * radiation, biomes, stats), older releases read their own FluidType numbers, and a world the port still loads is left alone.
 */
public final class NeoImportGameTests {
    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    private static final String PLAYER = "e41e85f6-659a-3096-b309-306e0f675d9e";
    private static final Env GONE = new Env(id -> false, Map.of(), "test");
    private static final Names NAMES = NeoSource.SOURCE.names();

    static {
        TESTS.function("neoimport_tables_resolve", 20, () -> NeoImportGameTests::tablesResolve);
        TESTS.function("neoimport_world_198a", 40, () -> NeoImportGameTests::world198A);
        TESTS.function("neoimport_stack_forms", 20, () -> NeoImportGameTests::stackForms);
        TESTS.function("neoimport_release_188a", 20, () -> NeoImportGameTests::release188A);
        TESTS.function("neoimport_release_128a", 20, () -> NeoImportGameTests::release128A);
        TESTS.function("neoimport_release_upgraded", 20, () -> NeoImportGameTests::releaseUpgraded);
        TESTS.function("neoimport_release_unmarked_before_upgrade", 20, () -> NeoImportGameTests::releaseUnmarkedBeforeUpgrade);
        TESTS.function("neoimport_left_alone_while_loaded", 20, () -> NeoImportGameTests::leftAloneWhileLoaded);
        TESTS.function("neoimport_satellites_both_orders", 20, () -> NeoImportGameTests::satellitesBothOrders);
        TESTS.function("neoimport_satellites_128a", 20, () -> NeoImportGameTests::satellites128A);
        TESTS.function("neoimport_soyuz_stray_facing_east", 20, 8, () -> NeoImportGameTests::soyuzStrayFacingEast);
        TESTS.function("neoimport_mappers", 20, () -> NeoValueTests::mappers);
        TESTS.function("neoimport_torches_and_tools", 20, () -> NeoValueTests::torchesAndTools);
        TESTS.function("neoimport_soyuz_payload", 20, () -> NeoValueTests::soyuzPayload);
        TESTS.function("neoimport_found_after_start_without_importer", 20, () -> NeoImportGameTests::foundAfterStartWithoutImporter);
        TESTS.function("neoimport_contamination_ignore_armor", 20, () -> NeoValueTests::contaminationIgnoreArmor);
        TESTS.function("neoimport_release_from_chunks_when_level_dat_names_none", 20, () -> NeoImportGameTests::releaseFromChunks);
        TESTS.function("neoimport_chunk_radiation_every_pocket", 20, () -> NeoImportGameTests::chunkRadiationEveryPocket);
    }

    private NeoImportGameTests() {}

    // Every target the tables name exists in the running game.
    private static void tablesResolve(GameTestHelper helper) {
        Tables t = NeoSource.SOURCE.tables();
        List<String> missing = new ArrayList<>();
        t.blocks.rows().forEach((id, rows) -> {
            for (BlockTable.Row row : rows) {
                boolean needs = row.action() == BlockTable.Action.MAP || row.action() == BlockTable.Action.CORE;
                if (needs && !Continuum.hasBlock(row.target())) missing.add("block " + id + " -> " + row.target());
                if (row.action() == BlockTable.Action.REFUND && !Continuum.hasItem(row.target())) missing.add("refund " + id + " -> " + row.target());
            }
        });
        t.items.rows().forEach((id, rows) -> {
            for (ItemTable.Row row : rows) if (!row.parks() && !Continuum.hasItem(row.target())) missing.add("item " + id + " -> " + row.target());
        });
        t.entities.rows().forEach((id, to) -> {
            if (!to.equals(IdTable.PARK) && !Continuum.hasEntity(to)) missing.add("entity " + id + " -> " + to);
        });
        t.biomes.rows().forEach((id, to) -> {
            if (!to.equals(IdTable.PARK) && helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME)
                    .getOptional(ResourceLocation.parse(to)).isEmpty()) missing.add("biome " + id + " -> " + to);
        });
        for (String[] row : Tsv.read("/hbm_portimport/neo/effects.tsv", 3))
            if (!row[1].isEmpty() && !BuiltInRegistries.MOB_EFFECT.containsKey(ResourceLocation.parse(row[1]))) missing.add("effect " + row[0] + " -> " + row[1]);
        for (String[] row : Tsv.read("/hbm_portimport/neo/world_fluids.tsv", 3))
            if (!row[1].isEmpty() && BuiltInRegistries.FLUID.getOptional(ResourceLocation.parse(row[1])).isEmpty()) missing.add("world fluid " + row[0] + " -> " + row[1]);
        for (String[] row : Tsv.read("/hbm_portimport/neo/fluids.tsv", 5))
            if (!row[3].isEmpty() && !row[3].equals("minecraft:empty") && Fluids.byRegistryNameExact(row[3]) == Fluids.NONE)
                missing.add("fluid " + row[0] + " " + row[1] + " " + row[2] + " -> " + row[3]);
        for (String[] row : Tsv.read("/hbm_portimport/neo/block_entities.tsv", 3))
            if (!t.mappers.containsKey(row[0]) && !row[1].isEmpty() && !Set.of("hbmsntm:proxy_combo", "hbmsntm:crate_iron", "hbmsntm:crate_steel",
                    "hbmsntm:crate_desh", "hbmsntm:tower_small").contains(row[0])) missing.add("block entity without a mapper " + row[0]);
        helper.assertTrue(missing.isEmpty(), "every table target exists: " + missing);
        helper.succeed();
    }

    private static PortImport.Run<TableCtx> finish(PortImport.Run<TableCtx> run, MinecraftServer server) throws IOException {
        while (!run.advance(server, Long.MAX_VALUE)) {
            // a slice per call; the deadline never stops one early here
        }
        return run;
    }

    private static Map<BlockPos, CompoundTag> blockEntities(CompoundTag chunk) {
        Map<BlockPos, CompoundTag> out = new HashMap<>();
        for (Tag t : chunk.getList("block_entities", Tag.TAG_COMPOUND)) {
            CompoundTag be = (CompoundTag) t;
            out.put(new BlockPos(be.getInt("x"), be.getInt("y"), be.getInt("z")), be);
        }
        return out;
    }

    private static Map<BlockPos, CompoundTag> states(CompoundTag chunk) {
        Map<BlockPos, CompoundTag> out = new HashMap<>();
        int cx = chunk.getInt("xPos"), cz = chunk.getInt("zPos");
        for (Tag s : chunk.getList("sections", Tag.TAG_COMPOUND)) {
            CompoundTag section = (CompoundTag) s;
            PackedSection packed = new PackedSection(section.getCompound("block_states"));
            int sy = section.getByte("Y");
            for (int b = 0; b < 4096; b++) {
                CompoundTag entry = packed.palette.getCompound(packed.index[b]);
                if (entry.getString("Name").equals("minecraft:air")) continue;
                out.put(new BlockPos(cx * 16 + (b & 15), sy * 16 + (b >> 8), cz * 16 + ((b >> 4) & 15)), entry);
            }
        }
        return out;
    }

    private static Map<String, Integer> parked(Path world) throws IOException {
        Map<String, Integer> out = new HashMap<>();
        Path file = world.resolve(NAMES.leftovers());
        if (!Files.isRegularFile(file)) return out;
        for (Tag t : AtomicNbt.readCompressed(file).getList("records", Tag.TAG_COMPOUND)) {
            CompoundTag r = (CompoundTag) t;
            out.merge(r.getString("kind") + " " + r.getString("id"), 1, Integer::sum);
        }
        return out;
    }

    private static List<CompoundTag> parkedRecords(Path world, String kind) throws IOException {
        List<CompoundTag> out = new ArrayList<>();
        Path file = world.resolve(NAMES.leftovers());
        if (!Files.isRegularFile(file)) return out;
        for (Tag t : AtomicNbt.readCompressed(file).getList("records", Tag.TAG_COMPOUND))
            if (((CompoundTag) t).getString("kind").equals(kind)) out.add((CompoundTag) t);
        return out;
    }

    private static CompoundTag bySlot(CompoundTag inventoryHolder, int slot) {
        for (Tag t : inventoryHolder.getList("Items", Tag.TAG_COMPOUND)) if (((CompoundTag) t).getByte("Slot") == slot) return (CompoundTag) t;
        return new CompoundTag();
    }

    private static String component(CompoundTag stack, String key) {
        Tag value = stack.getCompound("components").get(key);
        return value == null ? null : value.toString();
    }

    private static void world198A(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(2, 1, 2));
        MinecraftServer server = helper.getLevel().getServer();
        Path world = null, backup = null;
        try {
            NeoFixtures f = new NeoFixtures("198A");
            world = f.world;
            BlockPos press = at, tank = near(at, 4, 0, 0), bobble = near(at, 0, 0, -1), nuke = near(at, 1, 0, -1), anvil = near(at, 2, 0, -1);
            BlockPos stairs = near(at, 3, 0, -1), sella = near(at, 4, 0, -1), duct = near(at, 5, 0, -1), chest = near(at, 0, 0, 2);
            f.block(press, "hbmsntm:machine_press", "facing=south", "type=core");
            f.block(press.above(), "hbmsntm:machine_press", "facing=up", "type=dummy");
            f.block(tank, "hbmsntm:machine_fluid_tank", "facing=east", "type=core");
            f.block(bobble, "hbmsntm:bobblehead", "meta=13", "direction=4");
            f.block(nuke, "hbmsntm:nuke_fat_man", "facing=west");
            f.block(anvil, "hbmsntm:anvil", "facing=north", "subtype=3");
            f.block(stairs, "hbmsntm:brick_concrete_stairs", "facing=east", "half=top", "shape=straight", "waterlogged=false");
            f.block(sella, "hbmsntm:sellafield_slaked", "variant=2", "color_level=7");
            f.block(duct, "hbmsntm:fluid_duct_neo", "meta=1", "north=false", "south=false", "east=false", "west=false", "up=false", "down=false");
            f.block(chest, "minecraft:chest", "facing=north", "type=single", "waterlogged=false");
            CompoundTag pressBe = be("hbmsntm:press", press);
            pressBe.put("Items", items(slot(stack("hbmsntm:stamp_iron_plate", 1, -1, null), 1), slot(stack("hbmsntm:ingot_steel", 5, -1, null), 2)));
            pressBe.putInt("press", 40);
            pressBe.putInt("burnTime", 160);
            pressBe.putInt("speed", 3);
            pressBe.putBoolean("ret", true);
            pressBe.putString("CustomName", "{\"text\":\"Main press\"}");
            f.blockEntity(pressBe);
            CompoundTag tankBe = be("hbmsntm:fluid_tank", tank);
            tank(tankBe, "Tank", 192000, 256000, 21);
            tankBe.putShort("Mode", (short) 2);
            tankBe.putBoolean("Exploded", false);
            tankBe.putBoolean("OnFire", false);
            tankBe.putBoolean("tilted", true);
            f.blockEntity(tankBe);
            CompoundTag bobbleBe = be("hbmsntm:bobblehead", bobble);
            bobbleBe.remove("muffled");
            bobbleBe.remove("tilted");
            f.blockEntity(bobbleBe);
            CompoundTag ductBe = be("hbmsntm:fluid_duct", duct);
            ductBe.putInt("Type", 29);
            f.blockEntity(ductBe);
            CompoundTag chestBe = be("minecraft:chest", chest);
            chestBe.remove("muffled");
            chestBe.remove("tilted");
            chestBe.put("Items", items(slot(stack("hbmsntm:fluid_tank_full", 1, 21, null), 0), slot(stack("hbmsntm:ammo_standard", 30, 12, null), 1)));
            f.blockEntity(chestBe);
            NeoFixtures.Chunk chunk = f.chunk(at);
            chunk.radiation = 0.5F;
            chunk.biome = "hbmsntm:crater";

            CompoundTag zombie = data("id", "minecraft:zombie");
            CompoundTag living = data("hfr_radiation", 153.0F, "hfr_digamma", 0.5F, "hfr_asbestos", 103, "hfr_bomb", 5,
                    "hfr_cont_count", 1, "cont_0", data("maxTime", 600, "time", 300, "maxRad", 5.0F), "ignoreArmor", false);
            zombie.put("neoforge:attachments", data("hbmsntm:ntm_living_attachments", living));
            ListTag effects = new ListTag();
            effects.add(data("id", "hbmsntm:radiation", "duration", 600, "amplifier", 1));
            effects.add(data("id", "minecraft:speed", "duration", 600, "amplifier", 0));
            zombie.put("active_effects", effects);
            f.entity(near(at, -2, 0, 3), zombie);
            f.entity(near(at, -3, 0, 3), data("id", "hbmsntm:missile_generic", "tX", 420, "tZ", 408, "sX", 20, "sZ", 8, "posX", 20.5D, "posY", -58.0D,
                    "posZ", 8.5D, "velocity", 0.25D, "decel", 0.0D, "accel", 0.0D, "moX", 0.0D, "moY", 0.0D, "moZ", 0.0D));
            f.entity(near(at, -4, 0, 3), data("id", "hbmsntm:fallout_rain", "Scale", 40, "Chunks", new int[]{1, 2, 3, 4}, "OuterChunks", new int[0]));
            f.entity(near(at, -5, 0, 3), data("id", "hbmsntm:tnt_primed_base", "Fuse", 40, "BlockId", 27000));
            f.entity(near(at, -6, 0, 3), data("id", "minecraft:item", "Item", stack("hbmsntm:ingot_uranium", 3, -1, null)));
            f.entity(near(at, -7, 0, 3), data("id", "hbmsntm:bomber", "BombStart", 50, "BombStop", 100, "BombRate", 2, "Type", 0, "Style", 1,
                    "TickCount", 60, "Health", 20.0F));
            f.write();

            CompoundTag player = new CompoundTag();
            ListTag inventory = new ListTag();
            inventory.add(slot(stack("hbmsntm:battery_pack", 1, 1, data("Charge", 9000000L)), 0));
            inventory.add(slot(stack("hbmsntm:ingot_grade_copper", 12, -1, null), 1));
            player.put("Inventory", inventory);
            player.put("EnderItems", items(slot(stack("hbmsntm:canned_conserve", 2, 19, null), 0)));
            player.put("neoforge:attachments", data("hbmsntm:ntm_living_attachments", data("hfr_radiation", 151.0F, "hfr_digamma", 2.5F),
                    "hbmsntm:ntm_player_attachments", data("shield", 25.0F, "maxShield", 50.0F, "reputation", 7, "hasReceivedBook", true, "enableMagnet", false)));
            ListTag pEffects = new ListTag();
            pEffects.add(data("id", "hbmsntm:stability", "duration", 600, "amplifier", 0));
            player.put("active_effects", pEffects);
            Files.createDirectories(world.resolve("playerdata"));
            AtomicNbt.writeCompressed(player, world.resolve("playerdata/" + PLAYER + ".dat"));
            Files.createDirectories(world.resolve("advancements"));
            Files.writeString(world.resolve("advancements/" + PLAYER + ".json"),
                    "{\"hbmsntm:root\":{\"criteria\":{\"tick\":\"x\"},\"done\":true},\"hbmsntm:recipes/misc/nugget_lead_from_ingot_lead\":{\"criteria\":{\"has\":\"x\"},\"done\":true},\"DataVersion\":3955}");
            Files.createDirectories(world.resolve("stats"));
            Files.writeString(world.resolve("stats/" + PLAYER + ".json"),
                    "{\"stats\":{\"minecraft:mined\":{\"hbmsntm:ore_uranium\":4},\"minecraft:used\":{\"hbmsntm:ingot_grade_copper\":2}},\"DataVersion\":3955}");

            PortImport.Run<TableCtx> run = PortImport.start(NeoSource.SOURCE, world, server, GONE);
            helper.assertTrue(run != null, "a world naming hbmsntm, which is not loaded, is converted");
            finish(run, server);
            ImportState state = ImportState.read(world, NAMES);
            helper.assertTrue(state != null && "done".equals(state.status()) && "198A".equals(state.sourceVersion()), "the state is done and names 198A");
            backup = world.resolveSibling(Files.readString(world.resolve(NAMES.backupRecord())).trim());

            CompoundTag out = NeoFixtures.readChunk(world.resolve("region"), new ChunkPos(at));
            helper.assertTrue(!out.toString().contains("hbmsntm"), "nothing of the port is left in the chunk: " + out);
            Map<BlockPos, CompoundTag> s = states(out);
            for (BlockPos pos : List.of(press, tank, bobble, nuke, anvil, stairs, sella, duct, chest))
                helper.assertTrue(s.containsKey(pos), "a block stands at " + pos.subtract(at) + ": " + s);
            helper.assertTrue("hbm:machine_press".equals(s.get(press).getString("Name"))
                    && "south".equals(s.get(press).getCompound("Properties").getString("facing")), "the press core keeps its facing: " + s.get(press));
            helper.assertTrue(!s.containsKey(press.above()), "a dummy cell becomes air, rebuilt from its core");
            helper.assertTrue("hbm:bobblehead".equals(s.get(bobble).getString("Name"))
                    && "4".equals(s.get(bobble).getCompound("Properties").getString("rotation")), "the bobblehead keeps its rotation: " + s.get(bobble));
            helper.assertTrue("5".equals(s.get(nuke).getCompound("Properties").getString("facing")) || "4".equals(s.get(nuke).getCompound("Properties").getString("facing")),
                    "a nuke's facing becomes Continuum's number: " + s.get(nuke));
            helper.assertTrue("4".equals(s.get(nuke).getCompound("Properties").getString("facing")), "west is 4: " + s.get(nuke));
            helper.assertTrue("hbm:anvil_desh".equals(s.get(anvil).getString("Name")), "anvil subtype 3 is the desh anvil: " + s.get(anvil));
            helper.assertTrue("top".equals(s.get(stairs).getCompound("Properties").getString("half")), "stairs copy their state: " + s.get(stairs));
            helper.assertTrue("7".equals(s.get(sella).getCompound("Properties").getString("shade")), "color_level becomes shade: " + s.get(sella));
            helper.assertTrue("hbm:fluid_duct_neo_colored".equals(s.get(duct).getString("Name")), "duct meta 1 is the colored duct: " + s.get(duct));
            String biome = out.getList("sections", Tag.TAG_COMPOUND).getCompound(0).getCompound("biomes").getList("palette", Tag.TAG_STRING).getString(0);
            helper.assertTrue("hbm:crater".equals(biome), "the crater biome is renamed: " + biome);
            helper.assertTrue(!out.contains("hfr_simple_radiation"), "the port's radiation key leaves the chunk");

            Map<BlockPos, CompoundTag> bes = blockEntities(out);
            CompoundTag p = bes.get(press);
            helper.assertTrue(p != null && "hbm:machine_press".equals(p.getString("id")) && p.getInt("progress") == 40 && p.getInt("burnTime") == 160
                    && p.getBoolean("isRetracting") && "Main press".equals(p.getString("customName")), "the press keeps its state: " + p);
            CompoundTag pressInv = p.getCompound("inventory");
            helper.assertTrue("hbm:stamp_iron_plate".equals(bySlot(pressInv, 1).getString("id")) && "hbm:ingot_steel".equals(bySlot(pressInv, 2).getString("id"))
                    && bySlot(pressInv, 2).getInt("count") == 5, "the press stacks keep their slots: " + pressInv);
            CompoundTag t = bes.get(tank);
            helper.assertTrue(t != null && t.getInt("tank") == 192000 && "hbm:oil".equals(t.getString("tank_type")) && t.getShort("mode") == 2,
                    "the tank keeps 198A crude oil (21) and its mode: " + t);
            CompoundTag b = bes.get(bobble);
            helper.assertTrue(b != null && "PHEO".equals(b.getString("type")), "the bobblehead's type moves from its state into its block entity: " + b);
            CompoundTag d = bes.get(duct);
            helper.assertTrue(d != null && "hbm:heavyoil".equals(d.getString("type")), "a duct's fluid number becomes 198A's heavy oil: " + d);
            CompoundTag c = bes.get(chest);
            helper.assertTrue("hbm:fluid_tank".equals(bySlot(c, 0).getString("id")) && "\"hbm:oil\"".equals(component(bySlot(c, 0), "hbm:fluid"))
                    && "1000".equals(component(bySlot(c, 0), "hbm:fluid_amount")), "a full tank item carries its fluid: " + bySlot(c, 0));
            helper.assertTrue("hbm:ammo_standard_m44_fmj".equals(bySlot(c, 1).getString("id")) && bySlot(c, 1).getInt("count") == 30,
                    "ammo meta 12 is M44 FMJ: " + bySlot(c, 1));

            CompoundTag ents = NeoFixtures.readChunk(world.resolve("entities"), new ChunkPos(at));
            Map<String, CompoundTag> byId = new HashMap<>();
            for (Tag e : ents.getList("Entities", Tag.TAG_COMPOUND)) byId.put(((CompoundTag) e).getString("id"), (CompoundTag) e);
            helper.assertTrue(byId.containsKey("minecraft:zombie"), "the zombie is kept: " + byId.keySet());
            CompoundTag z = byId.get("minecraft:zombie");
            CompoundTag props = z.getCompound("neoforge:attachments").getCompound("hbm:living_props");
            helper.assertTrue(props.getDouble("rads") == 153.0 && props.getInt("asbestos") == 103 && props.getList("cont", Tag.TAG_COMPOUND).size() == 1,
                    "the living attachment becomes living_props: " + props);
            helper.assertTrue(z.getList("active_effects", Tag.TAG_COMPOUND).getCompound(0).getString("id").startsWith("hbm:")
                    || z.getList("active_effects", Tag.TAG_COMPOUND).getCompound(1).getString("id").startsWith("hbm:"), "effects are renamed: " + z);
            CompoundTag missile = byId.get("hbm:entity_missile_generic");
            helper.assertTrue(missile != null && missile.getInt("tX") == 420 && missile.getDouble("poX") == 20.5 && missile.getDouble("veloc") == 0.25,
                    "a missile keeps its target and flight: " + missile);
            CompoundTag rain = byId.get("hbm:entity_fallout_rain");
            helper.assertTrue(rain != null && rain.getInt("scale") == 40 && rain.getIntArray("chunks").length == 4, "fallout keeps its scale and chunks: " + rain);
            CompoundTag bomber = byId.get("hbm:entity_bomber");
            helper.assertTrue(bomber != null && bomber.getFloat("health") == 20.0F && bomber.getInt("ticksExisted") == 60 && bomber.getInt("bombRate") == 2,
                    "a bomber keeps its damage, flight time and run: " + bomber);
            helper.assertTrue(!byId.containsKey("hbmsntm:tnt_primed_base") && byId.containsKey("minecraft:item")
                    && "hbm:ingot_uranium".equals(byId.get("minecraft:item").getCompound("Item").getString("id")), "primed TNT is parked, items convert: " + byId.keySet());

            CompoundTag pl = AtomicNbt.readCompressed(world.resolve("playerdata/" + PLAYER + ".dat"));
            CompoundTag battery = bySlot(wrap(pl.getList("Inventory", Tag.TAG_COMPOUND)), 0);
            helper.assertTrue("hbm:battery_lead".equals(battery.getString("id")) && "9000000L".equals(component(battery, "hbm:battery_charge")),
                    "a battery pack keeps its charge: " + battery);
            CompoundTag copper = bySlot(wrap(pl.getList("Inventory", Tag.TAG_COMPOUND)), 1);
            helper.assertTrue("hbm:ingot_red_copper".equals(copper.getString("id")), "grade copper is red copper: " + copper);
            CompoundTag ender = bySlot(wrap(pl.getList("EnderItems", Tag.TAG_COMPOUND)), 0);
            helper.assertTrue(ender.getString("id").startsWith("hbm:canned_conserve"), "ender chest stacks convert: " + ender);
            CompoundTag pprops = pl.getCompound("neoforge:attachments").getCompound("hbm:living_props");
            helper.assertTrue(pprops.getDouble("rads") == 151.0 && pprops.getFloat("shield") == 25F && pprops.getInt("reputation") == 7
                    && !pprops.getBoolean("enableMagnet") && !pl.getCompound("neoforge:attachments").contains("hbmsntm:ntm_player_attachments"),
                    "both attachments become living_props: " + pprops);
            helper.assertTrue("hbm:stability".equals(pl.getList("active_effects", Tag.TAG_COMPOUND).getCompound(0).getString("id")),
                    "the player's effect is renamed: " + pl.getList("active_effects", Tag.TAG_COMPOUND));
            JsonObject stats = JsonParser.parseString(Files.readString(world.resolve("stats/" + PLAYER + ".json"))).getAsJsonObject().getAsJsonObject("stats");
            helper.assertTrue(stats.getAsJsonObject("minecraft:mined").has("hbm:ore_uranium")
                    && stats.getAsJsonObject("minecraft:used").has("hbm:ingot_red_copper"), "stats follow the renames: " + stats);
            JsonObject adv = JsonParser.parseString(Files.readString(world.resolve("advancements/" + PLAYER + ".json"))).getAsJsonObject();
            helper.assertTrue(!adv.toString().contains("hbmsntm"), "the port's advancements leave the file: " + adv);

            Map<String, Integer> parked = parked(world);
            helper.assertTrue(parked.getOrDefault("entity hbmsntm:tnt_primed_base", 0) == 1, "primed TNT is parked: " + parked);
            helper.assertTrue(parked.getOrDefault("block_entity_field hbmsntm:fluid_tank", 0) == 1, "a tilted tank's tilt is parked: " + parked);
            helper.assertTrue(parked.getOrDefault("living_props minecraft:zombie", 0) == 1 && parked.getOrDefault("living_props ", 0) == 1,
                    "the bomb timer and the book flag are parked: " + parked);
            String report = Files.readString(world.resolve(NAMES.report()));
            helper.assertTrue(report.contains("block entity fields Continuum did not keep 0"), "Continuum keeps every converted field: " + report);
            helper.assertTrue(report.contains("chunk radiation set 1") && report.contains("multiblocks rebuilt 2"), "radiation and cores are done live: " + report);

            byte[] region = Files.readAllBytes(world.resolve("region/r." + new ChunkPos(at).getRegionX() + "." + new ChunkPos(at).getRegionZ() + ".mca"));
            helper.assertTrue(PortImport.start(NeoSource.SOURCE, world, server, GONE) == null, "a done world is left alone");
            helper.assertTrue(Arrays.equals(region, Files.readAllBytes(world.resolve("region/r." + new ChunkPos(at).getRegionX() + "." + new ChunkPos(at).getRegionZ() + ".mca"))),
                    "a rerun writes nothing");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            RadiationSystemNT.setRadForCoord(helper.getLevel(), at, 0);
            delete(world);
            delete(backup);
        }
        helper.succeed();
    }

    /** {@code at} moved by the offsets, wrapped so it stays in {@code at}'s chunk: every check reads one chunk. */
    private static BlockPos near(BlockPos at, int dx, int dy, int dz) {
        return new BlockPos((at.getX() & ~15) | ((at.getX() + dx) & 15), at.getY() + dy, (at.getZ() & ~15) | ((at.getZ() + dz) & 15));
    }

    private static CompoundTag wrap(ListTag items) {
        CompoundTag holder = new CompoundTag();
        holder.put("Items", items);
        return holder;
    }

    private static void stackForms(GameTestHelper helper) {
        Path world = null;
        try {
            NeoFixtures f = new NeoFixtures("198A");
            world = f.world;
            TableCtx ctx = NeoSource.SOURCE.context(world, helper.getLevel().getServer());
            NeoSource.SOURCE.prepare(ImportState.create(world, NAMES, "198A", 0, "test"), ctx);
            Map<String, CompoundTag> out = new HashMap<>();
            Object[][] forms = {
                    {"fluid_icon", stack("hbmsntm:fluid_icon", 1, 2, data("Fill", 1002, "Pressure", 2))},
                    {"identifier", stack("hbmsntm:fluid_identifier_multi", 1, 21, data("Fluid1", 21, "Fluid2", 2))},
                    {"identifier_unknown", stack("hbmsntm:fluid_identifier_multi", 1, 21, data("Fluid1", 1000, "Fluid2", 21))},
                    {"identifier_old", stack("hbmsntm:fluid_identifier_multi", 1, -1, data("Primary", 11, "Secondary", 2))},
                    {"blowtorch", stack("hbmsntm:blowtorch", 1, -1, data("12", 4000))},
                    {"acetylene", stack("hbmsntm:acetylene_torch", 1, -1, data("14", 8000, "20", 16000))},
                    {"designator", stack("hbmsntm:designator", 1, -1, data("x", 100, "z", -200))},
                    {"detonator", stack("hbmsntm:detonator", 1, -1, data("x", 10, "y", -60, "z", 20))},
                    {"multi", stack("hbmsntm:detonator_multi", 1, -1, data("xValues", new int[]{1, 2}, "yValues", new int[]{3, 4}, "zValues", new int[]{5, 6}))},
                    {"deadman", stack("hbmsntm:detonator_deadman", 1, -1, data("x", 5, "y", -60, "z", 7, "lastUser", "Someone"))},
                    {"key", stack("hbmsntm:key", 1, -1, data("pins", 4242))},
                    {"chip", stack("hbmsntm:satellite_laser", 1, -1, data("freq", 1111))},
                    {"no9", stack("hbmsntm:no9", 1, -1, data("isOn", true))},
                    {"gun", stack("hbmsntm:gun_debug", 1, -1, data("wear_0", 37.5F, "mode_0", 0, "magcount0", 5, "state_0", 0, "lastanim_0", 3))},
                    {"cell", stack("hbmsntm:cell_antimatter", 1, -1, null)},
                    {"barrel", stack("hbmsntm:fluid_barrel_full", 1, 2, null)},
                    {"blueprints", stack("hbmsntm:blueprints", 1, -1, data("pool", "plates"))},
                    {"tank_item", stack("hbmsntm:machine_fluid_tank", 1, -1, data("persistent", data("Tank", 200000, "Tank_max", 256000, "Tank_type", 2, "Mode", 2, "HasExploded", false, "OnFire", false)))},
                    {"redd_item", stack("hbmsntm:machine_battery_redd", 1, -1, data("persistent", data("Power", new byte[]{1, 0, 0}, "Muffled", true)))},
                    {"cigarette", stack("hbmsntm:cigarette", 1, -1, data("count", 30, "entity", 0))},
                    {"plain_meta0", stack("hbmsntm:battery_pack", 1, -1, data("Charge", 5L))},
                    {"welded", stack("hbmsntm:cast_plate_welded", 3, 1, null)},
                    {"nugget_m2", stack("hbmsntm:nugget_u238m2", 20, -1, null)},
                    {"black_hole", stack("hbmsntm:black_hole", 1, -1, null)},
            };
            for (Object[] form : forms) out.put((String) form[0], ctx.stack(((CompoundTag) form[1]).copy(), "test " + form[0]));
            CompoundTag chest = stack("minecraft:iron_chestplate", 1, -1, data("ntm_armor_mods", data("mod_slot_2", stack("hbmsntm:ingot_steel", 1, -1, null))));
            out.put("armor", ctx.stack(chest, "test armor"));
            CompoundTag shulker = stack("minecraft:shulker_box", 1, -1, null);
            ListTag container = new ListTag();
            container.add(data("slot", 0, "item", stack("hbmsntm:ingot_uranium", 4, -1, null)));
            shulker.getCompound("components").put("minecraft:container", container);
            if (!shulker.contains("components")) {
                CompoundTag components = new CompoundTag();
                components.put("minecraft:container", container);
                shulker.put("components", components);
            }
            out.put("shulker", ctx.stack(shulker, "test shulker"));

            helper.assertTrue("\"minecraft:water\"".equals(component(out.get("fluid_icon"), "hbm:fluid")) && "1002".equals(component(out.get("fluid_icon"), "hbm:fluid_amount"))
                    && "2".equals(component(out.get("fluid_icon"), "hbm:fluid_pressure")), "fluid icon: " + out.get("fluid_icon"));
            helper.assertTrue(String.valueOf(component(out.get("identifier"), "hbm:fluid_identifier")).contains("hbm:oil")
                    && String.valueOf(component(out.get("identifier"), "hbm:fluid_identifier")).contains("minecraft:water"), "identifier: " + out.get("identifier"));
            boolean demoKept = false;
            for (Tag t : ctx.parking.records()) {
                CompoundTag record = (CompoundTag) t;
                demoKept |= record.getString("where").contains("identifier_unknown") && record.getCompound("nbt").toString().contains("Fluid1");
            }
            helper.assertTrue(String.valueOf(component(out.get("identifier_unknown"), "hbm:fluid_identifier")).contains("hbm:oil") && demoKept,
                    "an identifier side with no Continuum fluid is parked, the other kept: " + out.get("identifier_unknown"));
            helper.assertTrue(String.valueOf(component(out.get("identifier_old"), "hbm:fluid_identifier")).contains("hbm:kerosene"), "old identifier keys: " + out.get("identifier_old"));
            helper.assertTrue("4000".equals(component(out.get("blowtorch"), "hbm:fluid_amount")), "blowtorch gas: " + out.get("blowtorch"));
            helper.assertTrue("8000".equals(component(out.get("acetylene"), "hbm:torch_unsaturateds")) && "16000".equals(component(out.get("acetylene"), "hbm:torch_oxygen")),
                    "acetylene torch: " + out.get("acetylene"));
            helper.assertTrue("100".equals(component(out.get("designator"), "hbm:designator_x")) && "-200".equals(component(out.get("designator"), "hbm:designator_z")), "designator: " + out.get("designator"));
            helper.assertTrue(component(out.get("detonator"), "hbm:detonator_target") != null, "detonator: " + out.get("detonator"));
            helper.assertTrue(component(out.get("multi"), "hbm:detonator_positions") != null, "multi detonator: " + out.get("multi"));
            helper.assertTrue(component(out.get("deadman"), "hbm:detonator_target") != null, "deadman: " + out.get("deadman"));
            helper.assertTrue("4242".equals(component(out.get("key"), "hbm:key_pins")), "key: " + out.get("key"));
            helper.assertTrue(String.valueOf(component(out.get("chip"), "hbm:persistent_data")).contains("1111"), "chip: " + out.get("chip"));
            helper.assertTrue(String.valueOf(component(out.get("no9"), "hbm:persistent_data")).contains("isOn"), "no9: " + out.get("no9"));
            helper.assertTrue(String.valueOf(component(out.get("gun"), "hbm:gun_data")).contains("wear_0"), "gun: " + out.get("gun"));
            helper.assertTrue("hbm:cell".equals(out.get("cell").getString("id")) && "\"hbm:amat\"".equals(component(out.get("cell"), "hbm:fluid")), "cell: " + out.get("cell"));
            helper.assertTrue("hbm:fluid_barrel".equals(out.get("barrel").getString("id")) && "16000".equals(component(out.get("barrel"), "hbm:fluid_amount")), "barrel: " + out.get("barrel"));
            helper.assertTrue("\"plates\"".equals(component(out.get("blueprints"), "hbm:blueprint_pool")), "blueprints: " + out.get("blueprints"));
            helper.assertTrue(String.valueOf(component(out.get("tank_item"), "minecraft:custom_data")).contains("minecraft:water"), "fluid tank item: " + out.get("tank_item"));
            helper.assertTrue(component(out.get("redd_item"), "hbm:battery_redd_power") != null, "REDD item: " + out.get("redd_item"));
            helper.assertTrue("hbm:battery_redstone".equals(out.get("plain_meta0").getString("id")), "no meta is meta 0: " + out.get("plain_meta0"));
            helper.assertTrue(String.valueOf(component(out.get("armor"), "hbm:armor_mods")).contains("hbm:ingot_steel"), "armor mods: " + out.get("armor"));
            helper.assertTrue(String.valueOf(component(out.get("shulker"), "minecraft:container")).contains("hbm:ingot_uranium"), "shulker contents: " + out.get("shulker"));
            Map<String, Integer> parked = new HashMap<>();
            for (Tag t : ctx.parking.records())
                parked.merge(((CompoundTag) t).getString("kind") + " " + ((CompoundTag) t).getString("id"), 1, Integer::sum);
            helper.assertTrue(parked.containsKey("stack_data hbmsntm:cigarette") && parked.containsKey("stack_data hbmsntm:detonator_deadman")
                    && parked.containsKey("stack_data hbmsntm:gun_debug"), "runtime keys are parked: " + parked);
            // a welded plate is two cast plates; nine nuggets make an ingot and the two left over are parked
            helper.assertTrue("hbm:plate_cast_gold".equals(out.get("welded").getString("id")) && out.get("welded").getInt("count") == 6,
                    "welded plate refund: " + out.get("welded"));
            helper.assertTrue("hbm:ingot_u238m2".equals(out.get("nugget_m2").getString("id")) && out.get("nugget_m2").getInt("count") == 2,
                    "nugget refund: " + out.get("nugget_m2"));
            int left = 0;
            for (Tag t : ctx.parking.records()) {
                CompoundTag record = (CompoundTag) t;
                if (record.getString("id").equals("hbmsntm:nugget_u238m2")) left += record.getCompound("nbt").getInt("count");
            }
            helper.assertTrue(left == 2, "nugget remainder parked: " + left);
            helper.assertTrue("hbm:singularity_bhole".equals(out.get("black_hole").getString("id")), "black hole: " + out.get("black_hole"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
        }
        helper.succeed();
    }

    /** A world of one release: a tank, a duct and a fluid tank item in one chunk, all saved with that release's numbers. */
    private static Path release(GameTestHelper helper, String levelRelease, String marker, int tankType, int ductType, int itemMeta,
                                BlockPos at, long lastUpdate) throws IOException {
        NeoFixtures f = new NeoFixtures(levelRelease);
        fill(f, marker, tankType, ductType, itemMeta, at, lastUpdate);
        f.write();
        return f.world;
    }

    private static void fill(NeoFixtures f, String marker, int tankType, int ductType, int itemMeta, BlockPos at, long lastUpdate) {
        f.block(at, "hbmsntm:machine_fluid_tank", "facing=north", "type=core");
        CompoundTag tank = be("hbmsntm:fluid_tank", at);
        markRelease(tank, marker);
        tank(tank, "Tank", 1000, 256000, tankType);
        f.blockEntity(tank);
        f.block(near(at, 1, 0, 0), "hbmsntm:fluid_duct_neo", "meta=0");
        CompoundTag duct = be("hbmsntm:fluid_duct", near(at, 1, 0, 0));
        markRelease(duct, marker);
        duct.putInt("Type", ductType);
        f.blockEntity(duct);
        f.block(near(at, 2, 0, 0), "minecraft:chest", "facing=north");
        CompoundTag chest = be("minecraft:chest", near(at, 2, 0, 0));
        chest.remove("muffled");
        chest.remove("tilted");
        chest.put("Items", items(slot(stack("hbmsntm:fluid_tank_full", 1, itemMeta, null), 0)));
        f.blockEntity(chest);
        f.chunk(at).lastUpdate = lastUpdate;
    }

    /** The keys each release's block entity base writes: 128A {@code muffled}, 188A {@code Muffled}, 198A both lower-case keys. */
    private static void markRelease(CompoundTag be, String release) {
        be.remove("muffled");
        be.remove("tilted");
        switch (release) {
            case "128A" -> be.putBoolean("muffled", false);
            case "188A" -> be.putBoolean("Muffled", false);
            case "none" -> { }
            default -> {
                be.putBoolean("muffled", false);
                be.putBoolean("tilted", false);
            }
        }
    }

    private static String[] fluids(Path world, BlockPos at) throws IOException {
        CompoundTag chunk = NeoFixtures.readChunk(world.resolve("region"), new ChunkPos(at));
        Map<BlockPos, CompoundTag> bes = blockEntities(chunk);
        return new String[]{bes.get(at).getString("tank_type"), bes.get(near(at, 1, 0, 0)).getString("type"),
                String.valueOf(component(bySlot(bes.get(near(at, 2, 0, 0)), 0), "hbm:fluid"))};
    }

    private static void release188A(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        Path world = null, backup = null;
        try {
            // 188A: 9 KEROSENE, 16 KEROSENE_REFORM, 14 OXYGEN
            world = release(helper, "188A", "188A", 9, 16, 14, at, 100);
            finish(PortImport.start(NeoSource.SOURCE, world, helper.getLevel().getServer(), GONE), helper.getLevel().getServer());
            backup = world.resolveSibling(Files.readString(world.resolve(NAMES.backupRecord())).trim());
            String[] f = fluids(world, at);
            helper.assertTrue("hbm:kerosene".equals(f[0]) && "hbm:kerosene_reform".equals(f[1]) && "\"hbm:oxygen\"".equals(f[2]),
                    "188A numbers read as 188A's fluids: " + Arrays.toString(f));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
            delete(backup);
        }
        helper.succeed();
    }

    private static void release128A(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        Path world = null, backup = null;
        try {
            NeoFixtures f = new NeoFixtures("128A");
            world = f.world;
            // 128A: 3 LAVA, 4 KEROSENE, 9 OXYGEN
            fill(f, "128A", 3, 4, 9, at, 100);
            f.block(near(at, 0, 0, -1), "hbmsntm:plushie_derg");
            CompoundTag plushie = be("hbmsntm:plushie", near(at, 0, 0, -1));
            plushie.remove("muffled");
            plushie.remove("tilted");
            plushie.putByte("Type", (byte) 3);
            f.blockEntity(plushie);
            f.block(near(at, 1, 0, -1), "hbmsntm:crashed_bomb_nuke");
            f.block(near(at, 2, 0, -1), "hbmsntm:nuke_fat_man", "facing=west");
            CompoundTag nuke = be("hbmsntm:nuke_fat_man", near(at, 2, 0, -1));
            markRelease(nuke, "128A");
            nuke.put("Items", new ListTag());
            nuke.putString("Name", "{\"text\":\"Bunker A\"}");
            f.blockEntity(nuke);
            f.write();
            finish(PortImport.start(NeoSource.SOURCE, world, helper.getLevel().getServer(), GONE), helper.getLevel().getServer());
            backup = world.resolveSibling(Files.readString(world.resolve(NAMES.backupRecord())).trim());
            String[] fl = fluids(world, at);
            helper.assertTrue("minecraft:lava".equals(fl[0]) && "hbm:kerosene".equals(fl[1]) && "\"hbm:oxygen\"".equals(fl[2]),
                    "128A numbers read as 128A's fluids: " + Arrays.toString(fl));
            CompoundTag chunk = NeoFixtures.readChunk(world.resolve("region"), new ChunkPos(at));
            CompoundTag p = blockEntities(chunk).get(near(at, 0, 0, -1));
            helper.assertTrue("hbm:plushie".equals(states(chunk).get(near(at, 0, 0, -1)).getString("Name")) && p != null && "DERG".equals(p.getString("type")),
                    "a 128A plushie block is Continuum's plushie with its type: " + p);
            helper.assertTrue("hbm:crashed_bomb_nuke".equals(states(chunk).get(near(at, 1, 0, -1)).getString("Name")), "128A dud blocks keep their id");
            CompoundTag named = blockEntities(chunk).get(near(at, 2, 0, -1));
            helper.assertTrue(named != null && "Bunker A".equals(named.getString("customName")), "a 128A nuke keeps the name it saved as Name: " + named);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
            delete(backup);
        }
        helper.succeed();
    }

    /** A 188A world opened once on 198A: chunks 198A saved again read 198A's numbers, the rest 188A's. */
    private static void releaseUpgraded(GameTestHelper helper) {
        BlockPos old = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos fresh = old.offset(32, 0, 0), untouched = old.offset(64, 0, 0);
        Path world = null, backup = null;
        try {
            NeoFixtures f = new NeoFixtures("198A");
            world = f.world;
            fill(f, "188A", 16, 16, 16, old, 0);
            fill(f, "198A", 16, 16, 16, fresh, 400);
            fill(f, "none", 16, 16, 16, untouched, 0);
            // the unmarked chunk has nothing to tell by but its save time; its tank and duct carry no release keys
            f.write();
            finish(PortImport.start(NeoSource.SOURCE, world, helper.getLevel().getServer(), GONE), helper.getLevel().getServer());
            backup = world.resolveSibling(Files.readString(world.resolve(NAMES.backupRecord())).trim());
            String[] a = fluids(world, old), b = fluids(world, fresh), c = fluids(world, untouched);
            helper.assertTrue("hbm:kerosene_reform".equals(a[0]) && "\"hbm:kerosene_reform\"".equals(a[2]), "a chunk 188A saved reads 188A's 16: " + Arrays.toString(a));
            helper.assertTrue("hbm:sulfuric_acid".equals(b[0]) && "\"hbm:sulfuric_acid\"".equals(b[2]), "a chunk 198A saved again reads 198A's 16: " + Arrays.toString(b));
            helper.assertTrue("hbm:kerosene_reform".equals(c[0]), "an unmarked chunk saved no later than 188A's reads 188A's: " + Arrays.toString(c));
            helper.assertTrue(Files.readString(world.resolve(NAMES.report())).contains("chunks read as Neo 188A 2"), "the report counts chunks per release");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
            delete(backup);
        }
        helper.succeed();
    }

    /**
     * A 128A world upgraded to 198A whose only 128A-marked chunk is an early outpost: an unmarked chunk saved after it but
     * before 198A's first save still holds 128A's numbers.
     */
    private static void releaseUnmarkedBeforeUpgrade(GameTestHelper helper) {
        BlockPos outpost = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos storage = outpost.offset(32, 0, 0), base = outpost.offset(64, 0, 0);
        Path world = null, backup = null;
        try {
            NeoFixtures f = new NeoFixtures("198A");
            world = f.world;
            fill(f, "128A", 3, 4, 9, outpost, 50);
            fill(f, "none", 3, 4, 9, storage, 100);
            fill(f, "198A", 21, 21, 21, base, 500);
            f.write();
            finish(PortImport.start(NeoSource.SOURCE, world, helper.getLevel().getServer(), GONE), helper.getLevel().getServer());
            backup = world.resolveSibling(Files.readString(world.resolve(NAMES.backupRecord())).trim());
            String[] c = fluids(world, storage);
            helper.assertTrue("minecraft:lava".equals(c[0]) && "\"hbm:oxygen\"".equals(c[2]),
                    "an unmarked chunk saved before 198A's first save reads 128A's numbers: " + Arrays.toString(c));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
            delete(backup);
        }
        helper.succeed();
    }

    /** 188A's stray launcher core facing east, as it does when the player faced west, is told from the real one by position. */
    private static void soyuzStrayFacingEast(GameTestHelper helper) {
        BlockPos stray = helper.absolutePos(new BlockPos(1, 1, 1)), real = stray.above(4);
        Path world = null, backup = null;
        try {
            NeoFixtures f = new NeoFixtures("188A");
            world = f.world;
            f.block(stray, "hbmsntm:soyuz_launcher", "facing=east", "type=core");
            f.block(real, "hbmsntm:soyuz_launcher", "facing=east", "type=core");
            CompoundTag loaded = be("hbmsntm:soyuz_launcher", stray);
            markRelease(loaded, "188A");
            loaded.putLong("power", 1000L);
            f.blockEntity(loaded);
            CompoundTag core = be("hbmsntm:soyuz_launcher", real);
            markRelease(core, "188A");
            f.blockEntity(core);
            f.write();
            finish(PortImport.start(NeoSource.SOURCE, world, helper.getLevel().getServer(), GONE), helper.getLevel().getServer());
            backup = world.resolveSibling(Files.readString(world.resolve(NAMES.backupRecord())).trim());
            CompoundTag chunk = NeoFixtures.readChunk(world.resolve("region"), new ChunkPos(stray));
            CompoundTag at = states(chunk).get(stray);
            helper.assertTrue(at == null || !"hbm:soyuz_launcher".equals(at.getString("Name")), "the stray core is no second launcher: " + at);
            CompoundTag moved = blockEntities(chunk).get(real);
            helper.assertTrue(moved != null && moved.getLong("power") == 1000L && !blockEntities(chunk).containsKey(stray),
                    "the stray's data moved into the real core: " + moved);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
            delete(backup);
        }
        helper.succeed();
    }

    private static void leftAloneWhileLoaded(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        Path world = null;
        try {
            world = release(helper, "198A", "198A", 21, 21, 21, at, 0);
            Path region = world.resolve("region/r." + new ChunkPos(at).getRegionX() + "." + new ChunkPos(at).getRegionZ() + ".mca");
            byte[] before = Files.readAllBytes(region);
            Env loaded = new Env("hbmsntm"::equals, Map.of(), "test");
            helper.assertTrue(PortImport.start(NeoSource.SOURCE, world, helper.getLevel().getServer(), loaded) == null, "while hbmsntm is loaded nothing runs");
            helper.assertTrue(!Files.exists(world.resolve(NAMES.stateFile())) && Arrays.equals(before, Files.readAllBytes(region)), "the world is left as it was");
            Env mismatch = new Env(id -> false, Map.of("hbmsntm", "198A"), "test");
            CompoundTag level = AtomicNbt.readCompressed(world.resolve("level.dat"));
            level.remove("fml");
            AtomicNbt.writeCompressed(level, world.resolve("level.dat"));
            helper.assertTrue(NeoSource.SOURCE.detect(world, mismatch).found(), "a level.dat the server already rewrote is found through the loader's mismatch report");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
        }
        helper.succeed();
    }

    // A world one start without the importer saved: level.dat and the loader name no hbmsntm, its chunks still do.
    private static void foundAfterStartWithoutImporter(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        Path world = null, vanilla = null, backup = null;
        String switchKey = "hbm." + NeoSource.SOURCE.id() + "import";
        try {
            world = release(helper, "198A", "198A", 21, 21, 21, at, 0);
            CompoundTag level = AtomicNbt.readCompressed(world.resolve("level.dat"));
            level.remove("fml");
            AtomicNbt.writeCompressed(level, world.resolve("level.dat"));
            Source.Detection found = NeoSource.SOURCE.detect(world, GONE);
            helper.assertTrue(found.found() && found.why().contains("chunks"), "the port's ids in its chunks find the world: " + found.why());

            NeoFixtures plain = new NeoFixtures("198A");
            vanilla = plain.world;
            plain.block(at, "minecraft:stone");
            plain.write();
            AtomicNbt.writeCompressed(level, vanilla.resolve("level.dat"));
            helper.assertTrue(!NeoSource.SOURCE.detect(vanilla, GONE).found(), "a world without the port's ids is not the port's");

            // the skip switch notes the world, so a later start converts it even once the chunks no longer tell
            System.setProperty(switchKey, "off");
            helper.assertTrue(PortImport.start(NeoSource.SOURCE, world, helper.getLevel().getServer(), GONE) == null, "the switch skips the import");
            System.clearProperty(switchKey);
            helper.assertTrue(Files.isRegularFile(world.resolve(NAMES.seen())) && !Files.exists(world.resolve(NAMES.stateFile())),
                    "the skipped start noted the world and converted nothing");
            for (Path region : RegionIo.regionFiles(world.resolve("region"))) Files.delete(region);
            helper.assertTrue(!NeoSource.SOURCE.detect(world, GONE).found(), "with its chunks gone only the note tells");
            PortImport.Run<TableCtx> run = PortImport.start(NeoSource.SOURCE, world, helper.getLevel().getServer(), GONE);
            helper.assertTrue(run != null && Files.exists(world.resolve(NAMES.stateFile())), "the noted world converts on the next start");
            finish(run, helper.getLevel().getServer());
            backup = world.resolveSibling(Files.readString(world.resolve(NAMES.backupRecord())).trim());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            System.clearProperty(switchKey);
            delete(world);
            delete(vanilla);
            delete(backup);
        }
        helper.succeed();
    }

    /**
     * A 188A world whose level.dat lost the mod list: the chunk markers name the release, so the player and an unmarked
     * chunk saved after the last marked one read 188A's numbers (9 KEROSENE, 12 UNSATURATEDS), not 198A's.
     */
    private static void releaseFromChunks(GameTestHelper helper) {
        BlockPos marked = helper.absolutePos(new BlockPos(1, 1, 1)), late = marked.offset(32, 0, 0);
        Path world = null, backup = null;
        try {
            NeoFixtures f = new NeoFixtures("188A");
            world = f.world;
            fill(f, "188A", 9, 9, 9, marked, 100);
            fill(f, "none", 9, 9, 12, late, 500);
            f.write();
            CompoundTag level = AtomicNbt.readCompressed(world.resolve("level.dat"));
            level.remove("fml");
            AtomicNbt.writeCompressed(level, world.resolve("level.dat"));
            CompoundTag player = new CompoundTag();
            player.put("Inventory", items(slot(stack("hbmsntm:fluid_tank_full", 1, 9, null), 0)));
            Files.createDirectories(world.resolve("playerdata"));
            AtomicNbt.writeCompressed(player, world.resolve("playerdata/" + PLAYER + ".dat"));
            finish(PortImport.start(NeoSource.SOURCE, world, helper.getLevel().getServer(), GONE), helper.getLevel().getServer());
            backup = world.resolveSibling(Files.readString(world.resolve(NAMES.backupRecord())).trim());
            String[] c = fluids(world, late);
            helper.assertTrue("hbm:kerosene".equals(c[0]) && "\"hbm:unsaturateds\"".equals(c[2]),
                    "an unmarked chunk saved after the last 188A chunk reads 188A's numbers: " + Arrays.toString(c));
            CompoundTag tank = bySlot(wrap(AtomicNbt.readCompressed(world.resolve("playerdata/" + PLAYER + ".dat")).getList("Inventory", Tag.TAG_COMPOUND)), 0);
            helper.assertTrue("\"hbm:kerosene\"".equals(component(tank, "hbm:fluid")), "the player's tank reads 188A's 9: " + tank);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
            delete(backup);
        }
        helper.succeed();
    }

    /**
     * A chunk's radiation reaches every pocket: in the topmost section a rad-resistant floor at the centre height makes the
     * centre block a wall and splits the section in two, and both halves take the port's value.
     */
    private static void chunkRadiationEveryPocket(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        ChunkPos chunk = new ChunkPos(at);
        int sy = level.getMaxSection() - 1, floor = (sy << 4) + 8;
        BlockState wall = ModDecoContent.brick_ducrete.get().defaultBlockState();
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) level.setBlock(new BlockPos(chunk.getMinBlockX() + x, floor, chunk.getMinBlockZ() + z), wall, 2);
        RadiationSystemNT.markSectionForRebuild(level, new BlockPos(chunk.getMiddleBlockX(), floor, chunk.getMiddleBlockZ()));
        Path world = null, backup = null;
        try {
            NeoFixtures f = new NeoFixtures("198A");
            world = f.world;
            f.chunk(at).radiation = 5F;
            f.write();
            finish(PortImport.start(NeoSource.SOURCE, world, level.getServer(), GONE), level.getServer());
            backup = world.resolveSibling(Files.readString(world.resolve(NAMES.backupRecord())).trim());
            double below = RadiationSystemNT.getRadForCoord(level, new BlockPos(chunk.getMinBlockX() + 3, floor - 5, chunk.getMinBlockZ() + 3));
            double above = RadiationSystemNT.getRadForCoord(level, new BlockPos(chunk.getMinBlockX() + 3, floor + 5, chunk.getMinBlockZ() + 3));
            helper.assertTrue(Math.abs(below - 5) < 1e-3 && Math.abs(above - 5) < 1e-3, "both pockets of a split section take the chunk's radiation: " + below + ", " + above);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++)
                level.setBlock(new BlockPos(chunk.getMinBlockX() + x, floor, chunk.getMinBlockZ() + z), Blocks.AIR.defaultBlockState(), 2);
            ChunkRadiation.chunk(level, chunk.x, chunk.z, 0, false);
            delete(world);
            delete(backup);
        }
        helper.succeed();
    }

    private static void satellitesBothOrders(GameTestHelper helper) {
        Path world = null, backup = null;
        int laser = 734211, radar = 734212;
        SatelliteSavedData sats = SatelliteSavedData.get(helper.getLevel().getServer().overworld());
        try {
            NeoFixtures f = new NeoFixtures("198A");
            world = f.world;
            f.write();
            // fresh save order (data compound in SatData_i), and the order a save after one reload holds (swapped)
            CompoundTag content = data("SatellitesCount", 2, "SatId_0", 0, "SatData_0", data("LastOP", 1765300000000L), "SatFreq_0", laser,
                    "SatId_1", 1, "SatData_1", radar, "SatFreq_1", new CompoundTag());
            Files.createDirectories(world.resolve("data"));
            CompoundTag file = new CompoundTag();
            file.put("data", content);
            AtomicNbt.writeCompressed(file, world.resolve("data/satellites.dat"));
            finish(PortImport.start(NeoSource.SOURCE, world, helper.getLevel().getServer(), GONE), helper.getLevel().getServer());
            backup = world.resolveSibling(Files.readString(world.resolve(NAMES.backupRecord())).trim());
            helper.assertTrue(sats.sats.get(laser) != null && "laser".equals(sats.sats.get(laser).type().name())
                    && sats.sats.get(laser) instanceof SatelliteDeathRay ray && ray.lastShot == 0L,
                    "the laser keeps its frequency and starts charged (LastOP is wall-clock ms): " + sats.sats.get(laser));
            helper.assertTrue(sats.sats.get(radar) != null && "radar".equals(sats.sats.get(radar).type().name()), "the swapped radar is read too");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            sats.sats.remove(laser);
            sats.sats.remove(radar);
            sats.setDirty();
            delete(world);
            delete(backup);
        }
        helper.succeed();
    }

    // 128A's own key spelling
    private static void satellites128A(GameTestHelper helper) {
        Path world = null, backup = null;
        int laser = 734221;
        SatelliteSavedData sats = SatelliteSavedData.get(helper.getLevel().getServer().overworld());
        try {
            NeoFixtures f = new NeoFixtures("128A");
            world = f.world;
            f.write();
            CompoundTag content = data("satCount", 1, "sat_id_0", 0, "sat_data_0", data("LastOP", 1765300000000L), "sat_freq_0", laser);
            Files.createDirectories(world.resolve("data"));
            CompoundTag file = new CompoundTag();
            file.put("data", content);
            AtomicNbt.writeCompressed(file, world.resolve("data/satellites.dat"));
            finish(PortImport.start(NeoSource.SOURCE, world, helper.getLevel().getServer(), GONE), helper.getLevel().getServer());
            backup = world.resolveSibling(Files.readString(world.resolve(NAMES.backupRecord())).trim());
            helper.assertTrue(sats.sats.get(laser) instanceof SatelliteDeathRay, "a 128A laser converts: " + sats.sats.get(laser));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            sats.sats.remove(laser);
            sats.setDirty();
            delete(world);
            delete(backup);
        }
        helper.succeed();
    }

    private static void delete(Path folder) {
        if (folder == null || !Files.exists(folder)) return;
        try (Stream<Path> walk = Files.walk(folder)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        } catch (IOException e) {
            // a temporary folder left behind is the operating system's to clear
        }
    }
}
