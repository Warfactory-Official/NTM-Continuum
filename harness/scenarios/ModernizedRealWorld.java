import dev.golem.harness.api.*;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * The rest of Modernized's own saves under {@code MODERNIZED_FIXTURES}, each copied and joined: the item, entity and
 * player worlds, generated terrain with its structures, and a 0.2.0 world before and after 0.2.1 opened it. Each import
 * finishes once with what that world holds converted. 1.20.1 Forge only.
 */
@Runs(on = "1.20.1-forge", env = "MODERNIZED_FIXTURES", tags = "import")
public class ModernizedRealWorld implements Scenario {
    /** Fixture, and what its summary must say. */
    private static final Map<String, List<String>> WORLDS = Map.of(
            "hbm_m_items", List.of("stacks converted 5705", "stacks parked 438"),
            "hbm_m_entities", List.of("entities converted 54", "living props converted 3", "effects converted 6"),
            "hbm_m_player", List.of("players converted 2", "player radiation converted 2"),
            "hbm_m_terrain", List.of("crates filled from their loot table 10", "multiblock cells blocked 0"),
            // 1.7's excavator reaches 66 cells into the ground below the port's machine
            "hbm_m_older", List.of("multiblock cells blocked 66", "multiblocks rebuilt 34", "chunk radiation set 50"),
            "hbm_m_older_upgraded", List.of("multiblock cells blocked 66", "multiblocks rebuilt 34", "chunk radiation set 66"));

    public void run(Client c) throws Exception {
        for (Map.Entry<String, List<String>> e : WORLDS.entrySet()) {
            c.leaveWorld(60000);
            String name = "mod_" + e.getKey().substring("hbm_m_".length());
            Path world = Path.of("versions/1.20.1-forge/runs/harness/saves", name);
            if (Files.exists(world)) delete(world);
            copy(Path.of(System.getenv("MODERNIZED_FIXTURES"), e.getKey() + "_pristine"), world);
            allowCommands(world);
            c.markLog();
            c.joinWorld(name, 300000);
            c.waitInWorld(300000);
            for (int i = 0; i < 240 && c.logSinceMark("Modernized import done").isEmpty(); i++) c.waitTicks(10);
            List<String> done = c.logSinceMark("Modernized import done");
            Expect.that(done.size() == 1, name + " imported once");
            String summary = done.get(done.size() - 1);
            System.out.println(name + ": " + summary);
            for (String expected : e.getValue()) Expect.that(summary.contains(expected), name + " " + expected + ": " + summary);
            c.waitTicks(40);
            c.screenshot(name);
        }
        c.leaveWorld(60000);
        c.joinWorld("harness", 180000);
        c.waitInWorld(180000);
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

    private static void delete(Path root) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            for (Path p : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
        }
    }

    /** Turns on cheats in a copied server save, which has none: the byte tag {@code allowCommands} in level.dat. */
    private static void allowCommands(Path world) throws IOException {
        Path file = world.resolve("level.dat");
        byte[] raw;
        try (InputStream in = new GZIPInputStream(Files.newInputStream(file))) {
            raw = in.readAllBytes();
        }
        byte[] key = "allowCommands".getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i + 3 + key.length < raw.length; i++) {
            if (raw[i] != 1 || raw[i + 1] != 0 || raw[i + 2] != key.length) continue;
            if (!Arrays.equals(Arrays.copyOfRange(raw, i + 3, i + 3 + key.length), key)) continue;
            raw[i + 3 + key.length] = 1;
            try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(file))) {
                out.write(raw);
            }
            return;
        }
        throw new IOException("no allowCommands in " + file);
    }
}
