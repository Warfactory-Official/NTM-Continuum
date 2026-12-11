package com.hbm.gametest.portimport.rebirth;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hbm.blocks.multiblock.BlockMultiblockCore;
import com.hbm.handler.pollution.PollutionSavedData;
import com.hbm.handler.radiation.RadiationSystemNT;
import com.hbm.portimport.Env;
import com.hbm.portimport.Names;
import com.hbm.portimport.PortImport;
import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.engine.ImportState;
import com.hbm.portimport.engine.PackedSection;
import com.hbm.portimport.engine.RegionIo;
import com.hbm.portimport.target.Continuum;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.saveddata.AnnihilatorSavedData;
import com.hbm.saveddata.SatelliteSavedData;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFile;

/**
 * A whole Rebirth world in the shapes Rebirth's code writes (level.dat mod list, chunk with radiation, a press with its
 * filler cells, a crate and a colour family, mobs with Rebirth's living data, a player, every saved-data file, an
 * advancement), imported end to end; and an older 0.5.0 world with its own blocks.
 */
final class RebirthWorldTests {
    static final String PLAYER = "00000000-0000-0000-0000-0000000eb127";
    static final Env GONE = new Env(id -> false, Map.of(), "test");
    /** Far from every test plot: the saved data the live phase writes there touches nothing else. */
    static final int FAR = 6000;

    private RebirthWorldTests() {}

    static CompoundTag parse(String snbt) {
        return RebirthSampleTests.parse(snbt);
    }

    /** East, or west when four blocks east would leave the chunk, so the row stays in one chunk. */
    static Direction side(BlockPos at) {
        return (at.getX() & 15) <= 11 ? Direction.EAST : Direction.WEST;
    }

