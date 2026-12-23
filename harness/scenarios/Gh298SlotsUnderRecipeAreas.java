import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

import java.util.ArrayList;
import java.util.List;

/**
 * GitHub issue 298's sibling check: on every machine whose screen has a recipe area, a click on the middle, an edge or a corner of
 * any machine slot must reach the slot, never the recipe viewer.
 */
public final class Gh298SlotsUnderRecipeAreas implements Scenario {

    private static final int X = 1560, Y = 100, Z = 1520;

    private static final String[] MACHINES = {
            "machine_mixer", "machine_exposure_chamber", "machine_centrifuge", "machine_cyclotron", "pa_detector",
            "pa_source", "machine_gascent", "machine_electrolyser", "fusion_breeder", "machine_arc_welder",
            "machine_rotary_furnace", "machine_arc_furnace", "machine_difurnace_off", "machine_silex",
            "machine_furnace_combination", "rbmk_outgasser", "machine_rtg_grey"
    };

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(180_000L);
        Fixtures.platform(c, X, Y, Z, 10);
        c.teleport(X + 0.5, Y + 1, Z - 2.5);
        List<String> covered = new ArrayList<>(), closed = new ArrayList<>();
        int clicks = 0;
        for (String machine : MACHINES) {
            Fixtures.setBlock(c, X, Y + 1, Z, "minecraft:air");
            Fixtures.setBlock(c, X, Y + 1, Z, "hbm:" + machine);
            c.waitTicks(3);
            Fixtures.interact(c, X, Y + 1, Z);
            c.waitTicks(5);
            String own = c.screenClass();
            if (own == null) {
                closed.add(machine);
                continue;
            }
            c.mouseMove(2, 2);
            c.screenshot(machine);
            JsonArray slots = c.screen().getAsJsonArray("slots");
            for (JsonElement e : slots) {
                JsonObject s = e.getAsJsonObject();
                int index = s.get("index").getAsInt();
                if (index >= slots.size() - 36) break;
                double x = s.get("center_x").getAsDouble(), y = s.get("center_y").getAsDouble();
                double[][] points = {{0, 0}, {-7.5, -7.5}, {7.5, -7.5}, {-7.5, 7.5}, {7.5, 7.5},
                        {-7.5, 0}, {7.5, 0}, {0, -7.5}, {0, 7.5}};
                for (double[] p : points) {
                    c.click(x + p[0], y + p[1]);
                    clicks++;
                    if (own.equals(c.screenClass())) continue;
                    covered.add(machine + " slot " + index + " at " + p[0] + "," + p[1] + " -> " + c.screenClass());
                    c.key("escape");
                    c.waitTicks(5);
                }
            }
            c.key("escape");
            c.waitTicks(5);
        }
        System.out.println("[Gh298] " + clicks + " slot clicks, covered " + covered + ", no screen " + closed);
        Expect.that(closed.isEmpty(), "every machine opened its screen: " + closed);
        Expect.that(covered.isEmpty(), "no slot lies under a recipe area: " + covered);
    }
}
