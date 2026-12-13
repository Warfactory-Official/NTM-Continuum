package com.hbm.gametest.portimport;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hbm.Constants;
import com.hbm.portimport.Env;
import com.hbm.portimport.Names;
import com.hbm.portimport.PortImport;
import com.hbm.portimport.Source;
import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.engine.Ctx;
import com.hbm.portimport.engine.ImportState;
import com.hbm.portimport.engine.PackedSection;
import com.hbm.portimport.engine.RegionIo;
import com.hbm.portimport.toolkit.BlockTable;
import com.hbm.portimport.toolkit.FluidTable;
import com.hbm.portimport.toolkit.ItemTable;
import com.hbm.portimport.toolkit.MachineData;
import com.hbm.portimport.toolkit.PortDetection;
import com.hbm.portimport.toolkit.PortStack;
import com.hbm.portimport.toolkit.PortStacks;
import com.hbm.portimport.toolkit.Slots;
import com.hbm.portimport.toolkit.TableChunks;
import com.hbm.portimport.toolkit.TableCtx;
import dev.golem.core.gametest.GameTests;
import java.io.DataOutputStream;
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
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFile;

/**
 * The engine on a made-up port ({@link ProbeSource}): a world folder in the probe's shape (level.dat mod list, region and
 * entity chunks, a block entity, a player file, saved data, advancements and stats) converted end to end, on every node
 * that carries the engine.
 */
public final class PortImportGameTests {
    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    private static final String PLAYER = "00000000-0000-0000-0000-00000000c0de";
    private static final Env GONE = new Env(id -> false, Map.of(), "test");

    static {
        TESTS.function("portimport_probe_end_to_end", 20, 16, () -> PortImportGameTests::endToEnd);
        TESTS.function("portimport_probe_left_alone_while_loaded", 20, () -> PortImportGameTests::leftAloneWhileLoaded);
        TESTS.function("portimport_toolkit", 20, () -> PortImportGameTests::toolkit);
        TESTS.function("portimport_de_names", 20, () -> PortImportGameTests::deNames);
        TESTS.function("portimport_world_detection_wins_over_skip_note", 20, () -> PortImportGameTests::detectionWinsOverNote);
        TESTS.function("portimport_warns_when_the_port_reopened_a_converted_world", 20, () -> PortImportGameTests::portReopened);
    }

    private PortImportGameTests() {}

    /** The probe's world: its blocks around {@code at}, which lies in the test's own plot, so live work stays there. */
    private static Path probeWorld(BlockPos at) throws IOException {
        Path world = Files.createTempDirectory("hbm-portimport");
        CompoundTag level = new CompoundTag();
        CompoundTag data = new CompoundTag();
        data.putInt("SpawnX", at.getX());
        data.putInt("SpawnZ", at.getZ());
        level.put("Data", data);
        CompoundTag fml = new CompoundTag();
        ListTag mods = new ListTag();
        mods.add(mod("minecraft", "1.20.1"));
        mods.add(mod("portprobe", "1.0"));
        fml.put("LoadingModList", mods);
        level.put("fml", fml);
        AtomicNbt.writeCompressed(level, world.resolve("level.dat"));

        ChunkPos chunk = new ChunkPos(at);
        writeChunk(world.resolve("region"), chunk, terrain(at));
        CompoundTag entities = new CompoundTag();
        entities.put("Position", new IntArrayTag(new int[]{chunk.x, chunk.z}));
        ListTag list = new ListTag();
        list.add(entity("portprobe:drone", null));
        list.add(entity("portprobe:ghost", null));
        list.add(entity("minecraft:item", stack1201("portprobe:secret", 1, null)));
        entities.put("Entities", list);
        writeChunk(world.resolve("entities"), chunk, entities);

        CompoundTag player = new CompoundTag();
        ListTag inventory = new ListTag();
        CompoundTag held = stack1201("portprobe:steel_ingot", 5, null);
        held.putByte("Slot", (byte) 0);
        inventory.add(held);
        player.put("Inventory", inventory);
        CompoundTag attachments = new CompoundTag();
        attachments.putFloat("portprobe:radiation", 12.5F);
        attachments.putInt("other:kept", 1);
        player.put("ForgeCaps", attachments);
        Files.createDirectories(world.resolve("playerdata"));
        AtomicNbt.writeCompressed(player, world.resolve("playerdata/" + PLAYER + ".dat"));

        CompoundTag power = new CompoundTag();
        CompoundTag inner = new CompoundTag();
        inner.put("nodes", new LongArrayTag(new long[]{1L, 2L, 3L}));
        power.put("data", inner);
        Files.createDirectories(world.resolve("data"));
        AtomicNbt.writeCompressed(power, world.resolve("data/portprobe_power.dat"));
        AtomicNbt.writeCompressed(power, world.resolve("data/portprobe_unknown.dat"));

        Files.createDirectories(world.resolve("advancements"));
        Files.writeString(world.resolve("advancements/" + PLAYER + ".json"),
                "{\"portprobe:root\":{\"criteria\":{\"tick\":\"then\"},\"done\":true},\"DataVersion\":3465}");
        Files.createDirectories(world.resolve("stats"));
        Files.writeString(world.resolve("stats/" + PLAYER + ".json"),
                "{\"stats\":{\"minecraft:mined\":{\"portprobe:steel_block\":4,\"minecraft:stone\":2},"
                        + "\"minecraft:used\":{\"portprobe:steel_ingot\":2,\"portprobe:secret\":1}},\"DataVersion\":3465}");
        return world;
    }

