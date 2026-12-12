import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 286: OBJ items that drew groups 1.7's item renderer leaves out (the klystron's pipes) or posed
 * differently (the precass arms). Shoots them in inventory slots and the klystron and precass in hand, for comparison
 * with 1.7 by eye; asserts nothing.
 */
public final class Gh286ItemParts implements Scenario {

    private static final String[] ITEMS = {
            "fusion_klystron", "machine_precass", "fusion_torus", "machine_large_turbine", "rbmk_crane_console",
            "machine_assembly_machine", "heater_firebox", "heater_oven", "refueler", "fusion_klystron_creative"};

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        if (c.screenClass() != null) { c.key("escape"); c.waitScreen("none", 5000); }
        try {
            Fixtures.platform(c, 1950, 100, 1950, 8);
            c.cmd("gamerule sendCommandFeedback false");
            c.cmd("gamemode survival");
            c.cmd("clear @s");
            for (int i = 0; i < ITEMS.length; i++) {
                String slot = i < 9 ? "hotbar." + i : "inventory." + (i - 9);
                c.cmd("item replace entity @s " + slot + " with hbm:" + ITEMS[i]);
            }
            c.key("e");
            c.waitTicks(40);
            JsonObject status = c.status();
            int cx = status.get("gui_width").getAsInt() / 2, cy = status.get("gui_height").getAsInt() / 2;
            c.screenshot("gh286-slots", new int[]{cx - 88, cy - 3, 176, 86});
            c.key("escape");
            c.look(0, 20);
            for (int slot : new int[]{1, 2}) {
                c.hotbar(slot);
                c.waitTicks(60);
                c.screenshot("gh286-hand-" + ITEMS[slot - 1]);
            }
        } finally {
            if (c.screenClass() != null) c.key("escape");
            c.cmd("clear @s");
            c.cmd("gamemode creative");
            c.cmd("gamerule sendCommandFeedback true");
        }
    }
}
