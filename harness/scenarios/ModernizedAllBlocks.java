import dev.golem.harness.api.*;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Every block Modernized 0.2.1 registers, in every state family, saved by its own server ({@code hbm_m_all_pristine} under
 * {@code MODERNIZED_FIXTURES}, copied to {@code mod_all}): the import finishes, cells are left out only where 1.7's footprint
 * meets a neighbour, every machine stands as the table says and a converted machine's screen opens. 1.20.1 Forge only.
 */
@Runs(on = "1.20.1-forge", env = "MODERNIZED_FIXTURES", tags = "import")
public class ModernizedAllBlocks implements Scenario {
    public void run(Client c) throws Exception {
        c.leaveWorld(60000);
        Path world = Path.of("versions/1.20.1-forge/runs/harness/saves/mod_all");
        if (Files.exists(world)) delete(world);
        copy(Path.of(System.getenv("MODERNIZED_FIXTURES"), "hbm_m_all_pristine"), world);
        allowCommands(world);
        c.markLog();
        c.joinWorld("mod_all", 300000);
        c.waitInWorld(300000);
        for (int i = 0; i < 240 && c.logSinceMark("Modernized import done").isEmpty(); i++) c.waitTicks(10);
        List<String> done = c.logSinceMark("Modernized import done");
        Expect.that(done.size() == 1, "this join imported the world once");
        String summary = done.get(done.size() - 1);
        System.out.println(summary);
        Expect.that(summary.contains("multiblocks rebuilt 376"), "multiblocks rebuilt: " + summary);
        // Cells are left out only where 1.7's footprint meets a neighbour in the 3-apart plain grid (z < 144, a port block
        // that is a 1.7 multiblock core) or the ground under 1.7's excavator; the 30-apart structures stand whole.
        for (String line : Files.readAllLines(world.resolve("hbm_modernized_import_report.txt"))) {
            if (!line.contains("blocked by other blocks")) continue;
            String[] at = line.substring(line.indexOf(" at ") + 4, line.indexOf(": ", line.indexOf(" at "))).split(", ");
            Expect.that(Integer.parseInt(at[2]) < 144 || line.contains("hbm:machine_excavator"), "only the plain grid and excavators: " + line);
        }

        // The machines from z 264 on, far enough that the plain grid (z <= 120) is not ticked: its charges, bombs and
        // lava set each other off once it ticks (the fixture was never ticked). The GameTest checks the grid's files.
        List<String[]> table = new ArrayList<>();
        for (String line : Files.readAllLines(Path.of("src/import-modernized/resources/hbm_portimport/modernized/blocks.tsv"))) {
            String[] r = line.split("\t", -1);
            if (r.length >= 4 && !line.startsWith("#") && !r[0].equals("port_id")) table.add(r);
        }
        Map<Integer, List<String[]>> rows = new TreeMap<>();
        for (String line : Files.readAllLines(world.resolve("portfixture/all.tsv"))) {
            String[] r = line.split("\t", -1);
            if (!r[0].equals("x") && Integer.parseInt(r[2]) >= 264) rows.computeIfAbsent(Integer.parseInt(r[2]), k -> new ArrayList<>()).add(r);
        }
        int checked = 0;
        for (Map.Entry<Integer, List<String[]>> row : rows.entrySet()) {
            for (int x : new int[]{2120, 2360}) {
                c.teleport(x + 0.5, -30, row.getKey() + 0.5);
                c.waitTicks(30);
                for (String[] r : row.getValue()) {
                    int bx = Integer.parseInt(r[0]);
                    if (Math.abs(bx - x) > 120) continue;
                    String expected = expected(table, r[3]);
                    String got = c.block(bx, Integer.parseInt(r[1]), row.getKey()).get("block").getAsString();
                    Expect.that(got.equals(expected), r[3] + " at " + bx + "," + row.getKey() + " is " + got + ", not " + expected);
                    checked++;
                }
            }
        }
        Expect.that(checked > 200, "machines checked: " + checked);
        // a converted machine with stacks and charge opens its screen
        c.teleport(2015.5, -50, 330.5);
        c.waitTicks(40);
        Expect.that(c.blockEntity(2015, -60, 324).toString().contains("power"), "the derrick keeps its charge: " + c.blockEntity(2015, -60, 324));
        c.teleport(2015.5, -59, 328.5);
        c.waitTicks(20);
        Fixtures.interact(c, 2015, -59, 325);
        c.waitTicks(10);
        Expect.that(c.screen().get("open").getAsBoolean(), "the derrick's screen opens: " + c.screen());
        c.screenshot("derrick");
        c.key("escape");
        c.lookAt(2060, -60, 300);
        c.screenshot("multiblocks");
        c.markLog();
        c.leaveWorld(60000);
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]].*(hbm|portimport|Skipping|invalid item)");
        c.joinWorld("harness", 180000);
        c.waitInWorld(180000);
    }

    /** The block the table turns a port state such as {@code hbm_m:x[a=b]} into, by the first row whose state matches. */
    private static String expected(List<String[]> table, String portState) {
        int open = portState.indexOf('[');
        String id = open < 0 ? portState : portState.substring(0, open);
        List<String> props = open < 0 ? List.of() : List.of(portState.substring(open + 1, portState.length() - 1).split(","));
        for (String[] r : table) {
            if (!r[0].equals(id)) continue;
            if (!r[1].isEmpty() && !r[1].equals("*") && !props.containsAll(List.of(r[1].split(",")))) continue;
            return r[2].equals("map") || r[2].equals("core") ? r[3] : "minecraft:air";
        }
        return "no table row";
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