    private static CompoundTag mod(String id, String version) {
        CompoundTag mod = new CompoundTag();
        mod.putString("ModId", id);
        mod.putString("ModVersion", version);
        return mod;
    }

    /**
     * One section holding every kind of row: at {@code at} a steel block, then east a lit lamp, a chest with port
     * stacks in both eras' shapes, a press core and a cell, a refunded block and a parked one with a block entity.
     */
    private static CompoundTag terrain(BlockPos at) {
        ChunkPos chunk = new ChunkPos(at);
        CompoundTag root = new CompoundTag();
        root.putInt("xPos", chunk.x);
        root.putInt("zPos", chunk.z);
        root.putString("Status", "minecraft:full");
        CompoundTag states = new CompoundTag();
        ListTag palette = new ListTag();
        palette.add(state("minecraft:air", Map.of()));
        palette.add(state("portprobe:steel_block", Map.of()));
        palette.add(state("portprobe:lamp", Map.of("lit", "true")));
        palette.add(state("portprobe:chest", Map.of("facing", "east")));
        palette.add(state("portprobe:press", Map.of("type", "core", "facing", "south")));
        palette.add(state("portprobe:press", Map.of("type", "dummy", "facing", "south")));
        palette.add(state("portprobe:mystery", Map.of()));
        palette.add(state("portprobe:relic", Map.of()));
        states.put("palette", palette);
        PackedSection packed = new PackedSection(states);
        for (int i = 1; i < palette.size(); i++) packed.index[PackedSection.indexOf(at.getX() + i - 1, at.getY(), at.getZ())] = i;
        packed.store(states);
        CompoundTag section = new CompoundTag();
        section.putByte("Y", (byte) (at.getY() >> 4));
        section.put("block_states", states);
        CompoundTag biomes = new CompoundTag();
        ListTag biomePalette = new ListTag();
        biomePalette.add(StringTag.valueOf("portprobe:ash"));
        biomes.put("palette", biomePalette);
        section.put("biomes", biomes);
        ListTag sections = new ListTag();
        sections.add(section);
        root.put("sections", sections);

        ListTag bes = new ListTag();
        CompoundTag chest = be("portprobe:chest", at.east(2));
        ListTag items = new ListTag();
        CompoundTag old = stack1201("portprobe:steel_ingot", 3, null);
        old.putByte("Slot", (byte) 0);
        items.add(old);
        CompoundTag oilTag = new CompoundTag();
        oilTag.putString("fluid", "oil");
        CompoundTag oldCanister = stack1201("portprobe:canister", 1, oilTag);
        oldCanister.putByte("Slot", (byte) 1);
        items.add(oldCanister);
        CompoundTag components = new CompoundTag();
        components.putString("portprobe:fluid", "oil");
        CompoundTag newCanister = stack1211("portprobe:canister", 2, components);
        newCanister.putByte("Slot", (byte) 2);
        items.add(newCanister);
        CompoundTag secret = stack1211("portprobe:secret", 1, null);
        secret.putByte("Slot", (byte) 3);
        items.add(secret);
        chest.put("Items", items);
        bes.add(chest);
        CompoundTag relic = be("portprobe:relic_core", at.east(6));
        relic.putInt("charge", 77);
        bes.add(relic);
        root.put("block_entities", bes);
        return root;
    }

