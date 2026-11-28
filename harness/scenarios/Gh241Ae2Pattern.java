import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 241, end to end with AE2 and JEI: JEI's "+" on the chemical plant's hydrogen peroxide page fills the
 * pattern encoding terminal with the fluids its droplets stand for, the pattern is encoded, put in a pattern provider
 * beside the plant and ordered from the terminal; the provider pushes the water into the plant, which switches to
 * chem.peroxide, and a duct returns the peroxide to the network. Skips on a node without AE2.
 */
public final class Gh241Ae2Pattern implements Scenario {

    private static final int Y = 100;
    private static final int G = Y + 1;

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        if (c.log(8000, "Scanning class appeng").isEmpty()) {
            System.out.println("[Gh241] AE2 is not loaded on " + c.node() + "; skipped");
            return;
        }
        boolean emi = !c.log(8000, "\\[EMI\\]").isEmpty();
        System.out.println("[Gh241] viewer: " + (emi ? "EMI" : "JEI"));
        Fixtures.platform(c, 0, Y, 0, 12);
        c.cmd("fill -10 " + G + " -10 10 " + (Y + 8) + " 10 minecraft:air");
        c.cmd("kill @e[type=item]");
        c.cmd("gamemode survival");
        c.markLog();

        int[] plant = placePlant(c);
        Expect.that(plant != null, "the chemical plant formed a core");
        int px = plant[0], pz = plant[2];
        c.cmd("data merge block " + px + " " + G + " " + pz + " {power:1000000L}");
        // provider west of the plant's west port, the network west of it, a peroxide duct from the north-west port
        int vx = px - 2, vz = pz;
        c.cmd("setblock " + vx + " " + G + " " + vz + " ae2:pattern_provider");
        c.cmd("setblock " + (vx - 1) + " " + G + " " + vz + " ae2:controller");
        c.cmd("setblock " + (vx - 1) + " " + G + " " + (vz + 1) + " ae2:creative_energy_cell");
        c.cmd("setblock " + (vx - 2) + " " + G + " " + vz + " ae2:drive{inv:{item0:" + waterCell(c) + "}}");
        c.cmd("setblock " + (vx - 1) + " " + G + " " + (vz - 1) + " ae2:1k_crafting_storage");
        c.cmd("setblock " + (vx - 1) + " " + (G + 1) + " " + vz + " ae2:cable_bus{cable:{id:\"ae2:fluix_glass_cable\"},"
                + "south:{id:\"ae2:pattern_encoding_terminal\"" + (legacy(c) ? "" : ",enabledKeyTypes:[\"ae2:i\",\"ae2:f\"]") + "}}");
        c.cmd("setblock " + vx + " " + G + " " + (vz - 1) + " hbm:fluid_duct_neo");
        c.waitTicks(5);
        c.cmd("data merge block " + vx + " " + G + " " + (vz - 1) + " {type:\"hbm:peroxide\"}");
        c.cmd("clear");
        c.cmd("give @s ae2:blank_pattern 1");
        c.cmd(legacy(c) ? "give @s hbm:fluid_icon{\"hbm:fluid\":\"hbm:peroxide\",\"hbm:fluid_amount\":1000}"
                : "give @s hbm:fluid_icon[hbm:fluid=\"hbm:peroxide\",hbm:fluid_amount=1000]");
        c.waitTicks(10);

