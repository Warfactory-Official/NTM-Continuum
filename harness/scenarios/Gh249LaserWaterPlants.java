import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 249: the mining laser walls its pit like 1.7, which turns every liquid next to the block it mined into a
 * barricade. Kelp and seagrass are water to 1.7 code, so they are walled too instead of staying in the wall. The laser
 * hangs from a ceiling over a pool whose seabed reaches into the pit's top layer.
 */
public final class Gh249LaserWaterPlants implements Scenario {

    private static final int X = 2100, Y = 100, Z = 2100;
    /** The seabed layer the 3x3 pit cuts through, with water and plants around it. */
    private static final int L = Y + 3;

    private static void check(List<String> fails, boolean ok, String message) {
        if (!ok) fails.add(message);
    }

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        List<String> fails = new ArrayList<>();
        Fixtures.platform(c, X, Y, Z, 10);
        c.cmd("time set 6000");
        c.markLog();
        Fixtures.fill(c, X - 5, Y + 1, Z - 5, X + 5, L + 1, Z + 5, "minecraft:stone");
        Fixtures.fill(c, X - 4, L, Z - 4, X + 4, L + 1, Z + 4, "minecraft:water");
        Fixtures.fill(c, X - 1, L, Z - 1, X + 1, L, Z + 1, "minecraft:dirt");
        Fixtures.setBlock(c, X + 2, L, Z, "minecraft:kelp_plant");
        Fixtures.setBlock(c, X + 2, L + 1, Z, "minecraft:kelp");
        Fixtures.setBlock(c, X - 2, L, Z, "minecraft:seagrass");
        Fixtures.setBlock(c, X, L, Z + 2, "minecraft:tall_seagrass[half=lower]");
        Fixtures.setBlock(c, X, L + 1, Z + 2, "minecraft:tall_seagrass[half=upper]");
        Fixtures.setBlock(c, X + 2, L, Z + 1, "minecraft:seagrass");
        c.waitTicks(4);
        check(fails, c.block(X + 2, L, Z).toString().contains("kelp"), "the kelp stands: " + c.block(X + 2, L, Z));

        int ceiling = Y + 14;
        Fixtures.setBlock(c, X, ceiling, Z, "minecraft:stone");
        Fixtures.setBlock(c, X + 3, Y + 8, Z, "minecraft:glass");
        Fixtures.giveOnly(c, "hbm:machine_mining_laser", 1);
        c.teleport(X + 3.5, Y + 9, Z + 0.5);
        c.waitTicks(2);
        c.lookAt(X + 0.5, ceiling + 0.01, Z + 0.5);
        Fixtures.waitForTarget(c, X, ceiling, Z);
        c.use(2);
        c.waitTicks(5);
        int core = -1;
        for (int y = ceiling - 4; y < ceiling; y++) {
            if (c.block(X, y, Z).toString().contains("TileEntityMachineMiningLaser")) core = y;
        }
        check(fails, core > 0, "the laser was placed under the ceiling");
        if (core > 0) {
            c.cmd("data merge block " + X + " " + core + " " + Z + " {isOn:1b,power:100000000L}");
            Fixtures.setBlock(c, X + 7, Y + 8, Z - 8, "minecraft:glass");
            c.teleport(X + 7.5, Y + 9, Z - 7.5);
            c.waitTicks(2);
            c.lookAt(X + 0.5, L, Z + 0.5);
            c.waitTicks(5);
            c.screenshot("01-before");
            // 9 dirt blocks at 7.5 cycles each plus the air layers above
            for (int t = 0; t < 120 && c.block(X, L, Z).toString().contains("dirt"); t++) c.waitServerTicks(5);
            c.waitServerTicks(40);
            System.out.println("[Gh249] laser: " + c.blockEntity(X, core, Z).get("nbt"));
            c.cmd("data merge block " + X + " " + core + " " + Z + " {isOn:0b}");
            c.waitTicks(4);
            c.screenshot("02-walled");

            String[][] walls = {
                    {"" + (X + 2), "" + Z, "kelp"}, {"" + (X - 2), "" + Z, "seagrass"},
                    {"" + X, "" + (Z + 2), "tall seagrass"}, {"" + (X + 2), "" + (Z + 1), "seagrass"},
                    {"" + X, "" + (Z - 2), "water"}};
            for (String[] w : walls) {
                JsonObject at = c.block(Integer.parseInt(w[0]), L, Integer.parseInt(w[1]));
                System.out.println("[Gh249] wall cell that held " + w[2] + ": " + at.get("block"));
                check(fails, at.get("block").getAsString().equals("hbm:barricade"),
                        "the " + w[2] + " beside the pit became a barricade: " + at.get("block"));
            }
            check(fails, !c.block(X, L, Z).get("block").getAsString().equals("minecraft:dirt"), "the pit's top layer was mined");
        }

        c.cmd("fill " + (X - 5) + " " + (Y + 1) + " " + (Z - 5) + " " + (X + 5) + " " + (ceiling) + " " + (Z + 5) + " minecraft:air");
        c.cmd("kill @e[type=item]");
        check(fails, c.logSinceMark("/(ERROR|FATAL)[]]").isEmpty(), "log clean since the mark");
        Expect.that(fails.isEmpty(), "issue 249: " + fails);
    }
}