    private static CompoundTag state(String name, Map<String, String> properties) {
        CompoundTag entry = new CompoundTag();
        entry.putString("Name", name);
        if (properties.isEmpty()) return entry;
        CompoundTag props = new CompoundTag();
        properties.forEach(props::putString);
        entry.put("Properties", props);
        return entry;
    }

    private static CompoundTag be(String id, BlockPos pos) {
        CompoundTag be = new CompoundTag();
        be.putString("id", id);
        be.putInt("x", pos.getX());
        be.putInt("y", pos.getY());
        be.putInt("z", pos.getZ());
        return be;
    }

    private static CompoundTag stack1201(String id, int count, CompoundTag tag) {
        CompoundTag stack = new CompoundTag();
        stack.putString("id", id);
        stack.putByte("Count", (byte) count);
        if (tag != null) stack.put("tag", tag);
        return stack;
    }

    private static CompoundTag stack1211(String id, int count, CompoundTag components) {
        CompoundTag stack = new CompoundTag();
        stack.putString("id", id);
        stack.putInt("count", count);
        if (components != null) stack.put("components", components);
        return stack;
    }

    private static CompoundTag entity(String id, CompoundTag item) {
        CompoundTag entity = new CompoundTag();
        entity.putString("id", id);
        if (item != null) entity.put("Item", item);
        return entity;
    }

    private static void writeChunk(Path folder, ChunkPos pos, CompoundTag chunk) throws IOException {
        Files.createDirectories(folder);
        try (RegionFile region = RegionIo.open(folder.resolve("r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca"));
             DataOutputStream out = region.getChunkDataOutputStream(pos)) {
            NbtIo.write(chunk, out);
        }
    }

    private static CompoundTag readChunk(Path folder, ChunkPos pos) throws IOException {
        try (RegionFile region = RegionIo.open(folder.resolve("r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca"))) {
            return RegionIo.read(region, pos);
        }
    }

    private static int count(CompoundTag stack) {
        return stack.contains("Count") ? stack.getByte("Count") : stack.getInt("count");
    }

    private static PortImport.Run<TableCtx> finish(PortImport.Run<TableCtx> run, MinecraftServer server) throws IOException {
        while (!run.advance(server, Long.MAX_VALUE)) {
            // one record at least per slice; the deadline never stops a slice early here
        }
        return run;
    }