        openTerminal(c, vx, vz);
        JsonObject icon = invSlot(c, "hbm:fluid_icon");
        Expect.that(icon != null, "the droplet is in the inventory");
        c.mouseMove(icon.get("center_x").getAsDouble(), icon.get("center_y").getAsDouble());
        c.waitTicks(5);
        if (emi) {
            // EMI: search its index for the droplet and left-click it to see its recipes
            int sw = c.status().get("gui_width").getAsInt(), sh = c.status().get("gui_height").getAsInt();
            c.click(sw / 2.0, sh - 13);
            c.waitTicks(3);
            for (int i = 0; i < 40; i++) c.key("backspace");
            c.type("Hydrogen Peroxide");
            c.waitTicks(20);
            c.screenshot("09-emi-search");
            c.click(sw - 65, 118.5);
        } else {
            c.key("r");
        }
        c.waitTicks(20);
        System.out.println("[Gh241] recipe screen: " + c.screenClass());
        int w = c.status().get("gui_width").getAsInt();
        int h = c.status().get("gui_height").getAsInt();
        c.screenshot("10-viewer-recipes");
        if (emi) {
            Expect.that(String.valueOf(c.screenClass()).contains("RecipeScreen"), "EMI opened: " + c.screenClass());
            // the second tab is the chemical plant; EMI's fill button is the "+" right of the recipe
            c.click(w / 2.0 - 36.5, h / 2.0 - 139);
            c.waitTicks(10);
            c.screenshot("11-emi-chemical-plant");
            c.click(w / 2.0 + 87.5, h / 2.0 - 31);
        } else if (String.valueOf(c.screenClass()).contains(".rei.")) {
            c.click(w / 2.0 - 13, h / 2.0 - 143);
            c.waitTicks(10);
            c.screenshot("11-rei-chemical-plant");
            c.click(w / 2.0 + 93.5, h / 2.0 - 37);
        } else {
        Expect.that(String.valueOf(c.screenClass()).contains("Recipes"), "JEI opened: " + c.screenClass());
        // the second category tab is the chemical plant; the transfer button sits below the recipe's right edge
        c.click(w / 2.0 - 62, h / 2.0 - 145);
        c.waitTicks(10);
        c.screenshot("11-jei-chemical-plant");
        c.click(w / 2.0 + 87.5, h / 2.0 - 24.5);
        }
        c.waitTicks(15);
        c.screenshot("20-transferred");
        Expect.that(String.valueOf(c.screenClass()).contains("PatternEncodingTerm"), "back in the terminal: " + c.screenClass());

        int wrapped = 0, droplets = 0;
        JsonObject encoding = c.screen();
        // the processing slots sit below the terminal's own two grid rows
        int encodingTop = encoding.get("top").getAsInt() + 70;
        for (JsonElement e : encoding.getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            if (s.get("player_inventory").getAsBoolean() || s.get("y").getAsInt() < encodingTop) continue;
            if ("ae2:wrapped_generic_stack".equals(id(s))) wrapped++;
            if ("hbm:fluid_icon".equals(id(s))) droplets++;
        }
        System.out.println("[Gh241] encoding slots: " + wrapped + " fluid keys, " + droplets + " droplet items");
        Expect.that(wrapped == 2 && droplets == 0, "the transfer gave " + wrapped + " fluid keys and " + droplets
                + " droplet items, expected 2 fluid keys (water in, peroxide out)");

        // encode: blank pattern into its slot, then the encode arrow
        JsonObject blank = invSlot(c, "ae2:blank_pattern");
        c.clickSlot(blank.get("index").getAsInt());
        c.waitTicks(2);
        JsonObject terminal = c.screen();
        int left = terminal.get("left").getAsInt(), top = terminal.get("top").getAsInt();
        c.click(left + 154.5, top + 75.5);
        c.waitTicks(3);
        c.click(left + 154.5, top + 97.5);
        c.waitTicks(5);
        c.screenshot("30-encoded");
        c.click(left + 154.5, top + 123);
        c.waitTicks(3);
        JsonObject free = emptyInvSlot(c);
        c.clickSlot(free.get("index").getAsInt());
        c.waitTicks(3);
        Expect.that(invSlot(c, "ae2:processing_pattern") != null, "a processing pattern was encoded: " + c.inventory());
        c.key("escape");
        c.waitTicks(5);

        // the pattern into the provider
        c.teleport(vx + 0.5, G, vz + 2.5);
        c.waitTicks(3);
        c.lookAt(vx + 0.5, G + 0.5, vz + 0.98);
        c.waitTicks(3);
        c.use(2);
        c.waitTicks(10);
        JsonObject pattern = invSlot(c, "ae2:processing_pattern");
        c.slotClick(pattern.get("index").getAsInt(), 0, "QUICK_MOVE");
        c.waitTicks(5);
        c.screenshot("40-provider");
        c.key("escape");
        c.waitTicks(5);

        // order 1,000 mB hydrogen peroxide from the terminal
        c.waitServerTicks(40);
        openTerminal(c, vx, vz);
        c.waitTicks(40);
        c.screenshot("50-terminal-craftables");
        terminal = c.screen();
        left = terminal.get("left").getAsInt();
        top = terminal.get("top").getAsInt();
        c.click(left + 16.5, top + 26.5, 2);
        c.waitTicks(10);
        c.screenshot("51-craft-amount");
        System.out.println("[Gh241] amount screen: " + c.screen());
        c.clickWidget("Next");
        c.waitTicks(40);
        c.screenshot("52-craft-confirm");
        System.out.println("[Gh241] confirm screen: " + c.screen());
        c.clickWidget("Start");
        c.waitTicks(10);
        c.key("escape");
        c.waitServerTicks(300);

