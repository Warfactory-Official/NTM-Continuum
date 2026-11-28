import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 243: an empty ZIRNOX rod and two U235 billets, placed by mouse clicks in a crafting table, offer the U235
 * ZIRNOX rod, and taking it gives the rod (1.7 RodRecipes: shapeless rod + billet + billet).
 */
public final class Gh243ZirnoxRods implements Scenario {

    private static final int X = 0;
    private static final int Y = 100;
    private static final int Z = 0;

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        c.markLog();
        Fixtures.platform(c, X, Y, Z, 8);
        c.cmd("setblock " + X + " " + (Y + 1) + " " + (Z + 3) + " minecraft:crafting_table");
        c.cmd("gamemode survival");
        c.cmd("clear");
        c.cmd("give @s hbm:rod_zirnox_empty 1");
        c.cmd("give @s hbm:billet_u235 2");
        c.waitTicks(4);

        c.teleport(X + 0.5, Y + 1, Z + 0.5);
        c.waitTicks(2);
        c.hotbar(9);
        c.lookAt(X + 0.5, Y + 1.5, Z + 3.5);
        c.waitTicks(1);
        c.use(2);
        c.waitScreen("Crafting", 5000);
        c.waitTicks(3);

        place(c, "hbm:rod_zirnox_empty", 1);
        place(c, "hbm:billet_u235", 2, 4);
        c.waitTicks(4);
        c.screenshot("10-grid");
        JsonObject result = c.slot(0);
        Expect.that("hbm:rod_zirnox_u235_fuel".equals(id(result)), "the table offers the U235 ZIRNOX rod: " + result);
        c.clickSlot(0);
        c.waitTicks(2);
        c.clickSlot(emptyInvSlot(c));
        c.waitTicks(3);
        Expect.that(invSlot(c, "hbm:rod_zirnox_u235_fuel") != null, "the U235 ZIRNOX rod reached the inventory");
        Expect.that(invSlot(c, "hbm:billet_u235") == null && invSlot(c, "hbm:rod_zirnox_empty") == null,
                "crafting used the empty rod and both billets");
        c.screenshot("20-taken");

        c.key("escape");
        c.waitTicks(3);
        c.cmd("clear");
        c.cmd("gamemode creative");
        Expect.logCleanSinceMark(c, "(?i)(exception|Failed to parse|Couldn't parse).*(recipe|hbm)");
    }

    private static void place(Client c, String id, int... gridSlots) {
        JsonObject slot = invSlot(c, id);
        Expect.that(slot != null, "the inventory holds " + id + ": " + c.screen());
        c.clickSlot(slot.get("index").getAsInt());
        c.waitTicks(1);
        for (int grid : gridSlots) {
            c.clickSlot(grid, 1);
            c.waitTicks(1);
        }
        JsonObject again = invSlot(c, id);
        c.clickSlot(again != null ? again.get("index").getAsInt() : emptyInvSlot(c));
        c.waitTicks(2);
    }

    private static JsonObject invSlot(Client c, String id) {
        for (JsonElement e : c.screen().getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            if (s.get("player_inventory").getAsBoolean() && s.has("id") && id.equals(s.get("id").getAsString())) return s;
        }
        return null;
    }

    private static int emptyInvSlot(Client c) {
        for (JsonElement e : c.screen().getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            if (s.get("player_inventory").getAsBoolean() && (!s.has("id") || s.get("id").isJsonNull())) {
                return s.get("index").getAsInt();
            }
        }
        throw new IllegalStateException("no empty inventory slot");
    }

    private static String id(JsonObject slot) {
        return slot.has("id") && !slot.get("id").isJsonNull() ? slot.get("id").getAsString() : "";
    }
}