    private static void endToEnd(GameTestHelper helper) {
        // the probe's seven blocks run east from here and must share one chunk, whatever x the plot lands on
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        if ((at.getX() & 15) > 9) at = at.east(16 - (at.getX() & 15));
        MinecraftServer server = helper.getLevel().getServer();
        Path world = null;
        Path backup = null;
        try {
            world = probeWorld(at);
            Names names = ProbeSource.SOURCE.names();
            PortImport.Run<TableCtx> run = PortImport.start(ProbeSource.SOURCE, world, server, GONE);
            helper.assertTrue(run != null, "a world naming portprobe, which is not loaded, is converted");
            finish(run, server);

            ImportState state = ImportState.read(world, names);
            helper.assertTrue(state != null && "done".equals(state.status()) && "1.0".equals(state.sourceVersion()),
                    "the state file is done and names the port's version: " + (state == null ? null : state.status()));
            Path record = world.resolve(names.backupRecord());
            helper.assertTrue(Files.isRegularFile(record), "the backup is recorded");
            backup = world.resolveSibling(Files.readString(record).trim());
            helper.assertTrue(Files.isRegularFile(backup.resolve("level.dat")) && !Files.exists(backup.resolve(names.stateFile())),
                    "the backup holds the world without the importer's own files");

            ChunkPos pos = new ChunkPos(at);
            CompoundTag chunk = readChunk(world.resolve("region"), pos);
            Map<BlockPos, CompoundTag> states = states(chunk);
            expect(helper, states, at, "hbm:block_steel");
            expect(helper, states, at.east(), "minecraft:redstone_lamp");
            helper.assertTrue("true".equals(states.get(at.east()).getCompound("Properties").getString("lit")), "the lamp keeps lit=true");
            expect(helper, states, at.east(2), "minecraft:chest");
            CompoundTag chestProps = states.get(at.east(2)).getCompound("Properties");
            helper.assertTrue("east".equals(chestProps.getString("facing")) && !chestProps.contains("waterlogged"),
                    "a copied value is kept, a value the block does not take falls back: " + chestProps);
            expect(helper, states, at.east(3), "hbm:machine_press");
            expect(helper, states, at.east(4), "minecraft:air");
            expect(helper, states, at.east(5), "minecraft:chest");
            expect(helper, states, at.east(6), "minecraft:air");
            helper.assertTrue(!chunk.toString().contains("portprobe:"), "nothing of the port's is left in the chunk: " + chunk);
            String biome = chunk.getList("sections", Tag.TAG_COMPOUND).getCompound(0).getCompound("biomes").getList("palette", Tag.TAG_STRING).getString(0);
            helper.assertTrue("minecraft:desert".equals(biome), "biomes are renamed: " + biome);

            Map<BlockPos, CompoundTag> bes = new HashMap<>();
            for (Tag t : chunk.getList("block_entities", Tag.TAG_COMPOUND)) {
                CompoundTag be = (CompoundTag) t;
                bes.put(new BlockPos(be.getInt("x"), be.getInt("y"), be.getInt("z")), be);
            }
            CompoundTag chest = bes.get(at.east(2));
            helper.assertTrue(chest != null && "minecraft:chest".equals(chest.getString("id")), "the port's chest is a chest: " + chest);
            ListTag items = chest.getList("Items", Tag.TAG_COMPOUND);
            Map<Integer, CompoundTag> bySlot = new HashMap<>();
            for (Tag t : items) bySlot.put((int) ((CompoundTag) t).getByte("Slot"), (CompoundTag) t);
            helper.assertTrue(bySlot.size() == 3 && "hbm:ingot_steel".equals(bySlot.get(0).getString("id")) && count(bySlot.get(0)) == 3,
                    "a plain stack converts with its count and slot: " + items);
            helper.assertTrue("hbm:ingot_lead".equals(bySlot.get(1).getString("id")) && "hbm:ingot_lead".equals(bySlot.get(2).getString("id"))
                    && count(bySlot.get(2)) == 2, "a data row matches 1.20.1 tags and 1.21.1 components alike: " + items);
            CompoundTag refund = bes.get(at.east(5));
            helper.assertTrue(refund != null && refund.getList("Items", Tag.TAG_COMPOUND).getCompound(0).getString("id").equals("hbm:ingot_steel"),
                    "the refunded block's item is in a chest in its place: " + refund);
            helper.assertTrue(!bes.containsKey(at.east(6)), "the parked block's block entity left the chunk");

            CompoundTag entities = readChunk(world.resolve("entities"), pos);
            ListTag list = entities.getList("Entities", Tag.TAG_COMPOUND);
            helper.assertTrue(list.size() == 2 && "minecraft:pig".equals(list.getCompound(0).getString("id"))
                    && !list.getCompound(1).contains("Item") && entities.getBoolean(names.converted()),
                    "entities are renamed, parked, and their stacks converted: " + entities);

            CompoundTag player = AtomicNbt.readCompressed(world.resolve("playerdata/" + PLAYER + ".dat"));
            CompoundTag slot = player.getList("Inventory", Tag.TAG_COMPOUND).getCompound(0);
            helper.assertTrue("hbm:ingot_steel".equals(slot.getString("id")) && count(slot) == 5 && player.getBoolean(names.converted()),
                    "the player's stacks are converted and the file marked: " + player);
            CompoundTag caps = player.getCompound("ForgeCaps");
            helper.assertTrue(!caps.contains("portprobe:radiation") && caps.contains("other:kept"), "the port's loader data is taken out: " + caps);

            JsonObject stats = JsonParser.parseString(Files.readString(world.resolve("stats/" + PLAYER + ".json"))).getAsJsonObject().getAsJsonObject("stats");
            helper.assertTrue(stats.getAsJsonObject("minecraft:mined").get("hbm:block_steel").getAsInt() == 4
                    && stats.getAsJsonObject("minecraft:used").get("hbm:ingot_steel").getAsInt() == 2
                    && !stats.getAsJsonObject("minecraft:used").has("portprobe:secret"), "stats follow the renames: " + stats);
            JsonObject advancements = JsonParser.parseString(Files.readString(world.resolve("advancements/" + PLAYER + ".json"))).getAsJsonObject();
            helper.assertTrue(!advancements.has("portprobe:root"), "an advancement with no home leaves the file: " + advancements);

            Map<String, Integer> parked = new HashMap<>();
            CompoundTag leftovers = AtomicNbt.readCompressed(world.resolve(names.leftovers()));
            for (Tag t : leftovers.getList("records", Tag.TAG_COMPOUND)) parked.merge(((CompoundTag) t).getString("kind"), 1, Integer::sum);
            helper.assertTrue(parked.getOrDefault("block", 0) == 1 && parked.getOrDefault("stack", 0) == 2 && parked.getOrDefault("entity", 0) == 1
                    && parked.getOrDefault("saved_data", 0) == 2 && parked.getOrDefault("player_data", 0) == 1
                    && parked.getOrDefault("advancement", 0) == 1 && parked.getOrDefault("stat", 0) == 1,
                    "everything not converted is in the leftovers: " + parked);
            helper.assertTrue(Files.readString(world.resolve(names.report())).contains("multiblocks rebuilt 1"),
                    "the press core was recorded and rebuilt in the live phase");

            // a rerun changes nothing: the state stops it, and the converter itself finds nothing to do
            byte[] region = Files.readAllBytes(world.resolve("region/r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca"));
            helper.assertTrue(PortImport.start(ProbeSource.SOURCE, world, server, GONE) == null, "a done world is left alone");
            helper.assertTrue(Arrays.equals(region, Files.readAllBytes(world.resolve("region/r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca"))),
                    "the rerun wrote nothing");
            TableCtx again = ProbeSource.SOURCE.context(world, server);
            helper.assertTrue(new TableChunks<TableCtx>().convert(again, "minecraft:overworld", chunk) == null,
                    "a converted chunk converts to nothing more");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
            delete(backup);
        }
        helper.succeed();
    }

