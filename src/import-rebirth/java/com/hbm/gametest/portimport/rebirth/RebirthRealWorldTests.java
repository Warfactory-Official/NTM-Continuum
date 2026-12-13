package com.hbm.gametest.portimport.rebirth;

import com.hbm.portimport.Names;
import com.hbm.portimport.PortImport;
import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.engine.ImportState;
import com.hbm.portimport.engine.RegionIo;
import com.hbm.portimport.toolkit.TableCtx;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFile;

/**
 * The worlds Rebirth's own server saved, imported without being played: each world named in {@code rebirth-worlds.txt}
 * in the game folder (a copy, never a pristine fixture; {@code audit=<folder>} names where the parked records go) is
 * converted, then no Rebirth id may be left in its regions and every parked record is written out by kind and id.
 * Without the file the test has nothing to do.
 */
final class RebirthRealWorldTests {
    private RebirthRealWorldTests() {}

    static void realWorlds(GameTestHelper helper) {
        Path list = Path.of("rebirth-worlds.txt");
        if (!Files.isRegularFile(list)) {
            helper.succeed();
            return;
        }
        MinecraftServer server = helper.getLevel().getServer();
        List<String> problems = new ArrayList<>();
        try {
            Path audit = null;
            List<Path> worlds = new ArrayList<>();
            for (String line : Files.readAllLines(list)) {
                if (line.isBlank() || line.startsWith("#")) continue;
                if (line.startsWith("audit=")) audit = Path.of(line.substring(6).trim());
                else worlds.add(Path.of(line.trim()));
            }
            for (Path source : worlds) {
                Path world = Files.createTempDirectory("hbm-rebirth-real").resolve(source.getFileName().toString());
                copy(source, world);
                Names names = RebirthSampleTests.SOURCE.names();
                PortImport.Run<TableCtx> run = PortImport.start(RebirthSampleTests.SOURCE, world, server, RebirthWorldTests.GONE);
                if (run == null) {
                    problems.add(source.getFileName() + " was not imported");
                    continue;
                }
                while (!run.advance(server, Long.MAX_VALUE)) {
                    // one record at least per slice
                }
                ImportState state = ImportState.read(world, names);
                if (state == null || !"done".equals(state.status())) problems.add(source.getFileName() + " is not done");
                List<String> left = mentions(world);
                if (!left.isEmpty()) problems.add(source.getFileName() + ": " + left.size() + " chunk(s) still name Rebirth ids, e.g. " + left.subList(0, Math.min(5, left.size())));
                if (audit != null) dump(world, names, audit.resolve(source.getFileName().toString()));
                Path backup = world.resolveSibling(Files.readString(world.resolve(names.backupRecord())).trim());
                RebirthWorldTests.delete(backup);
                RebirthWorldTests.delete(world.getParent());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        helper.assertTrue(problems.isEmpty(), problems.toString());
        helper.succeed();
    }

    /** Region and entity chunks that still name a Rebirth id anywhere. */
    private static List<String> mentions(Path world) throws IOException {
        List<String> left = new ArrayList<>();
        for (String folder : List.of("region", "entities")) {
            Path dir = world.resolve(folder);
            if (!Files.isDirectory(dir)) continue;
            for (Path file : RegionIo.regionFiles(dir)) {
                try (RegionFile region = RegionIo.open(file)) {
                    for (ChunkPos pos : RegionIo.chunks(region, file)) {
                        CompoundTag chunk = RegionIo.read(region, pos);
                        String text = chunk == null ? "" : chunk.toString();
                        int at = text.indexOf("hbm_ntm_rebirth:");
                        if (at >= 0) left.add(folder + " " + pos + ": " + text.substring(Math.max(0, at - 150), Math.min(text.length(), at + 80)));
                    }
                }
            }
        }
        return left;
    }

    /** {@code <folder>/parked.tsv} (kind, id, where, data) and {@code counts.tsv}, plus the import report. */
    private static void dump(Path world, Names names, Path folder) throws IOException {
        Files.createDirectories(folder);
        List<String> lines = new ArrayList<>();
        Map<String, Integer> counts = new TreeMap<>();
        CompoundTag leftovers = AtomicNbt.readCompressed(world.resolve(names.leftovers()));
        for (Tag t : leftovers.getList("records", Tag.TAG_COMPOUND)) {
            CompoundTag r = (CompoundTag) t;
            String data = r.contains("nbt") ? r.get("nbt").toString() : "";
            if (data.length() > 300) data = data.substring(0, 300) + "...";
            lines.add(r.getString("kind") + "\t" + r.getString("id") + "\t" + r.getString("where") + "\t" + data.replace('\t', ' ').replace('\n', ' '));
            counts.merge(r.getString("kind") + "\t" + r.getString("id"), 1, Integer::sum);
        }
        Files.write(folder.resolve("parked.tsv"), lines);
        List<String> summary = new ArrayList<>();
        counts.forEach((k, v) -> summary.add(v + "\t" + k));
        Files.write(folder.resolve("counts.tsv"), summary);
        Files.copy(world.resolve(names.report()), folder.resolve("report.txt"), StandardCopyOption.REPLACE_EXISTING);
    }

    private static void copy(Path from, Path to) throws IOException {
        try (Stream<Path> files = Files.walk(from)) {
            for (Path p : files.toList()) {
                if (p.getFileName().toString().equals("session.lock")) continue;
                Path target = to.resolve(from.relativize(p).toString());
                if (Files.isDirectory(p)) Files.createDirectories(target);
                else Files.copy(p, target);
            }
        }
    }
}
