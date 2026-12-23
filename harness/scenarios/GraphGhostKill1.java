import dev.golem.harness.api.*;

/** Part 1 of the ghost-cell check: cables saved by leaving the world, then removed without a full save. Kill the client afterwards. */
@Runs(manual = "part 1 of 2: kill the client after it, start it again, then GraphGhostKill2")
public class GraphGhostKill1 implements Scenario {
    static final int[][] CELLS = {{0, 0}, {3, 0}, {6, 0}, {0, 4}, {1, 4}, {2, 4}};

    public void run(Client c) throws Exception {
        Fixtures.platform(c, 0, 100, 0, 8);
        for (int[] p : CELLS) c.cmd("setblock " + p[0] + " 102 " + p[1] + " hbm:red_cable");
        c.waitServerTicks(20);
        c.leaveWorld(60000);
        c.joinWorld("harness", 120000);
        c.waitInWorld(120000);
        c.waitServerTicks(40);
        for (int[] p : CELLS) c.cmd("setblock " + p[0] + " 102 " + p[1] + " air");
        c.waitServerTicks(400);
    }
}