    /**
     * A skipped start's note never overrides what the world holds now: level.dat's version wins over a stale note, the
     * note fills in a version level.dat lost, and a later skipped start refreshes it.
     */
    private static void detectionWinsOverNote(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        MinecraftServer server = helper.getLevel().getServer();
        Names names = ProbeSource.SOURCE.names();
        String switchKey = "hbm." + ProbeSource.SOURCE.id() + "import";
        List<Path> folders = new ArrayList<>();
        try {
            Path named = probeWorld(at);
            folders.add(named);
            Files.writeString(named.resolve(names.seen()), "0.5\n3\nportprobe in level.dat's mod list");
            finish(PortImport.start(ProbeSource.SOURCE, named, server, GONE), server);
            folders.add(named.resolveSibling(Files.readString(named.resolve(names.backupRecord())).trim()));
            helper.assertTrue("1.0".equals(ImportState.read(named, names).sourceVersion()), "level.dat's version wins over the note's");

            Path lost = probeWorld(at);
            folders.add(lost);
            Files.writeString(lost.resolve(names.seen()), "0.5\n3\nportprobe in level.dat's mod list");
            CompoundTag level = AtomicNbt.readCompressed(lost.resolve("level.dat"));
            level.remove("fml");
            AtomicNbt.writeCompressed(level, lost.resolve("level.dat"));
            finish(PortImport.start(ProbeSource.SOURCE, lost, server, GONE), server);
            folders.add(lost.resolveSibling(Files.readString(lost.resolve(names.backupRecord())).trim()));
            helper.assertTrue("0.5".equals(ImportState.read(lost, names).sourceVersion()), "the note fills in a version level.dat lost");

            Path skipped = probeWorld(at);
            folders.add(skipped);
            Files.writeString(skipped.resolve(names.seen()), "0.5\n3\nportprobe in level.dat's mod list");
            System.setProperty(switchKey, "off");
            PortImport.start(ProbeSource.SOURCE, skipped, server, GONE);
            helper.assertTrue(Files.readString(skipped.resolve(names.seen())).startsWith("1.0\n"), "a later skipped start refreshes the note");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            System.clearProperty(switchKey);
            folders.forEach(PortImportGameTests::delete);
        }
        helper.succeed();
    }

