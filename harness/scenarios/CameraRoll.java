import dev.golem.harness.api.Client;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

import com.google.gson.JsonObject;

/**
 * Golem Core {@code CameraHooks.TRANSFORM} turns the world view on every node: the same scene with no transform, a
 * 30 degree roll, and a roll plus a 20 degree turn. Compare the shots across nodes (1.20.1 builds its view from angles).
 */
public final class CameraRoll implements Scenario {

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        Fixtures.platform(c, 0, 100, 0, 16);
        for (int y = 101; y <= 110; y++) c.cmd("fill -16 " + y + " -16 16 " + y + " 16 minecraft:air");
        c.cmd("gamemode creative");
        c.cmd("time set noon");
        c.cmd("fill -3 101 6 3 107 6 minecraft:white_concrete");
        c.cmd("fill -3 101 6 -3 107 6 minecraft:red_concrete");
        c.cmd("fill -3 107 6 3 107 6 minecraft:blue_concrete");
        c.teleport(0.5, 101, 0.5);
        c.look(0, 0);
        String hideGui = c.setOption("hide_gui", "true");
        c.waitTicks(20);

        shot(c, "00-none", 0, 0);
        shot(c, "01-roll-30", 30, 0);
        shot(c, "02-roll-30-yaw-20", 30, 20);
        shot(c, "03-none-again", 0, 0);
        c.setOption("hide_gui", hideGui);
    }

    private static void shot(Client c, String name, float roll, float yaw) {
        JsonObject p = new JsonObject();
        p.addProperty("roll", roll);
        p.addProperty("yaw", yaw);
        c.query("golem_camera_transform", p);
        c.waitTicks(5);
        c.screenshot(name);
    }
}
