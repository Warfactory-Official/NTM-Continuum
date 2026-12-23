import dev.golem.harness.api.*;
import java.nio.file.Files;
import java.nio.file.Path;

/** A clean quit removes the graph session marker, and the next session does not check cells against blocks. */
public class GraphSessionClean implements Scenario {
    public void run(Client c) throws Exception {
        Path marker = Path.of("versions", c.node(), "runs", "harness", "saves", "harness", "hbm_graphs_in_use");
        Fixtures.platform(c, 0, 100, 0, 4);
        c.cmd("setblock 1 102 1 hbm:red_cable");
        c.waitServerTicks(10);
        Expect.that(Files.exists(marker), "the marker exists while graphs are in use: " + marker.toAbsolutePath());

        c.leaveWorld(60000);
        Expect.that(!Files.exists(marker), "a clean quit left the marker behind");

        c.joinWorld("harness", 120000);
        c.waitInWorld(120000);
        c.waitServerTicks(40);
        Expect.that(Files.exists(marker), "the marker is written again once graphs are in use");
        Expect.logClean(c, "ended without saving", 400);
        c.cmd("setblock 1 102 1 air");
    }
}