    /** The port saved a converted world again: the next start without it says so, and only then. */
    private static void portReopened(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        MinecraftServer server = helper.getLevel().getServer();
        Names names = ProbeSource.SOURCE.names();
        List<Path> folders = new ArrayList<>();
        try {
            Path world = probeWorld(at);
            folders.add(world);
            finish(PortImport.start(ProbeSource.SOURCE, world, server, GONE), server);
            folders.add(world.resolveSibling(Files.readString(world.resolve(names.backupRecord())).trim()));
            PortImport.takeAnnouncements();
            Env reopened = new Env(id -> false, Map.of("portprobe", "1.1"), "test");
            helper.assertTrue(PortImport.start(ProbeSource.SOURCE, world, server, reopened) == null, "a done world is not converted again");
            List<String> said = PortImport.takeAnnouncements().stream().filter(a -> a.startsWith("Port Probe 1.1 opened this world")).toList();
            helper.assertTrue(said.size() == 1, "the operator is told the port saved the world since: " + said);
            helper.assertTrue(PortImport.start(ProbeSource.SOURCE, world, server, GONE) == null
                    && PortImport.takeAnnouncements().stream().noneMatch(a -> a.contains("opened this world")), "no warning without the port's mismatch");
            ImportState running = ImportState.read(world, names);
            running.status("running");
            helper.assertTrue(ProbeSource.SOURCE.warning(world, running, reopened, false) == null,
                    "an unfinished import may never have been saved by Continuum: no warning");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            folders.forEach(PortImportGameTests::delete);
        }
        helper.succeed();
    }

    private static void leftAloneWhileLoaded(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        Path world = null;
        try {
            world = probeWorld(at);
            ChunkPos pos = new ChunkPos(at);
            Path region = world.resolve("region/r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca");
            byte[] before = Files.readAllBytes(region);
            Env loaded = new Env("portprobe"::equals, Map.of(), "test");
            helper.assertTrue(PortImport.start(ProbeSource.SOURCE, world, helper.getLevel().getServer(), loaded) == null,
                    "while the port is loaded nothing runs");
            Names names = ProbeSource.SOURCE.names();
            helper.assertTrue(!Files.exists(world.resolve(names.stateFile())) && !Files.exists(world.resolve(names.backupRecord()))
                    && Arrays.equals(before, Files.readAllBytes(region)), "the world is left exactly as it was");
            helper.assertTrue(!ProbeSource.SOURCE.detect(world, loaded).found() && ProbeSource.SOURCE.detect(world, GONE).found(),
                    "detection itself refuses a loaded port");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
        }
        helper.succeed();
    }