        String plantNbt = c.blockEntity(px, G, pz).get("nbt").getAsString();
        String driveNbt = c.blockEntity(vx - 2, G, vz).get("nbt").getAsString();
        System.out.println("[Gh241] plant: " + plantNbt.replaceAll("\\s+", " "));
        System.out.println("[Gh241] drive: " + driveNbt.replaceAll("\\s+", " "));
        c.screenshot("60-done");
        Expect.that(plantNbt.contains("chem.peroxide"), "the plant switched to chem.peroxide");
        Expect.that(driveNbt.contains("hbm:peroxide"), "hydrogen peroxide came back into the network");
        c.cmd("gamemode creative");
    }

    private static boolean legacy(Client c) {
        return c.node().startsWith("1.20.");
    }

    /** A 1k fluid cell holding 64 buckets of water, as the drive saves it. */
    private static String waterCell(Client c) {
        if (legacy(c)) {
            return "{id:\"ae2:fluid_storage_cell_1k\",Count:1b,tag:{keys:[{\"#c\":\"ae2:f\",id:\"minecraft:water\"}],"
                    + "amts:[L;" + (64L * bucket(c)) + "L],ic:" + (64L * bucket(c)) + "L}}";
        }
        return "{id:\"ae2:fluid_storage_cell_1k\",count:1,components:{\"ae2:storage_cell_inv\":"
                + "[{\"#t\":\"ae2:f\",id:\"minecraft:water\",\"#\":64000L}]}}";
    }

    /** AE2's fluid units per bucket: droplets on Fabric, millibuckets elsewhere. */
    private static long bucket(Client c) {
        return c.node().endsWith("fabric") ? 81_000L : 1_000L;
    }

    private static void openTerminal(Client c, int vx, int vz) {
        c.teleport(vx - 0.5, G, vz + 2.5);
        c.waitTicks(3);
        c.hotbar(9);
        c.lookAt(vx - 0.5, G + 1.5, vz + 0.97);
        c.waitTicks(3);
        c.use(2);
        c.waitTicks(15);
        Expect.that(String.valueOf(c.screenClass()).contains("PatternEncodingTerm"), "the terminal opened: " + c.screenClass());
        // an empty search, whatever an earlier run left in it
        JsonObject terminal = c.screen();
        c.click(terminal.get("left").getAsInt() + 124.5, terminal.get("top").getAsInt() + 10);
        c.waitTicks(2);
        for (int i = 0; i < 40; i++) c.key("backspace");
        c.click(terminal.get("left").getAsInt() + 40, terminal.get("top").getAsInt() + 8);
        c.waitTicks(5);
    }

    private static int[] placePlant(Client c) {
        Fixtures.giveOnly(c, "hbm:machine_chemical_plant", 1);
        c.teleport(4.5, G, -3.5);
        c.waitTicks(5);
        c.lookAt(4.5, Y + 0.98, 0.5);
        for (int attempt = 0; attempt < 3; attempt++) {
            c.waitTicks(5);
            c.use(2);
            c.waitTicks(10);
            for (int dx = 2; dx <= 6; dx++) for (int dz = -1; dz <= 3; dz++) {
                JsonObject be = c.blockEntity(dx, G, dz);
                if (be.has("block_entity") && be.toString().contains("ChemicalPlant")) return new int[]{dx, G, dz};
            }
        }
        return null;
    }

    private static JsonObject invSlot(Client c, String id) {
        for (JsonElement e : c.screen().getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            if (s.get("player_inventory").getAsBoolean() && id.equals(id(s))) return s;
        }
        return null;
    }

    private static JsonObject emptyInvSlot(Client c) {
        for (JsonElement e : c.screen().getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            if (s.get("player_inventory").getAsBoolean() && id(s).isEmpty()) return s;
        }
        throw new IllegalStateException("no empty inventory slot");
    }

    private static String id(JsonObject slot) {
        return slot.has("id") && !slot.get("id").isJsonNull() ? slot.get("id").getAsString() : "";
    }
}
