package com.hbm.gametest.portimport.neo;

import com.hbm.items.ISatChip;
import com.hbm.portimport.engine.ImportState;
import com.hbm.portimport.source.neo.NeoSource;
import com.hbm.portimport.toolkit.TableCtx;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import static com.hbm.gametest.portimport.neo.NeoFixtures.data;
import static com.hbm.gametest.portimport.neo.NeoFixtures.items;
import static com.hbm.gametest.portimport.neo.NeoFixtures.slot;
import static com.hbm.gametest.portimport.neo.NeoFixtures.stack;
import static com.hbm.gametest.portimport.neo.NeoFixtures.tank;

/** Exact values of single conversions: every block-entity mapper's keys, torch fills and tool presets. */
final class NeoValueTests {
    private NeoValueTests() {}

    private static TableCtx context(GameTestHelper helper, Path world) throws IOException {
        TableCtx ctx = NeoSource.SOURCE.context(world, helper.getLevel().getServer());
        NeoSource.SOURCE.prepare(ImportState.create(world, NeoSource.SOURCE.names(), "198A", 0, "test"), ctx);
        return ctx;
    }

    private static List<String> parked(TableCtx ctx, String where) {
        List<String> out = new ArrayList<>();
        for (Tag t : ctx.parking.records()) {
            CompoundTag r = (CompoundTag) t;
            if (r.getString("where").startsWith(where)) out.add(r.getString("kind") + " " + r.getString("where") + " " + r.get("nbt"));
        }
        return out;
    }

    /** A port block entity at the origin; nukes, mines and the volcano extend vanilla's block entity and save no muffler. */
    private static CompoundTag be(String type, Object... pairs) {
        CompoundTag be = NeoFixtures.be("hbmsntm:" + type, BlockPos.ZERO);
        if (type.startsWith("nuke_") && !type.equals("nuke_fstbmb") || type.equals("landmine") || type.equals("volcano_core")) {
            be.remove("muffled");
            be.remove("tilted");
        }
        be.merge(data(pairs));
        return be;
    }

    private static CompoundTag map(TableCtx ctx, String type, String target, CompoundTag be) {
        return ctx.tables.mappers.get("hbmsntm:" + type).map(be, target, ctx, "mapper " + type + "|");
    }

    private static void tankIs(GameTestHelper helper, CompoundTag out, String key, int fill, int max, String fluid) {
        helper.assertTrue(out.getInt(key) == fill && out.getInt(key + "_max") == max && fluid.equals(out.getString(key + "_type")),
                "tank " + key + " holds " + fill + "/" + max + " " + fluid + ": " + out);
    }