    private static void toolkit(GameTestHelper helper) {
        Path world = null;
        try {
            BlockTable blocks = ProbeSource.SOURCE.tables().blocks;
            BlockTable.Result lamp = blocks.convert(state("portprobe:lamp", Map.of("lit", "false")));
            helper.assertTrue(lamp.action() == BlockTable.Action.MAP && lamp.state().getCompound("Properties").isEmpty(),
                    "the first matching row wins and an unset property takes Continuum's default: " + lamp);
            helper.assertTrue(blocks.convert(state("portprobe:unlisted", Map.of())).action() == BlockTable.Action.PARK, "an unlisted block parks");
            helper.assertTrue(blocks.convert(state("portprobe:press", Map.of("type", "extra"))).action() == BlockTable.Action.CELL, "rows fall through to *");

            PortStack old = PortStack.read(stack1201("portprobe:canister", 4, null));
            PortStack modern = PortStack.read(stack1211("portprobe:canister", 1, null));
            CompoundTag implicit = new CompoundTag();
            implicit.putString("id", "portprobe:canister");
            helper.assertTrue(old != null && old.count() == 4 && modern != null && modern.count() == 1
                    && PortStack.read(implicit).count() == 1, "both stack shapes read, and 1.21.1's left-out count is 1");
            ItemTable.Row plain = ProbeSource.SOURCE.tables().items.find(old);
            helper.assertTrue(plain != null && plain.target().equals("hbm:plate_steel"), "a stack without the data takes the * row");

            CompoundTag written = PortStacks.write("hbm:ingot_steel", 7, new JsonObject(), helper.getLevel().registryAccess());
            helper.assertTrue(written != null && "hbm:ingot_steel".equals(written.getString("id")) && count(written) == 7,
                    "Continuum stacks are written in this node's shape: " + written);
            helper.assertTrue(PortStacks.write("hbm:no_such_item", 1, new JsonObject(), helper.getLevel().registryAccess()) == null,
                    "an item that is not here writes nothing");

            ListTag items = new ListTag();
            for (int i = 0; i < 3; i++) {
                CompoundTag item = stack1201("minecraft:stone", 1, null);
                if (i == 1) item.putInt("Slot", i);
                else item.putByte("Slot", (byte) i);
                items.add(item);
            }
            ListTag dropped = new ListTag();
            ListTag moved = Slots.remap(items, new int[]{4, 5, -1}, dropped);
            helper.assertTrue(moved.size() == 2 && moved.getCompound(0).getByte("Slot") == 4 && moved.getCompound(1).getTagType("Slot") == Tag.TAG_INT
                    && moved.getCompound(1).getInt("Slot") == 5 && dropped.size() == 1, "slots move and keep their tag type: " + moved);

            FluidTable fluids = ProbeSource.SOURCE.tables().fluids;
            CompoundTag tank = new CompoundTag();
            tank.putInt("tank", 500);
            tank.putInt("tank_max", 8000);
            tank.putInt("tank_type", 3);
            MachineData.Tank v1 = MachineData.tank17(tank, "tank", fluids, "1.0");
            MachineData.Tank v2 = MachineData.tank17(tank, "tank", fluids, "2.0");
            helper.assertTrue(v1 != null && v1.fluid().equals("hbm:oil") && v2 != null && v2.fluid().equals("minecraft:water")
                    && fluids.byId("9.9", 0).equals("minecraft:empty"), "numeric fluids resolve per port version");
            CompoundTag out = new CompoundTag();
            helper.assertTrue(MachineData.putTank(out, "tank", v1) && out.getInt("tank") == 500 && out.getInt("tank_max") == 8000
                    && "hbm:oil".equals(out.getString("tank_type")), "a tank is written as Continuum reads it: " + out);
            CompoundTag power = new CompoundTag();
            power.putInt("Energy", 9);
            power.putLong("power", 12L);
            helper.assertTrue(MachineData.energy(power, "power", "Energy") == 12L && MachineData.energy(power, "none") == 0, "HE is read from the first key");

            world = Files.createTempDirectory("hbm-portimport");
            Files.createDirectories(world.resolve("dimensions/portprobe/moon/region"));
            helper.assertTrue(PortDetection.detect(world, GONE, "portprobe", List.of("portprobe"), List.of()).found(),
                    "a dimension folder in the port's namespace is found without a mod list");
            helper.assertTrue(!PortDetection.detect(world, GONE, "other", List.of("other"), List.of()).found(), "another namespace is not");

            List<Source.Alias> aliases = ProbeSource.SOURCE.aliases();
            helper.assertTrue(aliases.contains(new Source.Alias("block", "portprobe:steel_block", "hbm:block_steel"))
                    && aliases.contains(new Source.Alias("item", "portprobe:steel_ingot", "hbm:ingot_steel"))
                    && aliases.contains(new Source.Alias("entity_type", "portprobe:drone", "minecraft:pig"))
                    && aliases.stream().noneMatch(a -> a.from().equals("portprobe:lamp") || a.from().equals("portprobe:canister")),
                    "only plain renames become registry aliases: " + aliases);

            TableCtx ctx = ProbeSource.SOURCE.context(world, null);
            helper.assertTrue(ctx.kinds().contains(Ctx.CORES), "every context records cores");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
        }
        helper.succeed();
    }

