package com.hbm.gametest.portimport.modernized;

import com.hbm.portimport.Env;
import com.hbm.portimport.PortImport;
import com.hbm.portimport.PortImport.Run;
import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.engine.ImportState;
import com.hbm.portimport.engine.NbtDiff;
import com.hbm.portimport.engine.RegionIo;
import com.hbm.portimport.target.Continuum;
import com.hbm.portimport.toolkit.BlockTable;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.portimport.toolkit.TableSource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import dev.golem.core.registry.BlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * The real worlds Modernized's own server saved ({@code .port-import/fixtures/hbm_m_*_pristine}, found by walking up from
 * the run folder), each copied and imported, every converted block entity loaded and saved again by Continuum, and the
 * leftovers counted by kind and id into {@code .port-import/audit/modernized}. Registered only where the fixtures are.
 */
final class ModernizedFixtureWorlds {
    private static final Set<String> BE_KEYS = Set.of("id", "x", "y", "z", "keepPacked");

    private ModernizedFixtureWorlds() {}

    static @Nullable Path root() {
        for (Path p = Path.of("").toAbsolutePath(); p != null; p = p.getParent()) {
            Path fixtures = p.resolve(".port-import/fixtures");
            if (Files.isDirectory(fixtures)) return p.resolve(".port-import");
        }
        return null;
    }

