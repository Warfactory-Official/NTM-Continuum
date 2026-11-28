import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Scenario;
import java.util.ArrayList;
import java.util.List;

/**
 * GitHub issue 253: the creative search finds the filled cells by name (1.7 lists every cell item), and JEI's page for
 * the singularity core shows anti-schrabidium cells in its grid, not empty ones.
 */
public final class Gh253Cells implements Scenario {

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        c.cmd("gamemode creative");
        c.cmd("clear");
        c.waitTicks(4);

        List<String> antimatter = search(c, "antimatter");
        c.screenshot("10-search-antimatter");
        List<String> anti = search(c, "antischrabidium");
        c.screenshot("11-search-antischrabidium");
        Expect.that(antimatter.contains("Antimatter Cell"), "the creative search finds the antimatter cell: " + antimatter);
        Expect.that(anti.contains("Antischrabidium Cell"), "the creative search finds the antischrabidium cell: " + anti);
        List<String> cells = search(c, "cell");
        c.screenshot("12-search-cell");
        for (String name : List.of("Empty Cell", "Uranium Hexafluoride Cell", "Plutonium Hexafluoride Cell",
                "Deuterium Cell", "Tritium Cell", "Schrabidium Trisulfide Cell")) {
            Expect.that(cells.contains(name), "the creative search finds " + name + ": " + cells);
        }
        c.key("escape");
        c.waitTicks(5);

        c.cmd("gamemode survival");
        c.cmd("give @s hbm:ams_core_sing 1");
        c.waitTicks(4);
        c.key("key.inventory");
        c.waitScreen("Inventory", 5_000L);
        c.waitTicks(10);
        JsonObject slot = c.slot(playerSlot(c, "hbm:ams_core_sing"));
        c.mouseMove(slot.get("center_x").getAsDouble(), slot.get("center_y").getAsDouble());
        c.waitTicks(5);
        c.key("r");
        c.waitTicks(20);
        String screen = c.screenClass();
        Expect.that(screen != null && screen.toLowerCase().contains("recipe"), "JEI opened the core's recipes: " + screen);
        c.screenshot("20-jei-singularity-core");
        JsonObject status = c.status();
        int w = status.get("gui_width").getAsInt();
        int h = status.get("gui_height").getAsInt();
        // JEI's crafting page: the grid's top middle slot, one row above the middle one
        c.mouseMove(w / 2.0 - 31, h / 2.0 - 86);
        c.waitTicks(5);
        c.screenshot("21-jei-hover-cell");
        for (int i = 0; i < 4 && c.screenClass() != null; i++) {
            c.key("escape");
            c.waitTicks(5);
        }
        c.cmd("clear");
        c.cmd("gamemode creative");
    }

    /** Opens the creative search with {@code text} and returns the names of the stacks it lists. */
    private static List<String> search(Client c, String text) {
        if (c.screenClass() == null) {
            c.key("key.inventory");
            c.waitTicks(10);
        }
        c.key("key.chat");
        c.waitTicks(3);
        for (int i = 0; i < 30; i++) c.key("backspace");
        c.type(text);
        c.waitTicks(10);
        List<String> names = new ArrayList<>();
        for (JsonElement e : c.screen().getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            if (s.get("player_inventory").getAsBoolean() || !s.has("name") || s.get("name").isJsonNull()) continue;
            names.add(s.get("name").getAsString());
        }
        return names;
    }

    private static int playerSlot(Client c, String id) {
        for (JsonElement e : c.screen().getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            if (s.get("player_inventory").getAsBoolean() && s.has("id") && id.equals(s.get("id").getAsString())) {
                return s.get("index").getAsInt();
            }
        }
        throw new IllegalStateException("no player slot holding " + id);
    }
}