    /** DE's files keep the names its importer always wrote, so worlds it imported stay done. */
    private static void deNames(GameTestHelper helper) {
        Names de = Names.of("de");
        Path world = Path.of("w");
        helper.assertTrue(de.stateFile().equals("hbm_de_import.json") && de.journal().equals("hbm_de_import.journal")
                && de.report().equals("hbm_de_import_report.txt") && de.leftovers().equals("data/hbm_de_leftovers.dat")
                && de.shards().equals("data/hbm_de_pending") && de.pending().equals("data/hbm_de_pending.dat")
                && de.backupRecord().equals("hbm_de_backup.txt") && de.scratch().equals(".deimport")
                && de.converted().equals("hbm_de_converted") && de.liveMark().equals("hbm_de_live")
                && de.backupFolder(world, "s").getFileName().toString().equals("w_DE_backup_s"), "DE's names are unchanged");
        List<String> ids = new ArrayList<>();
        for (Source<?> source : PortImport.sources()) ids.add(source.id());
        helper.assertTrue(ids.stream().distinct().count() == ids.size(), "source ids are unique: " + ids);
        helper.succeed();
    }

    private static Map<BlockPos, CompoundTag> states(CompoundTag chunk) {
        ChunkPos pos = new ChunkPos(chunk.getInt("xPos"), chunk.getInt("zPos"));
        Map<BlockPos, CompoundTag> out = new HashMap<>();
        for (Tag s : chunk.getList("sections", Tag.TAG_COMPOUND)) {
            CompoundTag section = (CompoundTag) s;
            PackedSection packed = new PackedSection(section.getCompound("block_states"));
            int sy = section.getByte("Y");
            for (int b = 0; b < PackedSection.SIZE; b++)
                out.put(new BlockPos(pos.getMinBlockX() + (b & 15), sy * 16 + (b >> 8), pos.getMinBlockZ() + ((b >> 4) & 15)),
                        packed.palette.getCompound(packed.index[b]));
        }
        return out;
    }

    private static void expect(GameTestHelper helper, Map<BlockPos, CompoundTag> states, BlockPos pos, String id) {
        CompoundTag state = states.get(pos);
        helper.assertTrue(state != null && id.equals(state.getString("Name")), pos.toShortString() + " is " + state + ", not " + id);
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