    static void run(GameTestHelper helper) {
        Path root = root();
        helper.assertTrue(root != null, "the fixtures are where this test was registered");
        List<String> problems = new ArrayList<>();
        try (Stream<Path> list = Files.list(root.resolve("fixtures"))) {
            for (Path pristine : list.filter(p -> p.getFileName().toString().matches("hbm_m_.*_pristine")).sorted().toList())
                problems.addAll(world(helper, root, pristine));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        helper.assertTrue(problems.isEmpty(), "fixture worlds: " + problems);
        helper.succeed();
    }

    private static List<String> world(GameTestHelper helper, Path root, Path pristine) throws IOException {
        String name = pristine.getFileName().toString().replace("_pristine", "");
        Path world = Files.createTempDirectory("hbm-modernized-real").resolve(name);
        copy(pristine, world);
        List<String> problems = new ArrayList<>();
        TableSource source = (TableSource) PortImport.source("modernized");
        try {
            Run<TableCtx> run = PortImport.start(source, world, helper.getLevel().getServer(), new Env(id -> false, Map.of(), "test"));
            if (run == null) return List.of(name + " was not detected");
            while (!run.advance(helper.getLevel().getServer(), Long.MAX_VALUE)) {
                // one record at least per slice; the deadline never stops a slice early here
            }
            ImportState state = ImportState.read(world, source.names());
            if (state == null || !"done".equals(state.status())) problems.add(name + " finished " + (state == null ? null : state.status()));
            int[] checked = new int[2];
            Map<String, Integer> lost = new TreeMap<>();
            Map<Long, Map<BlockPos, CompoundTag>> placed = placed(pristine);
            for (Path file : RegionIo.regionFiles(world.resolve("region"))) {
                RegionIo.readOnly(file, (pos, chunk) -> {
                    if (chunk.toString().contains("hbm_m:")) problems.add(name + " chunk " + pos + " still names hbm_m");
                    placed.getOrDefault(pos.toLong(), Map.of()).forEach((at, portState) -> {
                        BlockTable.Result result = source.tables().blocks.convert(portState);
                        boolean stands = result.action() == BlockTable.Action.MAP || result.action() == BlockTable.Action.CORE;
                        String expected = stands ? result.state().getString("Name")
                                : result.action() == BlockTable.Action.REFUND ? "minecraft:chest" : "minecraft:air";
                        String got = ModernizedFixtures.stateAt(chunk, at).getString("Name");
                        if (!got.equals(expected)) problems.add(name + " " + portState + " at " + at.toShortString() + " is " + got + ", not " + expected);
                    });
                    for (Tag t : chunk.getList("block_entities", Tag.TAG_COMPOUND)) {
                        CompoundTag be = (CompoundTag) t;
                        if (!be.getString("id").startsWith("hbm:")) continue;
                        BlockPos at = new BlockPos(be.getInt("x"), be.getInt("y"), be.getInt("z"));
                        CompoundTag state2 = ModernizedFixtures.stateAt(chunk, at);
                        BlockEntity loaded = BlockEntities.load(at, Continuum.state(state2), be.copy(), helper.getLevel().registryAccess());
                        checked[0]++;
                        if (loaded == null) {
                            problems.add(name + " " + be.getString("id") + " at " + at.toShortString() + " does not load");
                            continue;
                        }
                        for (String path : NbtDiff.lost(be, BlockEntities.saveWithoutMetadata(loaded, helper.getLevel().registryAccess()), BE_KEYS).keySet())
                            lost.merge(be.getString("id") + " " + path, 1, Integer::sum);
                        checked[1]++;
                    }
                    return true;
                });
            }
            if (!lost.isEmpty()) problems.add(name + " round trip lost " + lost);
            audit(root, name, world, source, checked);
        } finally {
            Path record = world.resolve(source.names().backupRecord());
            if (Files.exists(record)) ModernizedFixtures.delete(world.resolveSibling(Files.readString(record).trim()));
            ModernizedFixtures.delete(world.getParent());
        }
        return problems;
    }

    /** The port states the pristine world holds where the fixture helper placed a block ({@code portfixture/all.tsv}), by chunk. */
    private static Map<Long, Map<BlockPos, CompoundTag>> placed(Path pristine) throws IOException {
        Map<Long, List<BlockPos>> wanted = new HashMap<>();
        Path manifest = pristine.resolve("portfixture/all.tsv");
        if (!Files.exists(manifest)) return Map.of();
        for (String line : Files.readAllLines(manifest)) {
            String[] r = line.split("	", -1);
            if (r[0].equals("x")) continue;
            BlockPos at = new BlockPos(Integer.parseInt(r[0]), Integer.parseInt(r[1]), Integer.parseInt(r[2]));
            wanted.computeIfAbsent(ChunkPos.asLong(at), k -> new ArrayList<>()).add(at);
        }
        Map<Long, Map<BlockPos, CompoundTag>> out = new HashMap<>();
        for (Path file : RegionIo.regionFiles(pristine.resolve("region"))) {
            RegionIo.readOnly(file, (pos, chunk) -> {
                for (BlockPos at : wanted.getOrDefault(pos.toLong(), List.of()))
                    out.computeIfAbsent(pos.toLong(), k -> new HashMap<>()).put(at, ModernizedFixtures.stateAt(chunk, at).copy());
                return true;
            });
        }
        return out;
    }

    /** The leftovers by kind and id, and the report, written for the audit. */
    private static void audit(Path root, String name, Path world, TableSource source, int[] checked) throws IOException {
        Map<String, Integer> counts = new TreeMap<>();
        Path leftovers = world.resolve(source.names().leftovers());
        if (Files.exists(leftovers)) {
            for (Tag t : AtomicNbt.readCompressed(leftovers).getList("records", Tag.TAG_COMPOUND)) {
                CompoundTag r = (CompoundTag) t;
                String key = r.getString("kind") + "\t" + r.getString("id");
                if (r.getString("kind").equals("block_entity_data") || r.getString("kind").equals("stack_data") || r.getString("kind").equals("entity_data"))
                    key += "\t" + String.join(",", new TreeSet<>(r.getCompound("nbt").getAllKeys()));
                else if (r.getString("where").contains("(")) key += "\t" + r.getString("where").replaceAll(".*slot \\S+ ", "");
                counts.merge(key, 1, Integer::sum);
            }
        }
        Path out = root.resolve("audit/modernized");
        Files.createDirectories(out);
        StringBuilder text = new StringBuilder("# kind\tid\tkeys\tcount; block entities round-tripped " + checked[1] + " of " + checked[0] + "\n");
        counts.forEach((k, v) -> text.append(k).append('\t').append(v).append('\n'));
        Files.writeString(out.resolve(name + "_parked.tsv"), text.toString());
        Files.copy(world.resolve(source.names().report()), out.resolve(name + "_report.txt"), StandardCopyOption.REPLACE_EXISTING);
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
