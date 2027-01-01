import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Scenario;

public final class FieldJammerJei implements Scenario {
    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(180_000L);
        c.cmd("gamemode survival");
        c.waitTicks(10);
        c.key("key.inventory");
        c.waitScreen("Inventory", 5_000L);
        c.waitTicks(10);
        JsonObject status = c.status();
        int w = status.get("gui_width").getAsInt();
        int h = status.get("gui_height").getAsInt();
        c.click(w - 85, h - 16, 1);
        c.click(w - 85, h - 16);
        c.type("field jammer");
        c.waitTicks(20);
        c.key("escape");
        c.waitTicks(5);
        boolean found = false;
        for (int x = w / 2 + 98; x < w && !found; x += 12) {
            c.mouseMove(x, 32);
            c.waitTicks(2);
            found = c.query("jei_screens", new JsonObject()).get("under").getAsString().contains("field_disturber");
        }
        c.screenshot("search");
        Expect.that(found, "JEI lists the High Energy Field Jammer");
        c.key("r");
        c.waitTicks(15);
        c.screenshot("recipe");
        Expect.that(c.screenClass().toLowerCase().contains("recipe"), "R opens the jammer recipe");
    }
}
