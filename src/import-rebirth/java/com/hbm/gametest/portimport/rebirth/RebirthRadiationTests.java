package com.hbm.gametest.portimport.rebirth;

import static com.hbm.gametest.portimport.rebirth.RebirthWorldTests.FAR;
import static com.hbm.gametest.portimport.rebirth.RebirthWorldTests.GONE;
import static com.hbm.gametest.portimport.rebirth.RebirthWorldTests.delete;
import static com.hbm.gametest.portimport.rebirth.RebirthWorldTests.parse;
import static com.hbm.gametest.portimport.rebirth.RebirthWorldTests.writeChunk;

import com.hbm.handler.radiation.RadiationSystemNT;
import com.hbm.portimport.PortImport;
import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.engine.ImportState;
import com.hbm.portimport.source.rebirth.RebirthChunks;
import com.hbm.portimport.toolkit.TableCtx;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/** Rebirth reads one radiation store per chunk; the import takes that one and never a stale value beside it. */
final class RebirthRadiationTests {
    private RebirthRadiationTests() {}

    private static Path world(String datEntries, boolean suppressed) throws IOException {
        Path world = Files.createTempDirectory("hbm-rebirthimport");
        AtomicNbt.writeCompressed(parse("{Data:{},fml:{LoadingModList:[{ModId:\"minecraft\",ModVersion:\"1.20.1\"},"
                + "{ModId:\"hbm_ntm_rebirth\",ModVersion:\"0.5.6beta\"}]}}"), world.resolve("level.dat"));
        Files.createDirectories(world.resolve("data"));
        CompoundTag root = new CompoundTag();
        root.put("data", parse("{entries:[" + datEntries + "],legacyChunkImportsSuppressed:" + (suppressed ? 1 : 0) + "b}"));
        root.putInt("DataVersion", 3465);
        AtomicNbt.writeCompressed(root, world.resolve("data/hbm_chunk_radiation.dat"));
        return world;
    }

    private static CompoundTag chunk(int cx, int cz, String radiation) {
        CompoundTag chunk = parse("{Status:\"minecraft:full\",sections:[],block_entities:[]" + radiation + "}");
        chunk.putInt("xPos", cx);
        chunk.putInt("zPos", cz);
        return chunk;
    }

    private static String entry(int cx, int cz, float value) {
        return "{chunk:" + ChunkPos.asLong(cx, cz) + "L,radiation:" + value + "f}";
    }

    /**
     * The {@code .dat} wins over a chunk's own simple value; a chunk saved under PRISM is read from its sections that
     * exist, never from its simple value or the {@code .dat}.
     */
    static void activeStore(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        int x = FAR + 3, z = FAR;
        BlockPos datWins = new BlockPos(x * 16 + 8, 72, z * 16 + 8);
        BlockPos chunkOnly = new BlockPos((x + 1) * 16 + 8, 72, z * 16 + 8);
        BlockPos prismSection = new BlockPos((x + 2) * 16 + 8, level.getMinBuildHeight() + 4 * 16 + 8, z * 16 + 8);
        BlockPos prismStale = new BlockPos((x + 2) * 16 + 8, level.getMinBuildHeight() + 5 * 16 + 8, z * 16 + 8);
        List<BlockPos> touched = List.of(datWins, chunkOnly, prismSection, prismStale);
        Path world = null;
        Path backup = null;
        try {
            world = world(entry(x, z, 9) + "," + entry(x + 2, z, 70), false);
            writeChunk(world.resolve("region"), new ChunkPos(x, z), chunk(x, z, ",hfr_simple_radiation:50.0f"));
            writeChunk(world.resolve("region"), new ChunkPos(x + 1, z), chunk(x + 1, z, ",hfr_simple_radiation:40.0f"));
            writeChunk(world.resolve("region"), new ChunkPos(x + 2, z), chunk(x + 2, z,
                    ",hfr_simple_radiation:10.0f,hfr_prism_radiation_4:30.0f,hfr_prism_exists_4:1b,hfr_prism_radiation_5:20.0f"));
            PortImport.Run<TableCtx> run = PortImport.start(RebirthSampleTests.SOURCE, world, server, GONE);
            helper.assertTrue(run != null, "the world is converted");
            while (!run.advance(server, Long.MAX_VALUE)) {
                // one record at least per slice
            }
            ImportState state = ImportState.read(world, RebirthSampleTests.SOURCE.names());
            helper.assertTrue(state != null && "done".equals(state.status()), "the import is done");
            backup = world.resolveSibling(Files.readString(world.resolve(RebirthSampleTests.SOURCE.names().backupRecord())).trim());
            List<String> wrong = new ArrayList<>();
            check(wrong, level, datWins, 9, 50, "the .dat's 9 replaces the chunk's own 50");
            check(wrong, level, chunkOnly, 40, Float.MAX_VALUE, "a chunk the .dat lacks keeps its own 40");
            check(wrong, level, prismSection, 30, 70, "a PRISM section that exists keeps its 30");
            check(wrong, level, prismStale, 0, 10, "a PRISM section without its exists flag, the simple value and the .dat are not read");
            helper.assertTrue(wrong.isEmpty(), "radiation: " + wrong);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            for (BlockPos pos : touched)
                for (int y = level.getMinBuildHeight() + 8; y < level.getMaxBuildHeight(); y += 16) RadiationSystemNT.setRadForCoord(level, pos.atY(y), 0);
            delete(world);
            delete(backup);
        }
        helper.succeed();
    }

    private static void check(List<String> wrong, ServerLevel level, BlockPos pos, float atLeast, float below, String what) {
        double rad = RadiationSystemNT.getRadForCoord(level, pos);
        if (rad < atLeast || rad >= below) wrong.add(what + " (" + rad + " at " + pos + ")");
    }

    /** After Rebirth's clear command its {@code .dat} stops reading chunks' own values, which unloaded chunks still hold. */
    static void suppressedChunkValues(GameTestHelper helper) {
        Path world = null;
        try {
            world = world("", true);
            TableCtx ctx = RebirthSampleTests.context(helper, world);
            new RebirthChunks().convert(ctx, "minecraft:overworld", chunk(FAR + 7, FAR, ",hfr_simple_radiation:60.0f"));
            helper.assertTrue(ctx.list("radiation").stream().noneMatch(r -> r.contains("value")), "no radiation is recorded: " + ctx.list("radiation"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
        }
        helper.succeed();
    }
}
