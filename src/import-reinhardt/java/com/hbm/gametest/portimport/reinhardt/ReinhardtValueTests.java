package com.hbm.gametest.portimport.reinhardt;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.portimport.source.reinhardt.ReinhardtSource;
import com.hbm.saveddata.AnnihilatorSavedData;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.satellites.SatelliteDeathRay;
import com.hbm.saveddata.satellites.SatelliteHorizons;
import com.hbm.tileentity.machine.rbmk.BlockEntityRBMKBoiler;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

import static com.hbm.gametest.portimport.reinhardt.ReinhardtImportGameTests.cleanup;
import static com.hbm.gametest.portimport.reinhardt.ReinhardtImportGameTests.data;
import static com.hbm.gametest.portimport.reinhardt.ReinhardtImportGameTests.importAll;
import static com.hbm.gametest.portimport.reinhardt.ReinhardtImportGameTests.leftovers;
import static com.hbm.gametest.portimport.reinhardt.ReinhardtImportGameTests.load;
import static com.hbm.gametest.portimport.reinhardt.ReinhardtImportGameTests.parked;
import static com.hbm.gametest.portimport.reinhardt.ReinhardtImportGameTests.slot;
import static com.hbm.gametest.portimport.reinhardt.ReinhardtImportGameTests.summary;

/** Values a conversion must carry exactly: RBMK steam, state the port kept elsewhere, carried items, satellite state. */
final class ReinhardtValueTests {
    private static final String NS = PortWorld.NS;

    private ReinhardtValueTests() {}

    private static String prop(CompoundTag state, String key) {
        return state.getCompound("Properties").getString(key);
    }

    /** A steam channel's water and hot steam, in a split save and in R26112201's shared block entity. */
    static void rbmkSteam(GameTestHelper helper) {
        for (String version : List.of("1.0.0-R26120201", "1.0.0-R26112201")) {
            PortWorld world = null;
            try {
                world = new PortWorld(helper.absolutePos(new BlockPos(1, 1, 1))).version(version);
                BlockPos boiler = world.block(0, 0, NS + "rbmk_boiler", Map.of("facing", "north"));
                CompoundTag be = world.blockEntity(NS + (version.endsWith("R26112201") ? "rbmk_component" : "rbmk_boiler"), boiler);
                be.put("water", PortWorld.tank("water", 8000, 10000));
                be.put("steam", PortWorld.tank("hotsteam", 4000, 1000000));
                be.putInt("steamCompression", 1);
                importAll(helper, world);
                BlockEntity loaded = load(helper, world, boiler, world.blockEntities());
                helper.assertTrue(loaded instanceof BlockEntityRBMKBoiler, "a boiler column: " + loaded);
                BlockEntityRBMKBoiler column = (BlockEntityRBMKBoiler) loaded;
                helper.assertTrue(column.feed.getFill() == 8000 && column.steam.getTankType() == Fluids.HOTSTEAM && column.steam.getFill() == 4000,
                        version + " keeps 8000 water and 4000 hot steam: " + column.feed.getFill() + " " + column.steam.getTankType() + " "
                                + column.steam.getFill() + " " + summary(world));
                helper.assertTrue(!parked(leftovers(world), "tank", "water") && !parked(leftovers(world), "tank", "hotsteam"),
                        "neither tank is parked: " + summary(world));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            } finally {
                cleanup(world);
            }
        }
        helper.succeed();
    }