    static Path world(BlockPos at, String version, String extraBlock) throws IOException {
        Path world = Files.createTempDirectory("hbm-rebirthimport");
        AtomicNbt.writeCompressed(parse("{Data:{SpawnX:" + at.getX() + ",SpawnZ:" + at.getZ() + "},fml:{LoadingModList:["
                + "{ModId:\"minecraft\",ModVersion:\"1.20.1\"},{ModId:\"forge\",ModVersion:\"47.2.32\"},"
                + "{ModId:\"hbm_ntm_rebirth\",ModVersion:\"" + version + "\"}]}}"), world.resolve("level.dat"));
        ChunkPos chunk = new ChunkPos(at);
        writeChunk(world.resolve("region"), chunk, terrain(at, extraBlock));
        CompoundTag entities = parse("{Entities:["
                + "{id:\"hbm_ntm_rebirth:entity_glyphid\",Pos:[" + (at.getX() + 0.5) + "d,0d,0d],subtype:1b,armor:3b,"
                + "ActiveEffects:[{\"forge:id\":\"hbm_ntm_rebirth:radiation\",Id:0b,Duration:200,Amplifier:0b},{\"forge:id\":\"hbm_ntm_rebirth:death\",Id:42b,Duration:200,Amplifier:0b}],"
                + "ForgeData:{HbmLivingProps:{hfr_radiation:12.5f,hfr_asbestos:7,hfr_bomb:3}}},"
                + "{id:\"minecraft:item\",Item:{id:\"hbm_ntm_rebirth:canister_full\",Count:1b,tag:{hbm_fluid:\"OIL\",hbm_fluid_amount:1000}}},"
                + "{id:\"hbm_ntm_rebirth:entity_nuclear_fog\"}]}");
        entities.put("Position", new IntArrayTag(new int[]{chunk.x, chunk.z}));
        writeChunk(world.resolve("entities"), chunk, entities);
        Files.createDirectories(world.resolve("playerdata"));
        AtomicNbt.writeCompressed(parse("{Inventory:[{Slot:0b,id:\"hbm_ntm_rebirth:battery_lithium\",Count:1b,tag:{charge:60000000L}}],"
                + "EnderItems:[{Slot:4b,id:\"hbm_ntm_rebirth:ingot_steel\",Count:9b}],"
                + "ActiveEffects:[{\"forge:id\":\"hbm_ntm_rebirth:radx\",Id:36b,Duration:600,Amplifier:0b}],"
                + "ForgeData:{HbmLivingProps:{hfr_radiation:321.5f,hfr_digamma:0.75f,hfr_contagion:100,hfr_cont_count:1,"
                + "cont_0:{maxRad:50.0f,maxTime:600,time:120,ignoreArmor:0b}},"
                + "HbmPlayerProps:{hasReceivedBook:1b,shield:25.0f,maxShield:40.0f,enableBackpack:1b,enableHUD:0b,enableMagnet:1b},"
                + "hbm_fsb_next_step_sound_distance:3.5f}}"), world.resolve("playerdata/" + PLAYER + ".dat"));
        Files.createDirectories(world.resolve("data"));
        long far = ChunkPos.asLong(FAR, FAR);
        data(world, "hbm_chunk_radiation", "{entries:[{chunk:" + far + "L,radiation:6.5f}],legacyChunkImportsSuppressed:0b}");
        data(world, "hbmpollution", "{entries:[{chunkX:" + FAR + ",chunkZ:" + FAR + ",soot:9.0f,poison:2.0f,heavymetal:0.0f,fallout:1.5f}]}");
        data(world, "satellites", "{satCount:2,sat_id_0:0,sat_freq_0:987650,sat_data_0:{},sat_id_1:3,sat_freq_1:987651,"
                + "sat_data_1:{lastShot:0L,lastOp:0L,tx:\"\",targetX:-40,targetZ:-40}}");
        data(world, "impactData", "{dust:0.0f,fire:0.0f,impact:0b}");
        data(world, "annihilator", "{pools:[{poolname:\"rebirthimport_test\",pool:[{key:0b,item:\"hbm_ntm_rebirth:ingot_steel\",amount:[B;8b]},"
                + "{key:3b,dict:\"forge:ingots/iron\",amount:[B;1b,0b]}]}]}");
        data(world, "hbm_crater_radiation", "{cells:[L;34359738376L],zones:[B;3b]}");
        Files.createDirectories(world.resolve("advancements"));
        Files.writeString(world.resolve("advancements/" + PLAYER + ".json"),
                "{\"hbm_ntm_rebirth:tasteofblood\":{\"criteria\":{\"impossible\":\"then\"},\"done\":true},"
                        + "\"hbm_ntm_rebirth:foeq\":{\"criteria\":{\"impossible\":\"then\"},\"done\":true},\"DataVersion\":3465}");
        Files.createDirectories(world.resolve("stats"));
        Files.writeString(world.resolve("stats/" + PLAYER + ".json"),
                "{\"stats\":{\"minecraft:mined\":{\"hbm_ntm_rebirth:machine_press\":2},\"minecraft:used\":{\"hbm_ntm_rebirth:cape_hidden\":1}},\"DataVersion\":3465}");
        return world;
    }

    private static void data(Path world, String name, String snbt) throws IOException {
        CompoundTag root = new CompoundTag();
        root.put("data", parse(snbt));
        root.putInt("DataVersion", 3465);
        AtomicNbt.writeCompressed(root, world.resolve("data/" + name + ".dat"));
    }

