package com.hbm.gametest.portimport.reinhardt;

import com.hbm.Constants;
import com.hbm.portimport.Env;
import com.hbm.portimport.PortImport;
import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.engine.Dimensions;
import com.hbm.portimport.engine.NbtDiff;
import com.hbm.portimport.engine.PackedSection;
import com.hbm.portimport.engine.Parking;
import com.hbm.portimport.engine.RegionIo;
import com.hbm.portimport.target.Continuum;
import com.hbm.portimport.toolkit.TableCtx;
import dev.golem.core.gametest.GameTests;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Copies of the port's own worlds, converted file by file the way a server start converts them (the live phase is the
 * harness's), then read back: no port id is left in any chunk, entity or player file, and every converted block entity
 * survives Continuum's own load and save with nothing dropped. Runs when {@code HBM_REINHARDT_WORLDS} names a folder of
 * world copies; writes per world a round-trip and a leftovers summary to {@code HBM_REINHARDT_AUDIT}.
 */
public final class ReinhardtFixtureGameTests {
    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    private static final Env GONE = new Env(id -> false, Map.of(), "test");
    private static final Set<String> FRAME = Set.of("x", "y", "z", "id", "components");

    static {
        TESTS.function("reinhardtimport_fixture_worlds", 20, () -> ReinhardtFixtureGameTests::fixtureWorlds);
    }

    private ReinhardtFixtureGameTests() {}