    /** Sides, curves, switches and kinds the port keeps under other names or in the block entity. */
    static void blockStates(GameTestHelper helper) {
        PortWorld world = null;
        try {
            world = new PortWorld(helper.absolutePos(new BlockPos(1, 1, 1)));
            BlockPos inserter = world.block(0, 0, NS + "crane_inserter", Map.of("facing", "north", "active", "false"));
            CompoundTag crane = world.blockEntity(NS + "crane_machine", inserter);
            crane.putInt("CraneInput", 4);
            crane.putInt("CraneOutput", 1);
            BlockPos grabber = world.block(1, 0, NS + "crane_grabber", Map.of("facing", "east", "active", "false"));
            BlockPos core = world.block(2, 0, NS + "pile_block", Map.of("kind", "core"));
            world.blockEntity(NS + "pile_mk2_core", core);
            BlockPos vent = world.block(3, 0, NS + "pile_vent", Map.of("facing", "west"));
            BlockPos belt = world.block(4, 0, NS + "conveyor", Map.of("facing", "north", "curve", "1"));
            BlockPos sw = world.block(5, 0, NS + "cable_switch", Map.of("powered", "true"));
            BlockPos hive = world.block(6, 0, NS + "glyphid_base", Map.of("variant", "2"));
            BlockPos light = world.block(7, 0, NS + "floodlight", Map.of("facing", "down", "flipped", "true"));
            BlockPos cabinet = world.block(8, 0, NS + "filing_cabinet", Map.of("facing", "south", "material", "1"));
            importAll(helper, world);

            CompoundTag a = world.stateAt(inserter);
            helper.assertTrue("west".equals(prop(a, "input")) && "up".equals(prop(a, "output")), "the crane's sides come from its block entity: " + a);
            CompoundTag b = world.stateAt(grabber);
            helper.assertTrue("east".equals(prop(b, "input")) && "west".equals(prop(b, "output")), "a crane without one faces as its block: " + b);
            helper.assertTrue("1".equals(prop(world.stateAt(core), "meta")) && world.blockEntities().get(core).getString("id").equals("hbm:pile_core"),
                    "the pile core is meta 1 with its core block entity: " + world.stateAt(core) + " " + world.blockEntities().get(core));
            CompoundTag v = world.stateAt(vent);
            helper.assertTrue("hbm:pile_device".equals(v.getString("Name")) && "6".equals(prop(v, "meta")), "a west vent is device meta 6: " + v);
            CompoundTag c = world.stateAt(belt);
            helper.assertTrue("south".equals(prop(c, "facing")) && "left".equals(prop(c, "bend")), "a belt runs the same way: " + c);
            helper.assertTrue("true".equals(prop(world.stateAt(sw), "on")), "a powered switch is on: " + world.stateAt(sw));
            helper.assertTrue("rad".equals(prop(world.stateAt(hive), "type")), "variant 2 is the radioactive hive: " + world.stateAt(hive));
            helper.assertTrue("true".equals(prop(world.stateAt(light), "flip")), "a flipped floodlight: " + world.stateAt(light));
            helper.assertTrue("steel".equals(prop(world.stateAt(cabinet), "type")), "material 1 is the steel cabinet: " + world.stateAt(cabinet));
            helper.assertTrue(!parked(leftovers(world), "block_entity_data", "CraneInput"), "the crane's sides are not parked: " + summary(world));
            helper.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            cleanup(world);
        }
    }

