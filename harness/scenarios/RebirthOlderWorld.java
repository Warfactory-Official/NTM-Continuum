import dev.golem.harness.api.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Worlds HBM-NTM: Rebirth 0.5.0beta saved ({@code REBIRTH_WORLD_OLDER}), and the same world opened once by 0.5.6beta
 * ({@code REBIRTH_WORLD_OLDER_UPGRADED}); copies of the pristine fixtures made by
 * {@code .port-import/audit/rebirth/prepare_worlds.py}. Both import: machines keep their stacks and energy, and the
 * 0.5.0-only fan is 1.7's fan (0.5.6 removed it from the upgraded copy). 1.20.1 Forge.
 */
@Runs(on = "1.20.1-forge", env = {"REBIRTH_WORLD_OLDER", "REBIRTH_WORLD_OLDER_UPGRADED"}, tags = "import")
public class RebirthOlderWorld implements Scenario {
    public void run(Client c) throws Exception {
        check(c, "REBIRTH_WORLD_OLDER", "rebirth_older");
        check(c, "REBIRTH_WORLD_OLDER_UPGRADED", "rebirth_older_upgraded");
        c.leaveWorld(60000);
        c.joinWorld("harness", 180000);
        c.waitInWorld(180000);
    }

    private static void check(Client c, String env, String name) throws Exception {
        c.leaveWorld(60000);
        Path world = Path.of("versions/1.20.1-forge/runs/harness/saves").resolve(name);
        if (Files.exists(world)) delete(world);
        copy(Path.of(System.getenv(env)), world);
        c.markLog();
        c.joinWorld(name, 300000);
        c.waitInWorld(300000);
        for (int i = 0; i < 120 && c.logSinceMark("Rebirth import done").isEmpty(); i++) c.waitTicks(10);
        List<String> done = c.logSinceMark("Rebirth import done");
        Expect.that(done.size() == 1, name + " was imported once");
        System.out.println(done.get(0));
        String burner = c.blockEntity(20, -60, 20).toString();
        Expect.that(c.block(20, -60, 20).toString().contains("hbm:machine_wood_burner") && burner.contains("power"), name + ": the wood burner: " + burner);
        String press = c.blockEntity(50, -60, 50).toString();
        Expect.that(c.block(50, -60, 50).toString().contains("hbm:machine_press") && press.contains("hbm:"), name + ": the press keeps its stacks: " + press);
        // 0.5.6 dropped the fan block when it opened the 0.5.0 world
        String fan = name.endsWith("upgraded") ? "minecraft:air" : "hbm:fan";
        Expect.that(c.block(-30, -60, -20).toString().contains(fan), name + ": the 0.5.0-only fan is " + fan + ": " + c.block(-30, -60, -20));
        Expect.logCleanSinceMark(c, "/(ERROR|WARN)[]].*(Failed to load|Skipping BlockEntity|invalid item|Tried to load)");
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
}