    static void mappers(GameTestHelper helper) {
        Path world = null;
        try {
            NeoFixtures f = new NeoFixtures("198A");
            world = f.world;
            TableCtx ctx = context(helper, world);
            List<String> stray = new ArrayList<>();

            CompoundTag assembly = be("assembly_machine", "power", 5000L, "maxPower", 100000L, "progress0", 0.5D, "recipe0", "ass.plateiron");
            assembly.put("Items", items(slot(stack("hbmsntm:ingot_steel", 4, -1, null), 4)));
            tank(assembly, "i", 1000, 24000, 21);
            tank(assembly, "o", 500, 24000, 29);
            CompoundTag a = map(ctx, "assembly_machine", "hbm:machine_assembly_machine", assembly);
            tankIs(helper, a, "i", 1000, 24000, "hbm:oil");
            tankIs(helper, a, "o", 500, 24000, "hbm:heavyoil");
            helper.assertTrue(a.getLong("power") == 5000L && a.getLong("maxPower") == 100000L && a.getDouble("progress0") == 0.5D
                    && "ass.plateiron".equals(a.getString("recipe0")) && a.getCompound("inventory").toString().contains("hbm:ingot_steel"),
                    "assembly machine: " + a);
            stray.addAll(parked(ctx, "mapper assembly_machine|"));
            CompoundTag unknown = map(ctx, "assembly_machine", "hbm:machine_assembly_machine", be("assembly_machine", "recipe0", "ass.nosuchrecipe"));
            helper.assertTrue(!unknown.contains("recipe0") && parked(ctx, "mapper assembly_machine| recipe0").size() == 1,
                    "a recipe Continuum lacks is parked: " + unknown);
            ctx.parking.records().clear();

            CompoundTag derrick = be("machine_oil_derrick", "power", 7000L, "indicator", 2);
            tank(derrick, "t0", 30000, 64000, 21);
            tank(derrick, "t1", 12000, 64000, 12);
            CompoundTag d = map(ctx, "machine_oil_derrick", "hbm:machine_well", derrick);
            tankIs(helper, d, "t0", 30000, 64000, "hbm:oil");
            tankIs(helper, d, "t1", 12000, 64000, "hbm:gas");
            helper.assertTrue(d.getLong("power") == 7000L, "derrick power: " + d);

            CompoundTag refinery = be("machine_refinery", "power", 9000L, "sulfur", 13, "hasExploded", true, "onFire", false, "isOn", true, "itemOutputTimer", 4);
            int[][] tanks = {{25, 64000}, {29, 24000}, {35, 24000}, {31, 24000}, {39, 24000}};
            String[] names = {"input", "heavy", "naphtha", "light", "petroleum"};
            String[] fluids = {"hbm:hotoil", "hbm:heavyoil", "hbm:naphtha", "hbm:lightoil", "hbm:petroleum"};
            for (int i = 0; i < 5; i++) tank(refinery, names[i], 1000 * (i + 1), tanks[i][1], tanks[i][0]);
            CompoundTag r = map(ctx, "machine_refinery", "hbm:machine_refinery", refinery);
            for (int i = 0; i < 5; i++) tankIs(helper, r, names[i], 1000 * (i + 1), tanks[i][1], fluids[i]);
            helper.assertTrue(r.getLong("power") == 9000L && r.getInt("sulfur") == 13 && r.getBoolean("exploded") && !r.getBoolean("onFire"), "refinery: " + r);

            CompoundTag solder = be("machine_soldering_station", "power", 300L, "maxPower", 2000L, "progress", 17, "processTime", 40,
                    "collisionPrevention", true, "display", stack("hbmsntm:ingot_steel", 1, -1, null));
            tank(solder, "t", 800, 8000, 16);
            CompoundTag s = map(ctx, "machine_soldering_station", "hbm:machine_soldering_station", solder);
            tankIs(helper, s, "tank", 800, 8000, "hbm:sulfuric_acid");
            helper.assertTrue(s.getLong("power") == 300L && s.getLong("maxPower") == 2000L && s.getInt("progress") == 17
                    && s.getInt("processTime") == 40 && s.getBoolean("collisionPrevention"), "soldering station: " + s);

            CompoundTag linker = be("machine_satlinker", "muffled", true);
            linker.put("Items", items(slot(stack("hbmsntm:satellite_laser", 1, -1, data("freq", 77)), 1)));
            CompoundTag l = map(ctx, "machine_satlinker", "hbm:machine_satlinker", linker);
            helper.assertTrue(l.getBoolean("muffled") && l.getCompound("inventory").toString().contains("hbm:satellite_death_ray"), "satlinker: " + l);

            CompoundTag socket = be("battery_socket", "RedLow", 1, "RedHigh", 2, "LastRedstone", 1, "Priority", 3);
            socket.put("Items", items(slot(stack("hbmsntm:battery_pack", 1, 1, data("Charge", 7L)), 0)));
            CompoundTag so = map(ctx, "battery_socket", "hbm:machine_battery_socket", socket);
            helper.assertTrue("HIGH".equals(so.getString("priority")) && so.getShort("redLow") == 1 && so.getShort("redHigh") == 2
                    && so.getByte("lastRedstone") == 1, "socket priority 3 is HIGH: " + so);

            CompoundTag redd = be("battery_redd", "Power", new byte[]{0x12, 0x34, 0x56, 0x78, (byte) 0x9A}, "Priority", 0);
            CompoundTag rd = map(ctx, "battery_redd", "hbm:machine_battery_redd", redd);
            helper.assertTrue("78187493530".equals(rd.getString("power")) && "LOWEST".equals(rd.getString("priority")), "REDD power: " + rd);

            CompoundTag pad = be("launch_pad", "Power", 4000L, "Delay", 20, "RedstonePower", 15, "PrevRedstonePower", 3,
                    "ActivatedBlocks", data("x0", 1, "y0", 2, "z0", 3, "x1", 4, "y1", 5, "z1", 6));
            tank(pad, "T0", 2000, 24000, 11);
            tank(pad, "T1", 3000, 24000, 15);
            CompoundTag p = map(ctx, "launch_pad", "hbm:launch_pad", pad);
            tankIs(helper, p, "t0", 2000, 24000, "hbm:kerosene");
            tankIs(helper, p, "t1", 3000, 24000, "hbm:peroxide");
            helper.assertTrue(Arrays.equals(p.getIntArray("activatedBlocks"), new int[]{1, 2, 3, 4, 5, 6}) && p.getInt("delay") == 20
                    && p.getLong("power") == 4000L && p.getInt("redstonePower") == 15 && p.getInt("prevRedstonePower") == 3, "launch pad: " + p);

            CompoundTag large = be("launch_pad_large", "Erected", true, "ReadyToLoad", false, "Lift", 0.5F, "Erector", 0.25F, "FormFactor", 3);
            CompoundTag lp = map(ctx, "launch_pad_large", "hbm:launch_pad_large", large);
            helper.assertTrue("STRONG".equals(lp.getString("formFactor")) && lp.getBoolean("erected") && !lp.getBoolean("readyToLoad")
                    && lp.getFloat("lift") == 0.5F && lp.getFloat("erector") == 0.25F, "large pad form factor 3 is STRONG: " + lp);

            CompoundTag launcher = be("soyuz_launcher", "power", 6000L, "maxPower", 1000000L, "mode", 1);
            tank(launcher, "fuel", 128000, 128000, 11);
            tank(launcher, "oxidizer", 64000, 128000, 15);
            CompoundTag sl = map(ctx, "soyuz_launcher", "hbm:soyuz_launcher", launcher);
            tankIs(helper, sl, "fuel", 128000, 128000, "hbm:kerosene");
            tankIs(helper, sl, "oxidizer", 64000, 128000, "hbm:peroxide");
            helper.assertTrue(sl.getLong("power") == 6000L && sl.get("mode") instanceof ByteTag mode && mode.getAsByte() == 1
                    && !sl.contains("maxPower"), "soyuz launcher: " + sl);

            CompoundTag radar = be("machine_radar", "power", 100L, "scanMissiles", true, "smartMode", false, "showMap", true,
                    "map", new byte[]{1, 2, 3, 4, 5});
            CompoundTag ra = map(ctx, "machine_radar", "hbm:machine_radar", radar);
            helper.assertTrue(Arrays.equals(ra.getIntArray("map"), new int[]{0x04030201, 5}) && ra.getBoolean("scanMissiles")
                    && !ra.getBoolean("smartMode") && ra.getBoolean("showMap"), "radar map packs little end first: " + Arrays.toString(ra.getIntArray("map")));

            CompoundTag tsar = be("nuke_tsar_bomba", "CustomName", "{\"text\":\"Big one\"}");
            tsar.put("Items", items(slot(stack("hbmsntm:ingot_uranium", 2, -1, null), 0)));
            CompoundTag ts = map(ctx, "nuke_tsar_bomba", "hbm:nuke_tsar", tsar);
            helper.assertTrue("Big one".equals(ts.getString("customName")) && ts.getCompound("inventory").toString().contains("hbm:ingot_uranium"), "tsar: " + ts);

            CompoundTag fst = map(ctx, "nuke_fstbmb", "hbm:nuke_fstbmb", be("nuke_fstbmb", "Started", true, "Timer", 345));
            helper.assertTrue(fst.getBoolean("started") && fst.getInt("timer") == 345, "fstbmb: " + fst);
            CompoundTag mine = map(ctx, "landmine", "hbm:landmine", be("landmine", "Primed", true, "Waiting", false));
            helper.assertTrue(mine.getBoolean("primed") && !mine.getBoolean("waiting"), "landmine: " + mine);
            CompoundTag volcano = map(ctx, "volcano_core", "hbm:volcano_core", be("volcano_core", "Timer", 9876));
            helper.assertTrue(volcano.getInt("timer") == 9876, "volcano: " + volcano);

            stray.addAll(parked(ctx, "mapper "));
            helper.assertTrue(stray.isEmpty(), "every mapper consumed every key: " + stray);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
        }
        helper.succeed();
    }