    /** State the port spells differently: pile shells and bred rods, concrete colours, taint, fallout shades and others. */
    static void renamedBlockStates(GameTestHelper helper) {
        PortWorld world = null;
        try {
            world = new PortWorld(helper.absolutePos(new BlockPos(1, 1, 1)));
            BlockPos fuel = world.block(0, 0, NS + "block_graphite_fuel", Map.of("axis", "y", "aluminium", "true", "active", "true"));
            BlockPos black = world.block(1, 0, NS + "concrete_colored", Map.of("meta", "15"));
            BlockPos silver = world.block(2, 0, NS + "concrete_colored", Map.of("meta", "8"));
            BlockPos hazard = world.block(3, 0, NS + "concrete_colored_ext", Map.of("meta", "5"));
            BlockPos bronze = world.block(4, 0, NS + "concrete_colored_ext", Map.of("meta", "11"));
            BlockPos taint = world.block(5, 0, NS + "taint", Map.of("age", "9"));
            BlockPos slaked = world.block(6, 0, NS + "sellafield_slaked", Map.of("fallout_level", "7"));
            BlockPos digamma = world.block(7, 0, NS + "digamma_matter", Map.of("age", "3"));
            BlockPos debris = world.block(8, 0, NS + "pribris_radiating", Map.of("age", "5"));
            BlockPos stone = world.block(0, 1, NS + "stone_biome", Map.of("variant", "0", "exposed", "false"));
            BlockPos scaffold = world.block(1, 1, NS + "wood_structure", Map.of("type", "scaffold", "above", "true", "north", "false",
                    "east", "false", "south", "false", "west", "false"));
            BlockPos vending = world.block(3, 1, NS + "vending_machine", Map.of("facing", "north", "variant", "1"));
            importAll(helper, world);

            CompoundTag f = world.stateAt(fuel);
            helper.assertTrue("true".equals(prop(f, "aluminum")) && "true".equals(prop(f, "out")) && "y".equals(prop(f, "axis")),
                    "a shelled channel keeps its shell and its bred rod: " + f);
            helper.assertTrue("black".equals(prop(world.stateAt(black), "color")) && "light_gray".equals(prop(world.stateAt(silver), "color")),
                    "concrete keeps its colour: " + world.stateAt(black) + " " + world.stateAt(silver));
            helper.assertTrue("hazard".equals(prop(world.stateAt(hazard), "type")) && "bronze".equals(prop(world.stateAt(bronze), "type")),
                    "extended concrete keeps its type, meta past 7 is the bronze the port draws: " + world.stateAt(hazard) + " " + world.stateAt(bronze));
            helper.assertTrue("9".equals(prop(world.stateAt(taint), "taintage")), "taint keeps its age: " + world.stateAt(taint));
            helper.assertTrue("7".equals(prop(world.stateAt(slaked), "shade")), "slaked sellafite keeps its shade: " + world.stateAt(slaked));
            helper.assertTrue("3".equals(prop(world.stateAt(digamma), "meta")), "digamma matter keeps its generation: " + world.stateAt(digamma));
            helper.assertTrue("5".equals(prop(world.stateAt(debris), "burn")), "radiating debris keeps its burn: " + world.stateAt(debris));
            helper.assertTrue("true".equals(prop(world.stateAt(stone), "covered")), "a stone under its own kind is covered: " + world.stateAt(stone));
            helper.assertTrue("true".equals(prop(world.stateAt(scaffold), "up")), "a scaffold joined above: " + world.stateAt(scaffold));
            helper.assertTrue("true".equals(prop(world.stateAt(vending), "snacks")), "variant 1 is the snack machine: " + world.stateAt(vending));
            helper.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            cleanup(world);
        }
    }

    /** A loot pile keeps the items lying on it, each where it lay. */
    static void lootPileItems(GameTestHelper helper) {
        PortWorld world = null;
        try {
            world = new PortWorld(helper.absolutePos(new BlockPos(1, 1, 1)));
            BlockPos pile = world.block(0, 0, NS + "deco_loot", Map.of());
            ListTag items = new ListTag();
            CompoundTag entry = new CompoundTag();
            entry.put("stack", PortWorld.stack(NS + "ingot_steel", 3, null));
            entry.putDouble("x", 0.3D);
            entry.putDouble("y", 0D);
            entry.putDouble("z", 0.6D);
            items.add(entry);
            CompoundTag unknown = new CompoundTag();
            unknown.put("stack", PortWorld.stack(NS + "block_advanced_alloy", 1, null));
            unknown.putDouble("x", 0.5D);
            unknown.putDouble("y", 0D);
            unknown.putDouble("z", 0.5D);
            items.add(unknown);
            world.blockEntity(NS + "deco_loot", pile).put("items", items);
            importAll(helper, world);

            ListTag out = world.blockEntities().get(pile).getList("items", Tag.TAG_COMPOUND);
            helper.assertTrue(out.size() == 1 && out.getCompound(0).toString().contains("hbm:ingot_steel") && out.getCompound(0).getDouble("z") == 0.6D,
                    "the steel lies where it lay: " + out + " " + summary(world));
            helper.assertTrue(parked(leftovers(world), "stack", NS + "block_advanced_alloy"), "an item with no counterpart is parked: " + summary(world));
            helper.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            cleanup(world);
        }
    }

