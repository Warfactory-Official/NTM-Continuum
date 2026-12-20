import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 293. JEI shows the infinite water tank's recipe and other component recipes (they were missing on 26.1
 * Fabric). A selector finds a recipe by name ("Oxygen") or by what it makes ("Liquid Oxygen"), and shows one whose blueprint
 * is missing greyed out, not selectable ("Minimalist Circuits" makes the integrated circuit board).
 */
public final class Gh293ViewerRecipes implements Scenario {

    private static final int Y = 100, G = 101;
    /** GUI y of the first recipe's blueprint on a JEI page. */
    private static final int BLUEPRINT_Y = 107;
    /** Each Core recipe type (shaped twice, shapeless, copying, smelting), and a plain shaped recipe as a control. */
    private static final String[][] MADE = {
            {"hbm:inf_water", "minecraft:crafting"}, {"hbm:upgrade_crystallizer", "minecraft:crafting"},
            {"hbm:chocolate_milk", "minecraft:crafting"}, {"hbm:rod_zirnox_les_fuel", "minecraft:crafting"},
            {"hbm:ingot_chainsteel", "minecraft:smelting"}, {"hbm:inf_water_mk2", "minecraft:crafting"}};

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        c.markLog();
        Fixtures.platform(c, 0, Y, 0, 10);

        chemicalPlant(c);
        assemblyMachine(c);