    /**
     * The press core at {@code at} (south) and its two filler cells above, a crate east, light blue concrete and
     * {@code extraBlock} beyond; simple radiation 7 in the chunk's root; the crater biome.
     */
    private static CompoundTag terrain(BlockPos at, String extraBlock) {
        ChunkPos chunk = new ChunkPos(at);
        CompoundTag root = parse("{Status:\"minecraft:full\",hfr_simple_radiation:7.0f,hfr_migrations_version:3}");
        root.putInt("xPos", chunk.x);
        root.putInt("zPos", chunk.z);
        CompoundTag states = new CompoundTag();
        ListTag palette = new ListTag();
        palette.add(parse("{Name:\"minecraft:air\"}"));
        palette.add(parse("{Name:\"hbm_ntm_rebirth:machine_press\",Properties:{facing:\"south\"}}"));
        palette.add(parse("{Name:\"hbm_ntm_rebirth:dummy_block\"}"));
        palette.add(parse("{Name:\"hbm_ntm_rebirth:crate_iron\"}"));
        palette.add(parse("{Name:\"hbm_ntm_rebirth:concrete_colored\",Properties:{variant:\"3\"}}"));
        palette.add(parse("{Name:\"" + extraBlock + "\"}"));
        states.put("palette", palette);
        PackedSection packed = new PackedSection(states);
        packed.index[PackedSection.indexOf(at.getX(), at.getY(), at.getZ())] = 1;
        packed.index[PackedSection.indexOf(at.getX(), at.getY() + 1, at.getZ())] = 2;
        packed.index[PackedSection.indexOf(at.getX(), at.getY() + 2, at.getZ())] = 2;
        packed.index[PackedSection.indexOf(at.relative(side(at), 2).getX(), at.getY(), at.getZ())] = 3;
        packed.index[PackedSection.indexOf(at.relative(side(at), 3).getX(), at.getY(), at.getZ())] = 4;
        packed.index[PackedSection.indexOf(at.relative(side(at), 4).getX(), at.getY(), at.getZ())] = 5;
        packed.store(states);
        CompoundTag section = new CompoundTag();
        section.putByte("Y", (byte) (at.getY() >> 4));
        section.put("block_states", states);
        section.put("biomes", parse("{palette:[\"hbm_ntm_rebirth:crater\"]}"));
        ListTag sections = new ListTag();
        sections.add(section);
        root.put("sections", sections);
        ListTag bes = new ListTag();
        bes.add(be(at, "{id:\"hbm_ntm_rebirth:basic_machine\",BurnTime:200,Speed:0,Press:0,Retracting:0b,Delay:0,TicksExisted:5L,"
                + "Inventory:{items:[{slot:0b,id:\"minecraft:coal\",Count:4b},{slot:2b,id:\"hbm_ntm_rebirth:stamp_iron_flat\",Count:1b,tag:{Damage:0}},"
                + "{slot:3b,id:\"minecraft:iron_ingot\",Count:3b}]},muffled:1b,tilted:0b}"));
        for (int dy = 1; dy <= 2; dy++)
            bes.add(be(at.above(dy), "{id:\"hbm_ntm_rebirth:multiblock_dummy\",CorePos:{X:" + at.getX() + ",Y:" + at.getY() + ",Z:" + at.getZ()
                    + "},tx:" + at.getX() + ",ty:" + at.getY() + ",tz:" + at.getZ() + ",Proxy:1b,ProxyInventory:1b,keepPacked:0b}"));
        bes.add(be(at.relative(side(at), 2), "{id:\"hbm_ntm_rebirth:storage_crate\",spiders:0b,lock:0,isLocked:0b,lockMod:0.0d,cheesable:1b,heatTimer:0,"
                + "items:[{slot:0b,id:\"hbm_ntm_rebirth:ingot_steel\",Count:5b},{slot:5b,id:\"hbm_ntm_rebirth:cape_hidden\",Count:1b}]}"));
        root.put("block_entities", bes);
        return root;
    }

    private static CompoundTag be(BlockPos pos, String snbt) {
        CompoundTag be = parse(snbt);
        be.putInt("x", pos.getX());
        be.putInt("y", pos.getY());
        be.putInt("z", pos.getZ());
        return be;
    }

    static void writeChunk(Path folder, ChunkPos pos, CompoundTag chunk) throws IOException {
        Files.createDirectories(folder);
        try (RegionFile region = RegionIo.open(folder.resolve("r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca"));
             DataOutputStream out = region.getChunkDataOutputStream(pos)) {
            NbtIo.write(chunk, out);
        }
    }

    static CompoundTag readChunk(Path folder, ChunkPos pos) throws IOException {
        try (RegionFile region = RegionIo.open(folder.resolve("r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca"))) {
            return RegionIo.read(region, pos);
        }
    }