    /** A barrel item broken in output mode, a locked crate item, and port stacks deep inside another mod's block entity. */
    static void carriedItems(GameTestHelper helper) {
        PortWorld world = null;
        try {
            world = new PortWorld(helper.absolutePos(new BlockPos(1, 1, 1)));
            BlockPos chest = world.block(0, 0, "minecraft:chest", Map.of("facing", "north"));
            ListTag items = new ListTag();
            CompoundTag held = new CompoundTag();
            held.put("Tank", PortWorld.tank("oil", 8000, 16000));
            held.putByte("Mode", (byte) 1);
            CompoundTag barrel = new CompoundTag();
            barrel.put("fluid_tank_data", held);
            items.add(slot(0, PortWorld.stack(NS + "barrel_steel", 1, barrel, -1)));
            CompoundTag lock = new CompoundTag();
            lock.put("slot0", PortWorld.stack(NS + "ingot_steel", 5, null));
            lock.putInt("lock", 12345);
            lock.putBoolean("isLocked", true);
            lock.putDouble("lockMod", 0.1D);
            lock.putBoolean("cheesable", true);
            CompoundTag crate = new CompoundTag();
            crate.put("crate_data", lock);
            items.add(slot(1, PortWorld.stack(NS + "crate_steel", 1, crate, -1)));
            world.blockEntity("minecraft:chest", chest).put("Items", items);
            BlockPos vault = world.block(1, 0, "minecraft:stone", Map.of());
            CompoundTag foreign = world.blockEntity("create:item_vault", vault);
            ListTag stored = new ListTag();
            stored.add(slot(0, PortWorld.stack(NS + "ammo_standard", 64, data("variant", "bmg50_ap"), -1)));
            CompoundTag inventory = new CompoundTag();
            inventory.put("Items", stored);
            foreign.put("Inventory", inventory);
            importAll(helper, world);

            Map<BlockPos, CompoundTag> bes = world.blockEntities();
            ListTag converted = bes.get(chest).getList("Items", Tag.TAG_COMPOUND);
            CompoundTag barrelOut = converted.getCompound(0), crateOut = converted.getCompound(1);
            helper.assertTrue(barrelOut.toString().contains("hbm:oil") && barrelOut.toString().contains("8000") && barrelOut.toString().contains("mode:1s"),
                    "the barrel item keeps its oil and output mode: " + barrelOut + " " + summary(world));
            helper.assertTrue(crateOut.toString().contains("lock:12345") && crateOut.toString().contains("hbm:ingot_steel"),
                    "the crate item keeps its lock and contents: " + crateOut + " " + summary(world));
            List<CompoundTag> left = leftovers(world);
            helper.assertTrue(!parked(left, "stack_data", "fluid_tank_data") && !parked(left, "stack_data", "crate_data"),
                    "nothing of either item is parked: " + summary(world));
            CompoundTag ammo = bes.get(vault).getCompound("Inventory").getList("Items", Tag.TAG_COMPOUND).getCompound(0);
            helper.assertTrue("hbm:ammo_standard_bmg50_ap".equals(ammo.getString("id")) && ammo.getInt("count") == 64,
                    "a port stack nested in another mod's block entity converts: " + bes.get(vault));
            helper.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            cleanup(world);
        }
    }

