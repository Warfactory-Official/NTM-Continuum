import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * 1.7 {@code ItemRenderG3.getTexture}: polymer furniture reskins the G3 green or black. Per skin the furniture is
 * installed at the weapon table by hand, the table preview is photographed, and the rifle is then held in first
 * person. The silencer's P/B/P grid (polymer bar, light steel barrel) is crafted in a crafting table.
 */
public final class DiscordG3Furniture implements Scenario {

    private static final int Y = 100;
    private static final int GUN_SLOT = 7;

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        for (int i = 0; i < 3 && c.screenClass() != null; i++) { c.key("escape"); c.waitTicks(5); }
        c.useFlatWorld();
        c.markLog();
        c.cmd("fill -8 " + (Y - 1) + " -8 8 " + (Y + 6) + " 8 minecraft:air");
        Fixtures.platform(c, 0, Y, 0, 8);
        c.cmd("clear");
        Fixtures.placeOnTop(c, "hbm:machine_weapon_table", 0, Y, 0);
        Fixtures.placeOnTop(c, "minecraft:crafting_table", 2, Y, 0);
        c.waitTicks(10);

        for (String skin : new String[] {"bare", "furniture_green", "furniture_black"}) photograph(c, skin);
        silencer(c);
        Expect.logCleanSinceMark(c, "(?i)(exception|missing texture|error).*(weapon|gem|g3|render|hbm)");
    }

    private static void photograph(Client c, String skin) {
        c.cmd("clear");
        c.cmd("give @s hbm:gun_g3 1");
        if (!skin.equals("bare")) c.cmd("give @s hbm:weapon_mod_special_" + skin + " 1");
        c.waitTicks(5);
        c.teleport(0.5, Y + 1, -2.5);
        c.lookAt(0, Y + 1, 0);
        Fixtures.interact(c, 0, Y + 1, 0);
        c.waitTicks(15);
        Expect.that(c.screenClass() != null && c.screenClass().contains("WeaponTable"), "the weapon table opened");

        c.slotClick(inventorySlot(c, "hbm:gun_g3"), 0, "QUICK_MOVE");
        c.waitTicks(5);
        Expect.slotHolds(c, GUN_SLOT, "hbm:gun_g3", 1);
        if (!skin.equals("bare")) {
            c.clickSlot(inventorySlot(c, "hbm:weapon_mod_special_" + skin));
            c.waitTicks(3);
            c.clickSlot(0);
            c.waitTicks(5);
            Expect.slotHolds(c, 0, "hbm:weapon_mod_special_" + skin, 1);
        }
        JsonObject screen = c.screen();
        int left = screen.get("left").getAsInt(), top = screen.get("top").getAsInt();
        c.click(left + 79, top + 62);
        c.mouseMove(2, 2);
        c.waitTicks(4);
        c.screenshot("table-" + skin);

        // taking the gun out installs the modifiers; SWAP sends it to hotbar slot 1
        c.slotClick(GUN_SLOT, 0, "SWAP");
        c.waitTicks(5);
        c.key("escape");
        c.waitTicks(5);
        c.hotbar(1);
        c.look(0, 0);
        c.waitTicks(40);
        c.screenshot("held-" + skin);
        System.out.println(c.node() + " " + skin + " held: " + c.inventory());
    }

    private static void silencer(Client c) {
        c.cmd("clear");
        c.cmd("give @s hbm:ingot_polymer 2");
        c.cmd("give @s hbm:part_barrel_light_steel 1");
        c.waitTicks(5);
        c.teleport(2.5, Y + 1, -2.5);
        Fixtures.interact(c, 2, Y + 1, 0);
        c.waitTicks(10);
        Expect.that(c.screenClass() != null && c.screenClass().contains("Crafting"), "the crafting table opened");
        place(c, "hbm:ingot_polymer", 1, 1);
        place(c, "hbm:part_barrel_light_steel", 4, 0);
        place(c, "hbm:ingot_polymer", 7, 0);
        c.waitTicks(5);
        c.screenshot("silencer-grid");
        Expect.slotHolds(c, 0, "hbm:weapon_mod_special_silencer", 1);
        c.key("escape");
        c.waitTicks(5);
    }

    /** Puts one item from the player inventory into crafting grid slot {@code grid}; button 1 drops a single item. */
    private static void place(Client c, String id, int grid, int button) {
        c.clickSlot(inventorySlot(c, id));
        c.waitTicks(2);
        c.clickSlot(grid, button);
        c.waitTicks(2);
        int rest = firstEmptyInventorySlot(c);
        if (button == 1) {
            c.clickSlot(rest);
            c.waitTicks(2);
        }
    }

    private static int inventorySlot(Client c, String item) {
        for (JsonElement e : c.screen().getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            if (s.get("player_inventory").getAsBoolean() && s.has("id") && s.get("id").getAsString().equals(item)) {
                return s.get("index").getAsInt();
            }
        }
        throw new IllegalStateException("no " + item + " in the inventory");
    }

    private static int firstEmptyInventorySlot(Client c) {
        for (JsonElement e : c.screen().getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            if (s.get("player_inventory").getAsBoolean() && s.get("empty").getAsBoolean()) return s.get("index").getAsInt();
        }
        throw new IllegalStateException("no empty inventory slot");
    }
}