        StringBuilder missing = new StringBuilder();
        for (String[] made : MADE) {
            Fixtures.giveOnly(c, made[0], 1);
            c.hotbar(1);
            c.waitTicks(4);
            JsonObject p = new JsonObject();
            p.addProperty("focus", "output");
            JsonObject found = c.query("jei", p);
            System.out.println("[Gh293] " + c.node() + " " + found);
            if (!found.getAsJsonObject("counts").has(made[1])) missing.append(' ').append(made[0]);
        }
        page(c, "hbm:inf_water");
        blueprintPage(c);
        Expect.that(missing.isEmpty(), "JEI has no recipe for" + missing);
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]");
    }

    private static void chemicalPlant(Client c) {
        machine(c, "hbm:machine_chemical_plant", 0, "GUIMachineChemicalPlant");
        search(c, "Liquid Oxygen", "10-search-liquid-oxygen");
        close(c);
        Expect.that(c.blockEntity(0, G, 0).toString().contains("chem.oxygen"), "the fluid's name finds and picks chem.oxygen");
        Fixtures.setBlock(c, 0, G, 0, "minecraft:air");
        machine(c, "hbm:machine_chemical_plant", 0, "GUIMachineChemicalPlant");
        search(c, "Oxygen", "11-search-oxygen");
        close(c);
        Expect.that(c.blockEntity(0, G, 0).toString().contains("chem.oxygen"), "'Oxygen' finds and picks chem.oxygen");
    }

    /** "Minimalist Circuits" makes the integrated circuit and belongs to the alt..circuit blueprint. */
    private static void assemblyMachine(Client c) {
        machine(c, "hbm:machine_assembly_machine", 7, "GUIMachineAssemblyMachine");
        search(c, "Integrated Circuit Board", "12-search-without-blueprint");
        close(c);
        Expect.that(!c.blockEntity(7, G, 0).toString().contains("ass.factorioChip"), "without its blueprint the recipe cannot be picked");
        c.cmd("clear @s");
        c.cmd("give @s " + (c.node().startsWith("1.20.") ? "hbm:blueprints{\"hbm:blueprint_pool\":\"alt..circuit\"}"
                : "hbm:blueprints[hbm:blueprint_pool=\"alt..circuit\"]") + " 1");
        open(c, 7, "GUIMachineAssemblyMachine");
        for (JsonElement e : c.screen().getAsJsonArray("slots")) {
            JsonObject slot = e.getAsJsonObject();
            if (slot.has("id") && "hbm:blueprints".equals(slot.get("id").getAsString())) c.clickSlot(slot.get("index").getAsInt());
        }
        c.waitTicks(2);
        c.clickSlot(1);
        c.waitTicks(5);
        Expect.slotHolds(c, 1, "hbm:blueprints", 1);
        search(c, "Integrated Circuit Board", "13-search-with-blueprint");
        close(c);
        Expect.that(c.blockEntity(7, G, 0).toString().contains("ass.factorioChip"), "with its blueprint the recipe is offered and picked");
    }

    private static void machine(Client c, String item, int x, String screen) {
        Fixtures.giveOnly(c, item, 1);
        c.teleport(x + 0.5, G, 3.5);
        c.lookAt(x + 0.5, Y + 0.98, 1.5);
        c.waitTicks(3);
        c.use(2);
        c.waitTicks(5);
        Expect.block(c, x, G, 0, item);
        open(c, x, screen);
    }

    private static void open(Client c, int x, String screen) {
        c.hotbar(9);
        c.teleport(x + 0.5, G + 1, 3.5);
        Fixtures.interact(c, x, G + 1, 1);
        c.waitScreen(screen, 5_000L);
    }

    /** Opens the recipe selector of the open machine, searches, and clicks the first result if there is one. */
    private static void search(Client c, String term, String shot) {
        JsonObject s = c.screen();
        c.click(s.get("left").getAsInt() + 16, s.get("top").getAsInt() + 134);
        c.waitScreen("RecipeSelector", 5_000L);
        JsonObject search = editBox(c);
        int left = search.get("x").getAsInt() - 28, top = search.get("y").getAsInt() - 111;
        c.click(search.get("center_x").getAsDouble(), search.get("center_y").getAsDouble());
        c.waitTicks(2);
        c.type(term);
        c.waitTicks(4);
        c.mouseMove(left + 16, top + 26);
        c.waitTicks(4);
        c.screenshot(shot);
        c.click(left + 16, top + 26);
        c.waitTicks(3);
    }

    private static void page(Client c, String item) {
        c.cmd("gamemode survival");
        Fixtures.giveOnly(c, item, 1);
        c.key("key.inventory");
        c.waitScreen("Inventory", 5_000L);
        c.waitTicks(10);
        for (JsonElement e : c.screen().getAsJsonArray("slots")) {
            JsonObject slot = e.getAsJsonObject();
            if (!slot.get("player_inventory").getAsBoolean() || !slot.has("id") || !item.equals(slot.get("id").getAsString())) continue;
            c.mouseMove(slot.get("center_x").getAsDouble(), slot.get("center_y").getAsDouble());
            break;
        }
        c.waitTicks(5);
        c.key("r");
        c.waitTicks(20);
        c.mouseMove(2, 2);
        c.waitTicks(3);
        c.screenshot("20-jei-infinite-water-tank");
        JsonObject status = c.status();
        // JEI's crafting page: the grid's left slot is 49 GUI pixels left of the screen centre, 68 above
        c.mouseMove(status.get("gui_width").getAsInt() / 2.0 - 49, status.get("gui_height").getAsInt() / 2.0 - 68);
        c.waitTicks(5);
        c.screenshot("21-jei-hover-water");
        close(c);
        c.cmd("gamemode creative");
    }

    /** The recipes a blueprint unlocks, with the note on the page and on the blueprint above the arrow. */
    private static void blueprintPage(Client c) {
        c.cmd("gamemode survival");
        c.cmd("clear @s");
        c.cmd("give @s " + (c.node().startsWith("1.20.") ? "hbm:blueprints{\"hbm:blueprint_pool\":\"alt..circuit\"}"
                : "hbm:blueprints[hbm:blueprint_pool=\"alt..circuit\"]") + " 1");
        c.key("key.inventory");
        c.waitScreen("Inventory", 5_000L);
        c.waitTicks(10);
        for (JsonElement e : c.screen().getAsJsonArray("slots")) {
            JsonObject slot = e.getAsJsonObject();
            if (!slot.has("id") || !"hbm:blueprints".equals(slot.get("id").getAsString())) continue;
            c.mouseMove(slot.get("center_x").getAsDouble(), slot.get("center_y").getAsDouble());
            break;
        }
        c.waitTicks(5);
        c.key("r");
        c.waitTicks(20);
        c.mouseMove(2, 2);
        c.waitTicks(3);
        c.screenshot("22-jei-blueprint-page");
        JsonObject status = c.status();
        c.mouseMove(status.get("gui_width").getAsInt() / 2.0, BLUEPRINT_Y);
        c.waitTicks(5);
        c.screenshot("23-jei-hover-blueprint");
        close(c);
        c.cmd("gamemode creative");
    }

    private static void close(Client c) {
        for (int i = 0; i < 4 && c.screenClass() != null; i++) {
            c.key("escape");
            c.waitTicks(5);
        }
        c.waitTicks(5);
    }

    private static JsonObject editBox(Client c) {
        for (JsonElement e : c.screen().getAsJsonArray("widgets")) {
            JsonObject w = e.getAsJsonObject();
            if (w.get("class").getAsString().contains("EditBox")) return w;
        }
        throw new IllegalStateException("no text field on " + c.screenClass());
    }
}