    static Map<BlockPos, CompoundTag> states(CompoundTag chunk) {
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

    static Map<BlockPos, CompoundTag> blockEntities(CompoundTag chunk) {
        Map<BlockPos, CompoundTag> out = new HashMap<>();
        for (Tag t : chunk.getList("block_entities", Tag.TAG_COMPOUND)) {
            CompoundTag be = (CompoundTag) t;
            out.put(new BlockPos(be.getInt("x"), be.getInt("y"), be.getInt("z")), be);
        }
        return out;
    }

    static Map<String, Integer> parked(Path world, Names names) throws IOException {
        Map<String, Integer> out = new HashMap<>();
        CompoundTag leftovers = AtomicNbt.readCompressed(world.resolve(names.leftovers()));
        for (Tag t : leftovers.getList("records", Tag.TAG_COMPOUND)) out.merge(((CompoundTag) t).getString("kind"), 1, Integer::sum);
        return out;
    }

    static void endToEnd(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        Path world = null;
        Path backup = null;
        try {
            world = world(at, "0.5.6beta", "hbm_ntm_rebirth:machine_turbine");
            Names names = RebirthSampleTests.SOURCE.names();
            helper.assertTrue(PortImport.source("rebirth") != null, "the importer finds the Rebirth source: " + PortImport.sources());
            helper.assertTrue(RebirthSampleTests.SOURCE.detect(world, Env.running(Map.of())).found(), "the running game finds the Rebirth world");
            PortImport.Run<TableCtx> run = PortImport.start(RebirthSampleTests.SOURCE, world, server, GONE);
            helper.assertTrue(run != null, "a world naming hbm_ntm_rebirth, which is not loaded, is converted");
            ChunkPos pos = new ChunkPos(at);
            CompoundTag chunk = readChunk(world.resolve("region"), pos);
            // the live phase works in this level: put the converted core where the world would have it
            level.setBlock(at, Continuum.state(states(chunk).get(at)), 2);
            while (!run.advance(server, Long.MAX_VALUE)) {
                // one record at least per slice
            }
            ImportState state = ImportState.read(world, names);
            helper.assertTrue(state != null && "done".equals(state.status()) && "0.5.6beta".equals(state.sourceVersion()),
                    "the import is done and names Rebirth's version");
            backup = world.resolveSibling(Files.readString(world.resolve(names.backupRecord())).trim());

            Map<BlockPos, CompoundTag> blocks = states(chunk);
            CompoundTag press = blocks.get(at);
            helper.assertTrue("hbm:machine_press".equals(press.getString("Name")) && "south".equals(press.getCompound("Properties").getString("facing"))
                    && "false".equals(press.getCompound("Properties").getString("cell")), "the press core keeps its facing: " + press);
            helper.assertTrue("minecraft:air".equals(blocks.get(at.above()).getString("Name")), "filler cells are air in the file, rebuilt live");
            helper.assertTrue(level.getBlockState(at.above()).getBlock() instanceof BlockMultiblockCore && level.getBlockState(at.above(2)).getBlock() instanceof BlockMultiblockCore,
                    "the press's cells were rebuilt from Continuum's footprint: " + level.getBlockState(at.above()));
            helper.assertTrue("hbm:crate_iron".equals(blocks.get(at.relative(side(at), 2)).getString("Name")), "the crate converts");
            CompoundTag concrete = blocks.get(at.relative(side(at), 3));
            helper.assertTrue("hbm:concrete_colored".equals(concrete.getString("Name")) && "light_blue".equals(concrete.getCompound("Properties").getString("color")),
                    "a variant family takes Continuum's named state: " + concrete);
            helper.assertTrue("minecraft:air".equals(blocks.get(at.relative(side(at), 4)).getString("Name")), "a block with no counterpart is parked as air");
            helper.assertTrue(!chunk.contains("hfr_simple_radiation") && !chunk.toString().contains("hbm_ntm_rebirth"),
                    "nothing of Rebirth's is left in the chunk: " + chunk);
            String biome = chunk.getList("sections", Tag.TAG_COMPOUND).getCompound(0).getCompound("biomes").getList("palette", Tag.TAG_STRING).getString(0);
            helper.assertTrue("hbm:crater".equals(biome), "the crater biome converts: " + biome);

            Map<BlockPos, CompoundTag> bes = blockEntities(chunk);
            CompoundTag machine = bes.get(at);
            ListTag items = machine.getCompound("inventory").getList("Items", Tag.TAG_COMPOUND);
            helper.assertTrue("hbm:machine_press".equals(machine.getString("id")) && items.size() == 3
                    && machine.getBoolean("muffled"), "the press keeps its slots and settings: " + machine);
            helper.assertTrue(!bes.containsKey(at.above()), "filler cells keep no block entity");
            CompoundTag crate = bes.get(at.relative(side(at), 2));
            ListTag crateItems = crate.getCompound("inventory").getList("Items", Tag.TAG_COMPOUND);
            helper.assertTrue(crateItems.size() == 1 && "hbm:ingot_steel".equals(crateItems.getCompound(0).getString("id")),
                    "the crate keeps what converts, the cape with no counterpart is parked: " + crate);

            CompoundTag ents = readChunk(world.resolve("entities"), pos);
            ListTag list = ents.getList("Entities", Tag.TAG_COMPOUND);
            CompoundTag glyphid = list.getCompound(0);
            CompoundTag props = glyphid.getCompound("ForgeCaps").getCompound("golemcore:entity_data").getCompound("hbm:living_props");
            helper.assertTrue(list.size() == 2 && "hbm:entity_glyphid".equals(glyphid.getString("id")) && props.getDouble("rads") == 12.5
                    && props.getInt("asbestos") == 7 && !glyphid.contains("ForgeData"), "a mob's living data moves into Continuum's record: " + glyphid);
            ListTag effects = glyphid.getList("ActiveEffects", Tag.TAG_COMPOUND);
            helper.assertTrue(effects.size() == 2 && "hbm:radiation".equals(effects.getCompound(0).getString("forge:id"))
                    && "hbm:death".equals(effects.getCompound(1).getString("forge:id")), "a mob's Rebirth effects take Continuum's ids: " + effects);

            CompoundTag player = AtomicNbt.readCompressed(world.resolve("playerdata/" + PLAYER + ".dat"));
            CompoundTag living = player.getCompound("ForgeCaps").getCompound("golemcore:entity_data").getCompound("hbm:living_props");
            helper.assertTrue(living.getDouble("rads") == 321.5 && living.getFloat("shield") == 25F && !living.getBoolean("enableHUD")
                    && living.getList("cont", Tag.TAG_COMPOUND).size() == 1 && !player.contains("ForgeData"),
                    "the player's radiation, shield, settings and contamination convert: " + living);
            helper.assertTrue("hbm:radx".equals(player.getList("ActiveEffects", Tag.TAG_COMPOUND).getCompound(0).getString("forge:id")),
                    "the player's effects convert");
            helper.assertTrue("hbm:ingot_steel".equals(player.getList("EnderItems", Tag.TAG_COMPOUND).getCompound(0).getString("id")),
                    "the ender chest converts");

            JsonObject advancements = JsonParser.parseString(Files.readString(world.resolve("advancements/" + PLAYER + ".json"))).getAsJsonObject();
            helper.assertTrue(advancements.has("hbm:taste_of_blood") && !advancements.has("hbm_ntm_rebirth:foeq"), "advancements are renamed or parked: " + advancements);
            JsonObject stats = JsonParser.parseString(Files.readString(world.resolve("stats/" + PLAYER + ".json"))).getAsJsonObject().getAsJsonObject("stats");
            helper.assertTrue(stats.getAsJsonObject("minecraft:mined").get("hbm:machine_press").getAsInt() == 2, "stats follow the block table: " + stats);

            BlockPos farCentre = new BlockPos(FAR * 16 + 8, 72, FAR * 16 + 8);
            helper.assertTrue(RadiationSystemNT.getRadForCoord(level, farCentre) >= 6.5, "the saved chunk radiation is set in its chunk");
            BlockPos centre = new BlockPos(pos.getMinBlockX() + 8, (at.getY() >> 4) * 16 + 8, pos.getMinBlockZ() + 8);
            helper.assertTrue(RadiationSystemNT.getRadForCoord(level, centre) >= 7.0, "the chunk's own simple radiation is set");
            PollutionSavedData.PollutionData pollution = PollutionSavedData.get(level).pollution.get(new ChunkPos(FAR, FAR));
            helper.assertTrue(pollution != null && pollution.pollution[0] == 9F, "pollution keeps its region and amounts");
            SatelliteSavedData sats = SatelliteSavedData.get(level);
            helper.assertTrue(sats.getSatFromFreq(987650) != null && "mapper".equals(sats.getSatFromFreq(987650).type().name())
                    && "laser".equals(sats.getSatFromFreq(987651).type().name()), "satellites keep frequency and 1.7 type");
            sats.descend(987650);
            sats.descend(987651);
            helper.assertTrue(AnnihilatorSavedData.getData(level).pools.containsKey("rebirthimport_test"), "annihilator pools convert");
            AnnihilatorSavedData.getData(level).pools.remove("rebirthimport_test");

            Map<String, Integer> parked = parked(world, names);
            helper.assertTrue(parked.getOrDefault("block", 0) == 1 && parked.getOrDefault("stack", 0) >= 1 && parked.getOrDefault("entity", 0) == 1
                    && parked.getOrDefault("effect", 0) == 0 && parked.getOrDefault("saved_data", 0) == 6 && parked.getOrDefault("living_props", 0) >= 2
                    && parked.getOrDefault("advancement", 0) == 1 && parked.getOrDefault("stat", 0) == 1,
                    "everything not converted is in the leftovers: " + parked);

            byte[] region = Files.readAllBytes(world.resolve("region/r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca"));
            helper.assertTrue(PortImport.start(RebirthSampleTests.SOURCE, world, server, GONE) == null, "a done world is left alone");
            helper.assertTrue(Arrays.equals(region, Files.readAllBytes(world.resolve("region/r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca"))),
                    "the rerun wrote nothing");
            Env loaded = new Env("hbm_ntm_rebirth"::equals, Map.of(), "test");
            helper.assertTrue(!RebirthSampleTests.SOURCE.detect(world, loaded).found(), "while Rebirth is loaded the world is left alone");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
            delete(backup);
        }
        helper.succeed();
    }

    /** A world 0.5.0beta saved, with a block only 0.5.0 had: it imports, and that block is Continuum's of the same name. */
    static void olderVersion(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        Path world = null;
        Path backup = null;
        try {
            world = world(at, "0.5.0beta", "hbm_ntm_rebirth:hadron_coil_alloy");
            Names names = RebirthSampleTests.SOURCE.names();
            PortImport.Run<TableCtx> run = PortImport.start(RebirthSampleTests.SOURCE, world, helper.getLevel().getServer(), GONE);
            helper.assertTrue(run != null, "a 0.5.0 world is converted");
            while (!run.advance(helper.getLevel().getServer(), Long.MAX_VALUE)) {
                // one record at least per slice
            }
            SatelliteSavedData.get(helper.getLevel()).descend(987650);
            SatelliteSavedData.get(helper.getLevel()).descend(987651);
            AnnihilatorSavedData.getData(helper.getLevel()).pools.remove("rebirthimport_test");
            backup = world.resolveSibling(Files.readString(world.resolve(names.backupRecord())).trim());
            ImportState state = ImportState.read(world, names);
            helper.assertTrue(state != null && "0.5.0beta".equals(state.sourceVersion()), "the state names 0.5.0beta");
            CompoundTag chunk = readChunk(world.resolve("region"), new ChunkPos(at));
            helper.assertTrue("hbm:hadron_coil_alloy".equals(states(chunk).get(at.relative(side(at), 4)).getString("Name")) && parked(world, names).getOrDefault("block", 0) == 0,
                    "the 0.5.0-only hadron coil is Continuum's");
            helper.assertTrue("hbm:machine_press".equals(states(chunk).get(at).getString("Name")), "the rest converts as from 0.5.6");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
            delete(backup);
        }
        helper.succeed();
    }

    static void delete(Path folder) {
        if (folder == null || !Files.exists(folder)) return;
        try (Stream<Path> walk = Files.walk(folder)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        } catch (IOException e) {
            // a temporary folder left behind is the operating system's to clear
        }
    }
}
