import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Runs;
import dev.golem.harness.api.Scenario;
import java.util.List;

/**
 * One real Fat Man from detonation to irradiated crater, as {@code /golem profiler} captures in the run's
 * {@code golem} folder. Single runs are noisy, so compare several.
 *
 * <p>Start the client with {@code --heap 4G}: at the default 2 GB the captures mostly show full garbage collections.
 */
@Runs(tags = "profile", manual = "measures frame cost, checks nothing but that the bomb went off")
public final class DetonationProfile implements Scenario {

    private static final int BX = 0;
    private static final int BY = 90;
    private static final int BZ = 200;
    private static final String[] FILL = {"hbm:man_igniter", "hbm:gadget_explosive8", "hbm:gadget_explosive8",
            "hbm:gadget_explosive8", "hbm:gadget_explosive8", "hbm:man_core"};

    @Override
    public void run(Client c) throws Exception {
        c.useSeededWorld();
        c.waitInWorld(180_000L);
        c.resetWorld(); // an earlier run's crater, ash or unfinished blast would be measured too
        c.waitInWorld(180_000L);
        String[][] options = {{"hide_gui", "true"}, {"max_fps", "260"}, {"vsync", "false"},
                {"inactivity_fps", "minimized"}, {"render_distance", "16"}, {"fov", "90"}};
        String[] before = new String[options.length];
        try {
            for (int i = 0; i < options.length; i++) before[i] = c.setOption(options[i][0], options[i][1]);
            c.cmd("gamerule doDaylightCycle false");
            c.cmd("gamerule doMobSpawning false");
            c.cmd("time set 6000");
            c.cmd("weather clear");
            c.cmd("gamemode spectator");
            view(c, 0);
            c.waitTicks(900); // terrain generation and meshing must be over before anything is measured
            capture(c, "0-before", 8);

            String at = BX + " " + BY + " " + BZ;
            c.cmd("setblock " + at + " hbm:nuke_man");
            c.waitTicks(5);
            for (int i = 0; i < FILL.length; i++) {
                c.cmd("item replace block " + at + " container." + i + " with " + FILL[i] + " 1");
            }
            c.waitTicks(5);
            c.cmd("setblock " + (BX + 1) + " " + BY + " " + BZ + " minecraft:redstone_block");
            capture(c, "1-blast", 60);
            c.screenshot("1-blast-after");
            view(c, BZ - 40);
            c.waitTicks(100);
            capture(c, "2-crater", 15);
            capture(c, "3-crater-later", 15);
            JsonObject ground = c.block(BX, BY - 30, BZ);
            Expect.that(ground.toString().contains("air"), "the bomb carved a crater: " + ground);
        } finally {
            c.orbitStop();
            c.cmd("gamemode creative");
            for (int i = 0; i < options.length; i++) if (before[i] != null) c.setOption(options[i][0], before[i]);
        }
    }

    private static void view(Client c, int z) {
        c.orbitStop();
        c.teleport(0.5, 150, z + 0.5);
        c.lookAt(0.5, 100, BZ + 0.5);
        c.orbit(0.5, BZ + 0.5, 0.5, 100, BZ + 0.5, 30, 400);
    }

    private static void capture(Client c, String name, int seconds) throws Exception {
        c.markLog();
        c.screenshot(name);
        c.cmd("golem profiler " + seconds);
        c.waitTicks(seconds * 10);
        c.screenshot(name + "-middle");
        c.waitUntil("the profile of " + name, 300_000L, () -> !c.logSinceMark("Profile saved to").isEmpty());
        List<String> lines = c.logSinceMark("FALLOUT|NUKE");
        System.out.println("[detonation] " + name + " " + String.join("\n    ", lines));
    }
}
