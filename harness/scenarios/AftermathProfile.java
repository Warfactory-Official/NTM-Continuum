import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Runs;
import dev.golem.harness.api.Scenario;

/**
 * Frame cost of mushroom clouds and radiation fog, one {@code /golem profiler} capture per scene in the run's
 * {@code golem} folder. Subtract the empty scene; the second empty scene shows drift.
 *
 * <p>The camera keeps moving because a still one reuses the cloud's depth sort and hides that cost. Run one client only,
 * a second one spoils the numbers.
 */
@Runs(tags = "profile", manual = "measures frame cost, checks nothing")
public final class AftermathProfile implements Scenario {

    private static final int X = 900;
    private static final int Y = 100;
    private static final int Z = 900;
    private static final int SECONDS = 10;

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        String[][] options = {{"hide_gui", "true"}, {"max_fps", "260"}, {"vsync", "false"},
                {"inactivity_fps", "minimized"}, {"render_distance", "16"}, {"fov", "90"}};
        String[] before = new String[options.length];
        try {
            for (int i = 0; i < options.length; i++) before[i] = c.setOption(options[i][0], options[i][1]);
            c.cmd("gamerule sendCommandFeedback false");
            c.cmd("gamerule doDaylightCycle false");
            c.cmd("time set 6000");
            c.cmd("weather clear");
            c.cmd("gamemode spectator");
            Fixtures.platform(c, X, Y, Z, 8);
            c.teleport(X + 0.5, Y + 40, Z + 0.5);
            c.waitTicks(200);

            sweep(c);
            capture(c, "0-empty");

            cloud(c, "1-torex-shock", 1, 60);
            cloud(c, "2-torex-condensation", 500, 0);
            cloud(c, "3-torex-late", 2400, 0);

            fog(c, "4-fog-100", 10);
            fog(c, "5-fog-300", 17);

            sweep(c);
            capture(c, "6-empty-again");
        } finally {
            c.orbitStop();
            c.cmd("hbm torex_benchmark stop");
            c.cmd("gamemode creative");
            c.cmd("gamerule sendCommandFeedback true");
            for (int i = 0; i < options.length; i++) if (before[i] != null) c.setOption(options[i][0], before[i]);
        }
    }

    /** The fixture spawns 240 blocks south of the player; the camera then sweeps 110 blocks from it. */
    private static void cloud(Client c, String name, int age, int wait) throws Exception {
        c.orbitStop();
        c.teleport(X + 0.5, Y + 40, Z - 129.5);
        c.waitTicks(20);
        c.cmd("hbm torex_benchmark " + age);
        sweep(c);
        c.waitUntil("the cloud's replay", 180_000L, () -> {
            JsonObject torex = c.query("hbm_torex", new JsonObject());
            return torex.getAsJsonArray("clouds").size() == 1
                    && torex.getAsJsonArray("clouds").get(0).getAsJsonObject().get("ready").getAsBoolean();
        });
        c.waitTicks(wait);
        System.out.println("[aftermath] " + name + " " + c.query("hbm_torex", new JsonObject()));
        capture(c, name);
        c.cmd("hbm torex_benchmark stop");
        c.waitTicks(20);
    }

    private static void fog(Client c, String name, int side) throws Exception {
        sweep(c);
        for (int i = 0; i < side * side; i++) {
            JsonObject at = new JsonObject();
            at.addProperty("radfog", true);
            at.addProperty("x", X + (i % side - side / 2) * 12);
            at.addProperty("y", Y + 25);
            at.addProperty("z", Z + 110 + (i / side - side / 2) * 12);
            c.query("hbm_haze", at);
        }
        c.waitTicks(60);
        capture(c, name);
        c.waitTicks(400);
    }

    private static void sweep(Client c) {
        c.orbitStop();
        c.teleport(X + 0.5, Y + 40, Z + 0.5);
        c.lookAt(X + 0.5, Y + 45, Z + 110.5);
        c.waitTicks(20);
        c.orbit(X + 0.5, Z + 110.5, X + 0.5, Y + 45, Z + 110.5, 40, 200);
    }

    private static void capture(Client c, String name) throws Exception {
        c.screenshot(name);
        c.markLog();
        c.cmd("golem profiler " + SECONDS);
        c.waitTicks(SECONDS * 20);
        c.waitUntil("the profile of " + name, 90_000L,
                () -> !c.logSinceMark("Profile saved to").isEmpty());
        System.out.println("[aftermath] saved " + name);
    }
}
