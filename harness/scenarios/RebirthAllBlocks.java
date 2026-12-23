import dev.golem.harness.api.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Every HBM-NTM: Rebirth block in every state, each block entity filled ({@code REBIRTH_WORLD_ALL}: a copy of
 * {@code hbm_ntm_rebirth_all_pristine} with commands allowed). The world loads in Continuum after the import with no
 * block entity or item refused at load, and the import reports what it parked. 1.20.1 Forge.
 */
@Runs(on = "1.20.1-forge", env = "REBIRTH_WORLD_ALL", tags = "import")
public class RebirthAllBlocks implements Scenario {
    public void run(Client c) throws Exception {
        c.leaveWorld(60000);
        Path saves = Path.of("versions/1.20.1-forge/runs/harness/saves");
        Path world = saves.resolve("rebirth_all");
        if (Files.exists(world)) delete(world);
        copy(Path.of(System.getenv("REBIRTH_WORLD_ALL")), world);
        c.markLog();
        c.joinWorld("rebirth_all", 600000);
        c.waitInWorld(600000);
        c.waitTicks(40);
        for (int i = 0; i < 120 && c.logSinceMark("Rebirth import done").isEmpty(); i++) c.waitTicks(10);
        List<String> done = c.logSinceMark("Rebirth import done");
        Expect.that(done.size() == 1, "this join imported the world once");
        System.out.println(done.get(0));
        // Rebirth builds multiblocks on placement, so this world holds lone cores, 3 blocks apart: their cells are rebuilt
        // where the grid leaves room, and the large ones overlap their neighbours (counted as blocked, never overwritten)
        Expect.that(!done.get(0).contains("multiblock cells placed 0,"), "the lone multiblock cores were rebuilt: " + done.get(0));
        // the grid starts at (2000, -60, 0), 3 apart: the first rows are anvils, the last block entities machines
        c.cmd("gamemode spectator");
        c.teleport(2030.5, -50, -8.5);
        c.lookAt(2030.5, -60, 10.5);
        c.waitTicks(60);
        c.screenshot("rebirth-all-blocks");
        Expect.logCleanSinceMark(c, "/(ERROR|WARN)[]].*(Failed to load|Skipping BlockEntity|Unknown structure|invalid item|Tried to load)");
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
}
