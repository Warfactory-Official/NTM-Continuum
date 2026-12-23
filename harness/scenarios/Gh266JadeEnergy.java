import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Runs;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 266: Jade asks for energy side-less like Energy Control, yet must show only HBM's HE readout, no FE bar.
 * Run with Jade ({@code up --with jade}); the screenshots are the check.
 */
@Runs(with = "jade")
public final class Gh266JadeEnergy implements Scenario {

    private static final int Y = 100;
    private static final int G = Y + 1;

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        Fixtures.platform(c, 0, Y, 0, 14);
        c.cmd("fill -12 " + G + " -12 12 " + (Y + 10) + " 12 minecraft:air");
        c.cmd("kill @e[type=item]");
        c.cmd("gamemode creative");
        Expect.that(!c.log(4000, "(?i)golem\\.core\\.jade|jade.*plugin").isEmpty(), "Jade is not in this run");
        c.markLog();

        c.cmd("setblock -6 " + G + " 0 hbm:machine_battery");
        c.waitTicks(5);
        c.cmd("data merge block -6 " + G + " 0 {power:600000L}");
        c.cmd("clear");
        look(c, -6, 0, "01-battery");

        Fixtures.giveOnly(c, "hbm:machine_battery_socket", 1);
        c.teleport(4.5, G, -3.5);
        c.waitTicks(5);
        c.lookAt(4.5, Y + 0.98, 0.5);
        int[] socket = null;
        for (int attempt = 0; attempt < 3 && socket == null; attempt++) {
            c.waitTicks(5);
            c.use(2);
            c.waitTicks(10);
            socket = find(c, "battery_socket", 2, 7, -1, 3);
        }
        Expect.that(socket != null, "the battery socket formed a core");
        c.cmd("clear");
        look(c, socket[0], socket[2], "02-empty-socket");

        Expect.logCleanSinceMark(c, "(?i)(ERROR|FATAL).*(jade|golem)");
    }

    private static void look(Client c, int x, int z, String shot) {
        c.teleport(x + 0.5, G, z - 2.5);
        c.waitTicks(3);
        c.lookAt(x + 0.5, G + 0.5, z - 0.02);
        c.waitTicks(20);
        c.screenshot(shot);
    }

    private static int[] find(Client c, String type, int x0, int x1, int z0, int z1) {
        for (int dx = x0; dx <= x1; dx++) for (int dz = z0; dz <= z1; dz++) {
            JsonObject be = c.blockEntity(dx, G, dz);
            if (be.has("block_entity") && !be.get("block_entity").isJsonNull() && be.toString().contains(type)) {
                return new int[]{dx, G, dz};
            }
        }
        return null;
    }
}