    static void soyuzPayload(GameTestHelper helper) {
        Path world = null;
        try {
            NeoFixtures f = new NeoFixtures("198A");
            world = f.world;
            TableCtx ctx = context(helper, world);
            CompoundTag satellite = soyuz(0, slot(stack("hbmsntm:satellite_laser", 1, -1, data("freq", 1234)), 0),
                    slot(stack("hbmsntm:ingot_steel", 2, -1, null), 3));
            helper.assertTrue(ctx.entity(satellite, "soyuz satellite"), "the rocket converts");
            ListTag items = satellite.getList("items", Tag.TAG_COMPOUND);
            ItemStack chip = items.isEmpty() ? ItemStack.EMPTY : ItemStack.parseOptional(ctx.registries, items.getCompound(0));
            helper.assertTrue(items.size() == 18 && "hbm:satellite_death_ray".equals(BuiltInRegistries.ITEM.getKey(chip.getItem()).toString()) && ISatChip.getFreqS(chip) == 1234
                    && !satellite.contains("Items"), "satellite mode carries its chip in slot 0: " + satellite);
            helper.assertTrue(parked(ctx, "soyuz satellite Items").size() == 1, "the rest of the payload is parked: " + parked(ctx, ""));

            CompoundTag cargo = soyuz(1, slot(stack("hbmsntm:ingot_steel", 2, -1, null), 0));
            helper.assertTrue(ctx.entity(cargo, "soyuz cargo"), "the cargo rocket converts");
            helper.assertTrue(!cargo.contains("items") && !cargo.contains("Items") && parked(ctx, "soyuz cargo Items").size() == 1,
                    "cargo the port never delivers is parked, not landed: " + cargo);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
        }
        helper.succeed();
    }