    public static void fixtureWorlds(GameTestHelper helper) {
        String folder = System.getenv("HBM_REINHARDT_WORLDS");
        if (folder == null || folder.isEmpty()) {
            helper.succeed();
            return;
        }
        Path audit = Path.of(System.getenv().getOrDefault("HBM_REINHARDT_AUDIT", folder));
        List<String> problems = new ArrayList<>();
        String before = System.getProperty("hbm.portimport.without");
        // without NTM: Space the space content is parked, as a player converting without it would choose
        System.setProperty("hbm.portimport.without", "ntmspace");
        try (Stream<Path> list = Files.list(Path.of(folder))) {
            for (Path world : list.filter(p -> Files.isRegularFile(p.resolve("level.dat"))).sorted().toList())
                problems.addAll(check(helper, world, audit));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            if (before == null) System.clearProperty("hbm.portimport.without");
            else System.setProperty("hbm.portimport.without", before);
        }
        try {
            Files.createDirectories(audit);
            Files.write(audit.resolve("problems.txt"), problems);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (!problems.isEmpty()) helper.fail(problems.size() + " problem(s): " + String.join("; ", problems.subList(0, Math.min(15, problems.size()))));
        helper.succeed();
    }

    private static List<String> check(GameTestHelper helper, Path world, Path audit) throws IOException {
        String name = world.getFileName().toString();
        List<String> problems = new ArrayList<>();
        PortImport.Run<TableCtx> run = PortImport.start(ReinhardtImportGameTests.source(), world, helper.getLevel().getServer(), GONE);
        if (run == null) {
            problems.add(name + ": not converted");
            return problems;
        }
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        Map<String, Integer> lost = new TreeMap<>();
        Map<String, Integer> loaded = new TreeMap<>();
        Map<String, Integer> entities = new TreeMap<>();
        boolean space = ReinhardtImportGameTests.source().addons().stream().anyMatch(a -> a.modId().equals("ntmspace"));
        for (Map.Entry<String, Path> dim : Dimensions.all(world).entrySet()) {
            // without NTM: Space a body stays in the port's shape on purpose
            if (!space && dim.getKey().startsWith("reinhardtshbm:")) continue;
            for (Path file : RegionIo.regionFiles(dim.getValue().resolve("region"))) {
                RegionIo.readOnly(file, (pos, chunk) -> {
                    String left = firstMention(chunk, "");
                    if (left != null) problems.add(name + " " + dim.getKey() + " chunk " + pos + " still names the port at " + left);
                    Map<Long, CompoundTag> states = states(chunk);
                    for (Tag t : chunk.getList("block_entities", Tag.TAG_COMPOUND)) {
                        CompoundTag be = (CompoundTag) t;
                        BlockPos at = new BlockPos(be.getInt("x"), be.getInt("y"), be.getInt("z"));
                        CompoundTag state = states.get(at.asLong());
                        String id = be.getString("id");
                        if (state == null || !id.startsWith("hbm:") && !id.startsWith("ntmspace:")) continue;
                        try {
                            BlockEntity loadedBe = BlockEntity.loadStatic(at, Continuum.state(state), be, registries);
                            if (loadedBe == null) {
                                problems.add(name + " " + id + " at " + at.toShortString() + " does not load");
                                continue;
                            }
                            CompoundTag again = loadedBe.saveWithFullMetadata(registries);
                            loaded.merge(id, 1, Integer::sum);
                            for (String path : NbtDiff.lost(be, again, FRAME).keySet()) lost.merge(id + " " + path, 1, Integer::sum);
                        } catch (RuntimeException e) {
                            problems.add(name + " " + id + " at " + at.toShortString() + ": " + e);
                        }
                    }
                    return true;
                });
            }
            for (Path file : RegionIo.regionFiles(dim.getValue().resolve("entities"))) {
                RegionIo.readOnly(file, (pos, chunk) -> {
                    String left = firstMention(chunk, "");
                    if (left != null) problems.add(name + " " + dim.getKey() + " entities " + pos + " still name the port at " + left);
                    for (Tag t : chunk.getList("Entities", Tag.TAG_COMPOUND)) entityRoundTrip(helper, (CompoundTag) t, entities);
                    return true;
                });
            }
        }
        Path players = world.resolve("playerdata");
        if (Files.isDirectory(players)) {
            try (Stream<Path> files = Files.list(players)) {
                for (Path p : files.filter(f -> f.toString().endsWith(".dat")).toList())
                {
                    String left = firstMention(AtomicNbt.readCompressed(p), "");
                    if (left != null) problems.add(name + " " + p.getFileName() + " still names the port at " + left);
                }
            }
        }
        for (Map.Entry<String, Integer> e : lost.entrySet()) problems.add(name + " round trip drops " + e.getKey() + " x" + e.getValue());
        write(audit, world, loaded, lost);
        List<String> lines = new ArrayList<>();
        lines.add("# converted entities loaded by Continuum, then what its own save dropped (by entity id and path)");
        entities.forEach((key, n) -> lines.add(key + "	" + n));
        Files.write(audit.resolve(name + "_entities.tsv"), lines);
        return problems;
    }

    /** Keys every entity saves that say nothing of its kind. */
    private static final Set<String> ENTITY_FRAME = Set.of("id", "UUID", "Pos", "Motion", "Rotation", "FallDistance", "Fire", "Air",
            "OnGround", "Invulnerable", "PortalCooldown", "NoGravity", "Silent", "Glowing", "TicksFrozen", "HasVisualFire", "Passengers",
            "CustomName", "CustomNameVisible", "Tags", "fall_distance");

    /** Loads a converted entity of Continuum's into the test level without adding it, and counts what its save drops. */
    private static void entityRoundTrip(GameTestHelper helper, CompoundTag tag, Map<String, Integer> out) {
        String id = tag.getString("id");
        if (!id.startsWith("hbm:") && !id.startsWith("ntmspace:")) return;
        try {
            Entity entity = EntityType.create(tag, helper.getLevel()).orElse(null);
            if (entity == null) {
                out.merge(id + "	does not load", 1, Integer::sum);
                return;
            }
            CompoundTag again = entity.saveWithoutId(new CompoundTag());
            out.merge(id + "	loaded", 1, Integer::sum);
            for (String path : NbtDiff.lost(tag, again, ENTITY_FRAME).keySet()) out.merge(id + "	" + path, 1, Integer::sum);
        } catch (RuntimeException e) {
            out.merge(id + "	throws " + e.getClass().getSimpleName(), 1, Integer::sum);
        }
    }

    /** The path of the first string or key naming the port, or null. */
    static String firstMention(Tag tag, String path) {
        if (tag instanceof StringTag s && s.getAsString().startsWith("reinhardtshbm:")) return path + "=" + s.getAsString();
        if (tag instanceof CompoundTag c) {
            for (String key : c.getAllKeys()) {
                if (key.startsWith("reinhardtshbm:")) return path + "." + key;
                String found = firstMention(c.get(key), path + "." + key);
                if (found != null) return found;
            }
        } else if (tag instanceof ListTag l) {
            for (int i = 0; i < l.size(); i++) {
                String found = firstMention(l.get(i), path + "[" + i + "]");
                if (found != null) return found;
            }
        }
        return null;
    }

    /** The converted block state at every block-entity position of a chunk. */
    private static Map<Long, CompoundTag> states(CompoundTag chunk) {
        Map<Long, CompoundTag> out = new HashMap<>();
        int cx = chunk.getInt("xPos"), cz = chunk.getInt("zPos");
        Map<Integer, CompoundTag> bySection = new HashMap<>();
        for (Tag t : chunk.getList("sections", Tag.TAG_COMPOUND)) bySection.put((int) ((CompoundTag) t).getByte("Y"), (CompoundTag) t);
        for (Tag t : chunk.getList("block_entities", Tag.TAG_COMPOUND)) {
            CompoundTag be = (CompoundTag) t;
            int x = be.getInt("x"), y = be.getInt("y"), z = be.getInt("z");
            CompoundTag section = bySection.get(y >> 4);
            if (section == null || !section.contains("block_states")) continue;
            CompoundTag blockStates = section.getCompound("block_states");
            ListTag palette = blockStates.getList("palette", Tag.TAG_COMPOUND);
            int index = palette.size() == 1 ? 0 : new PackedSection(blockStates).index[PackedSection.indexOf(x, y, z)];
            out.put(BlockPos.asLong(x, y, z), palette.getCompound(index));
        }
        return out;
    }

    /** {@code <world>_roundtrip.tsv}: converted block entities by type and what a load and save drops; {@code <world>_parked.tsv}: leftovers by kind and id. */
    private static void write(Path audit, Path dir, Map<String, Integer> loaded, Map<String, Integer> lost) throws IOException {
        String world = dir.getFileName().toString();
        Files.createDirectories(audit);
        List<String> lines = new ArrayList<>();
        lines.add("# block entities loaded by Continuum after conversion, then what its own save dropped");
        loaded.forEach((id, n) -> lines.add("loaded\t" + id + "\t" + n));
        lost.forEach((path, n) -> lines.add("dropped\t" + path + "\t" + n));
        Files.write(audit.resolve(world + "_roundtrip.tsv"), lines);
        Map<String, Integer> parked = new TreeMap<>();
        Map<String, String> sample = new TreeMap<>();
        // the leftovers file and the shards a live phase has not merged yet
        for (Tag t : new Parking(dir, ReinhardtImportGameTests.source().names()).records()) {
            CompoundTag r = (CompoundTag) t;
            String key = r.getString("kind") + "\t" + r.getString("id");
            parked.merge(key, 1, Integer::sum);
            sample.putIfAbsent(key, r.getString("where") + (r.contains("nbt") ? " " + keys(r.get("nbt")) : ""));
        }
        List<String> out = new ArrayList<>();
        out.add("# kind\tid\tcount\tfirst place (and its keys)");
        parked.forEach((key, n) -> out.add(key + "\t" + n + "\t" + sample.get(key)));
        Files.write(audit.resolve(world + "_parked.tsv"), out);
    }

    private static String keys(Tag nbt) {
        if (!(nbt instanceof CompoundTag tag)) return "";
        String all = String.join(",", new TreeSet<>(tag.getAllKeys()));
        return all.length() > 300 ? all.substring(0, 300) + "..." : all;
    }
}
