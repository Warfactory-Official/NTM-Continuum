import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 298: the electrolyser moves a fluid identifier to the slot under the input slot, and a click there opened
 * the metal recipe list. Clicks both identifier slots and the metal tab's slots with the item in them, then each tab's
 * own recipe arrow.
 */
public final class Gh298ElectrolyserIdentifier implements Scenario {

    private static final int X = 1520, Y = 100, Z = 1520;
    private static final int ID_IN = 3, ID_OUT = 4, CONTAINER_OUT = 6, FLUID_HOTBAR = 14 + 27, METAL_HOTBAR = 10 + 27;

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(180_000L);
        Fixtures.platform(c, X, Y, Z, 10);
        Fixtures.setBlock(c, X, Y + 1, Z, "hbm:machine_electrolyser[facing=north]");
        String id = c.node().startsWith("1.20.")
                ? "hbm:fluid_identifier_multi{\"hbm:fluid_multi\":{fluid1:\"hbm:heavywater\"}}"
                : "hbm:fluid_identifier_multi[hbm:fluid_multi={fluid1:\"hbm:heavywater\"}]";
        Fixtures.giveOnly(c, id, 1);
        c.teleport(X + 0.5, Y + 1, Z - 2.5);
        c.waitTicks(5);
        Fixtures.interact(c, X, Y + 1, Z);
        c.waitScreen("Electrolyser", 5000);

        c.clickSlot(FLUID_HOTBAR);
        c.clickSlot(ID_IN);
        c.waitTicks(10);
        c.mouseMove(2, 2);
        c.screenshot("01-identifier-in");
        Expect.slotHolds(c, ID_OUT, "hbm:fluid_identifier_multi", 1);
        take(c, ID_OUT, "02-taken-from-lower-slot");
        c.clickSlot(ID_IN);
        c.waitTicks(10);
        Expect.slotHolds(c, ID_IN, "hbm:fluid_identifier_multi", 1);
        take(c, ID_IN, "03-taken-from-upper-slot");
        c.clickSlot(FLUID_HOTBAR);
        c.clickSlot(CONTAINER_OUT);
        Expect.that(onScreen(c), "the container output slot is a slot: " + c.screenClass());

        recipes(c, 68, 46, "04-fluid-arrow");
        at(c, 35, 88);
        c.waitTicks(10);
        c.screenshot("05-metal-tab");
        Expect.that(c.screenClass().endsWith("GUIElectrolyserMetal"), "the metal tab is open: " + c.screenClass());

        c.cmd("item replace entity @s hotbar.0 with hbm:crystal_iron 3");
        c.waitTicks(5);
        c.clickSlot(METAL_HOTBAR);
        c.clickSlot(ID_IN);
        c.waitTicks(5);
        Expect.slotHolds(c, ID_IN, "hbm:crystal_iron", 3);
        take(c, ID_IN, "06-crystal-taken");
        c.clickSlot(METAL_HOTBAR);
        for (int slot = 4; slot < 10; slot++) {
            c.clickSlot(slot);
            Expect.that(onScreen(c), "metal slot " + slot + " is a slot: " + c.screenClass());
        }
        recipes(c, 18, 58, "07-metal-arrow");
    }

    /** Takes a slot's item onto the cursor with a real click; the machine's screen must stay open. */
    private static void take(Client c, int slot, String shot) {
        c.clickSlot(slot);
        c.waitTicks(5);
        c.screenshot(shot);
        Expect.that(onScreen(c), "clicking slot " + slot + " keeps the machine open, got " + c.screenClass());
        Expect.slotEmpty(c, slot);
    }

    private static boolean onScreen(Client c) {
        return c.screenClass() != null && c.screenClass().contains("Electrolyser");
    }

    private static void recipes(Client c, int x, int y, String shot) {
        at(c, x, y);
        c.waitTicks(10);
        c.screenshot(shot);
        Expect.that(!onScreen(c), "the arrow at " + x + "," + y + " opens the recipes");
        c.key("escape");
        c.waitTicks(10);
        Expect.that(onScreen(c), "back on the machine: " + c.screenClass());
    }

    /** Clicks a point given in the machine's own GUI pixels. */
    private static void at(Client c, int x, int y) {
        JsonObject screen = c.screen();
        c.click(screen.get("left").getAsDouble() + x + 0.5, screen.get("top").getAsDouble() + y + 0.5);
    }
}