    private static CompoundTag soyuz(int mode, CompoundTag... payload) {
        CompoundTag rocket = data("id", "hbmsntm:soyuz", "Mode", mode, "TargetX", 100, "TargetZ", -50, "Skin", 0);
        rocket.put("Items", items(payload));
        return rocket;
    }

    static void contaminationIgnoreArmor(GameTestHelper helper) {
        Path world = null;
        try {
            NeoFixtures f = new NeoFixtures("198A");
            world = f.world;
            TableCtx ctx = context(helper, world);
            CompoundTag living = data("hfr_cont_count", 2, "cont_0", data("maxRad", 5.0F, "maxTime", 600, "time", 300),
                    "cont_1", data("maxRad", 2.0F, "maxTime", 200, "time", 100), "ignoreArmor", true);
            CompoundTag zombie = data("id", "minecraft:zombie");
            zombie.put("neoforge:attachments", data("hbmsntm:ntm_living_attachments", living));
            ctx.entity(zombie, "contamination");
            ListTag cont = zombie.getCompound("neoforge:attachments").getCompound("hbm:living_props").getList("cont", Tag.TAG_COMPOUND);
            helper.assertTrue(cont.size() == 2 && !cont.getCompound(0).getBoolean("ignoreArmor") && !cont.getCompound(1).getBoolean("ignoreArmor"),
                    "the port reads no effect's ignoreArmor back, so armor protects against both: " + cont);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
        }
        helper.succeed();
    }

    private static String component(CompoundTag stack, String key) {
        Tag value = stack.getCompound("components").get(key);
        return value == null ? null : value.toString();
    }