    /** A variant item counted under both of the port's keys, a fired Horizons and a laser's cooldown. */
    static void satellitesAndAnnihilator(GameTestHelper helper) {
        PortWorld world = null;
        ServerLevel level = helper.getLevel();
        int horizons = 987_661, laser = 987_662;
        try {
            world = new PortWorld(helper.absolutePos(new BlockPos(1, 1, 1)));
            world.block(0, 0, NS + "block_steel", Map.of());
            ListTag sats = new ListTag();
            CompoundTag fired = data("kind", "horizons");
            fired.putInt("frequency", horizons);
            fired.putBoolean("used", true);
            fired.putLong("lastOperation", 500L);
            sats.add(fired);
            CompoundTag ray = data("kind", "laser");
            ray.putInt("frequency", laser);
            ray.putLong("lastOperation", 777L);
            sats.add(ray);
            world.data("", "reinhardtshbm_satellites").put("satellites", sats);
            ListTag entries = new ListTag();
            CompoundTag all = data("key", "item:" + NS + "ammo_standard");
            all.put("amount", new ByteArrayTag(BigInteger.valueOf(200).toByteArray()));
            entries.add(all);
            CompoundTag fmj = data("key", "variant:" + NS + "ammo_standard#bmg50_fmj");
            fmj.put("amount", new ByteArrayTag(BigInteger.valueOf(200).toByteArray()));
            entries.add(fmj);
            CompoundTag pool = data("name", "reinhardt_variants");
            pool.put("entries", entries);
            ListTag pools = new ListTag();
            pools.add(pool);
            world.data("", "reinhardtshbm_annihilator").put("pools", pools);
            importAll(helper, world);

            helper.assertTrue(SatelliteSavedData.get(level).getSatFromFreq(horizons) instanceof SatelliteHorizons h && h.used, "a fired Horizons stays spent");
            helper.assertTrue(SatelliteSavedData.get(level).getSatFromFreq(laser) instanceof SatelliteDeathRay r && r.lastShot == 777L, "the laser keeps its cooldown");
            Map<Object, BigInteger> counts = AnnihilatorSavedData.getData(level).grabPool("reinhardt_variants").items;
            helper.assertTrue(BigInteger.valueOf(200).equals(counts.get(BuiltInRegistries.ITEM.get(ResourceLocation.parse("hbm:ammo_standard_bmg50_fmj")))),
                    "the FMJ counter holds its own 200: " + counts);
            helper.assertTrue(!counts.containsKey(BuiltInRegistries.ITEM.get(ResourceLocation.parse("hbm:ammo_standard_bmg50_sp"))),
                    "the all-variants key lends nothing to the default variant: " + counts);
            helper.assertTrue(parked(leftovers(world), "annihilator", "item:" + NS + "ammo_standard"), "the all-variants key is parked: " + summary(world));
            // Horizons' firing time has no place in Continuum's Horizons (1.7 saves only the flag)
            helper.assertTrue(leftovers(world).stream().noneMatch(r -> r.getString("kind").equals("satellite_state")
                    && (r.getCompound("nbt").contains("used") || r.getCompound("nbt").contains("lastOperation") && r.getString("id").equals("laser"))),
                    "the flag and the laser's cooldown are not parked: " + summary(world));
            helper.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            SatelliteSavedData.get(level).sats.remove(horizons);
            SatelliteSavedData.get(level).sats.remove(laser);
            AnnihilatorSavedData.getData(level).pools.remove("reinhardt_variants");
            cleanup(world);
        }
    }

    /** Without NTM: Space a body's saved data stays unconverted for later, so the import does not wait on its level. */
    static void bodyDataWithout(GameTestHelper helper) {
        PortWorld world = null;
        String before = System.getProperty("hbm.portimport.without");
        try {
            if (ReinhardtImportGameTests.withSpace()) {
                helper.succeed();
                return;
            }
            System.setProperty("hbm.portimport.without", "ntmspace");
            world = new PortWorld(helper.absolutePos(new BlockPos(1, 1, 1)));
            world.block(0, 0, NS + "block_steel", Map.of());
            ListTag chunks = new ListTag();
            CompoundTag chunk = new CompoundTag();
            chunk.putLong("chunk", 0L);
            chunk.putDouble("radiation", 250D);
            chunks.add(chunk);
            world.data("dimensions/reinhardtshbm/mun", "reinhardtshbm_radiation").put("chunks", chunks);
            importAll(helper, world);
            ReinhardtSource source = ReinhardtImportGameTests.source();
            JsonObject state = JsonParser.parseString(Files.readString(world.dir.resolve(source.names().stateFile()))).getAsJsonObject();
            helper.assertTrue("done".equals(state.get("status").getAsString()), "nothing waits for a level that never exists: " + state);
            helper.assertTrue(leftovers(world).stream().noneMatch(r -> r.getString("where").startsWith("reinhardtshbm:mun")),
                    "the body's file is left for NTM: Space: " + summary(world));
            helper.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            if (before == null) System.clearProperty("hbm.portimport.without");
            else System.setProperty("hbm.portimport.without", before);
            cleanup(world);
        }
    }
}
