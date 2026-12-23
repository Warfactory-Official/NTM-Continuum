import dev.golem.harness.api.*;

/** Part 2 of the ghost-cell check, after the kill and a restart: the cells left in the save are dropped. */
@Runs(manual = "part 2 of 2, after GraphGhostKill1", keepState = true)
public class GraphGhostKill2 implements Scenario {
    static final int[][] CELLS = {{0, 0}, {3, 0}, {6, 0}, {0, 4}, {1, 4}, {2, 4}};

    public void run(Client c) throws Exception {
        c.waitServerTicks(40);
        for (int[] p : CELLS) System.out.println("block " + c.block(p[0], 102, p[1]).get("block"));
        for (int[] p : CELLS) Expect.block(c, p[0], 102, p[1], "minecraft:air");
        Expect.logMatches(c, "Dropped [0-9]+ network cell.s. with no block", 4000);
    }
}