    static void torchesAndTools(GameTestHelper helper) {
        Path world = null;
        try {
            NeoFixtures f = new NeoFixtures("198A");
            world = f.world;
            TableCtx ctx = context(helper, world);
            // 128A numbers in a 198A world: 5 is superhot steam, 7 and 9 spent steam and helium-4 here
            CompoundTag unresolved = ctx.stack(stack("hbmsntm:blowtorch", 1, -1, data("5", 1000)), "torch unresolved");
            CompoundTag named = ctx.stack(stack("hbmsntm:blowtorch", 1, -1, data("GAS", 500)), "torch named");
            CompoundTag emptyData = stack("hbmsntm:blowtorch", 1, -1, null);
            CompoundTag components = new CompoundTag();
            components.put("minecraft:custom_data", new CompoundTag());
            emptyData.put("components", components);
            CompoundTag empty = ctx.stack(emptyData, "torch empty");
            CompoundTag fresh = ctx.stack(stack("hbmsntm:blowtorch", 1, -1, null), "torch fresh");
            CompoundTag acetylene = ctx.stack(stack("hbmsntm:acetylene_torch", 1, -1, data("7", 4000, "9", 9000)), "acetylene unresolved");
            CompoundTag mixed = ctx.stack(stack("hbmsntm:acetylene_torch", 1, -1, data("14", 300, "OXYGEN", 700)), "acetylene mixed");
            // 198A has no fluid 60: the number resolves to nothing
            CompoundTag unknown = ctx.stack(stack("hbmsntm:blowtorch", 1, -1, data("60", 1000)), "torch unknown");
            CompoundTag unknownAcetylene = ctx.stack(stack("hbmsntm:acetylene_torch", 1, -1, data("14", 300, "60", 700)), "acetylene unknown");
            helper.assertTrue("0".equals(component(unresolved, "hbm:fluid_amount")), "a torch whose key does not resolve is empty: " + unresolved);
            helper.assertTrue("500".equals(component(named, "hbm:fluid_amount")), "a name key is read: " + named);
            helper.assertTrue("0".equals(component(empty, "hbm:fluid_amount")), "empty custom data is an empty torch: " + empty);
            helper.assertTrue(component(fresh, "hbm:fluid_amount") == null, "a torch with no custom data stays full: " + fresh);
            helper.assertTrue("0".equals(component(acetylene, "hbm:torch_unsaturateds")) && "0".equals(component(acetylene, "hbm:torch_oxygen")),
                    "an acetylene torch with foreign keys is empty: " + acetylene);
            helper.assertTrue("300".equals(component(mixed, "hbm:torch_unsaturateds")) && "700".equals(component(mixed, "hbm:torch_oxygen")),
                    "number and name keys: " + mixed);
            helper.assertTrue(unknown != null && "0".equals(component(unknown, "hbm:fluid_amount")), "a number with no fluid is empty: " + unknown);
            helper.assertTrue(unknownAcetylene != null && "300".equals(component(unknownAcetylene, "hbm:torch_unsaturateds"))
                    && "0".equals(component(unknownAcetylene, "hbm:torch_oxygen")), "a number with no fluid beside a known one: " + unknownAcetylene);
            helper.assertTrue(parked(ctx, "torch unknown").size() == 1 && parked(ctx, "acetylene unknown").size() == 1,
                    "a number with no fluid stays in the leftovers: " + parked(ctx, ""));
            helper.assertTrue(parked(ctx, "torch unresolved").size() == 1 && parked(ctx, "acetylene unresolved").size() == 1,
                    "foreign keys stay in the leftovers: " + parked(ctx, ""));

            ListTag presets = new ListTag();
            presets.add(data("area", "", "areaLevel", 0, "harvest", "", "harvestLevel", 0));
            presets.add(data("area", "tool.ability.recursion", "areaLevel", 1, "harvest", "", "harvestLevel", 0));
            presets.add(data("area", "", "areaLevel", 0, "harvest", "tool.ability.silktouch", "harvestLevel", 0));
            presets.add(data("area", "tool.ability.hammer", "areaLevel", 2, "harvest", "tool.ability.luck", "harvestLevel", 1));
            CompoundTag config = data("ability", 3);
            config.put("abilityPresets", presets);
            CompoundTag pick = ctx.stack(stack("hbmsntm:schrabidium_pickaxe", 1, -1, config), "tool presets");
            CompoundTag tool = pick.getCompound("components").getCompound("hbm:tool_ability");
            helper.assertTrue("hbm:schrabidium_pickaxe".equals(pick.getString("id")) && tool.getInt("ability") == 3
                    && tool.getList("abilityPresets", Tag.TAG_COMPOUND).size() == 4
                    && "tool.ability.hammer".equals(tool.getList("abilityPresets", Tag.TAG_COMPOUND).getCompound(3).getString("area")),
                    "the pickaxe keeps its presets: " + pick);
            helper.assertTrue(parked(ctx, "tool presets").isEmpty(), "nothing of the presets is parked: " + parked(ctx, "tool presets"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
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
