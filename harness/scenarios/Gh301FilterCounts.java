import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

import java.util.ArrayList;
import java.util.List;

/**
 * GitHub issue 301: a filter slot takes one item of the carried stack (1.7 {@code SlotPattern}); only the pneumatic
 * exporter's request slots keep the count, which is the amount asked for.
 */
public final class Gh301FilterCounts implements Scenario {

    private static final int X = 1600, Y = 100, Z = 1520, COUNT = 37;

    /** Block, first pattern slot and the count it must show. */
    private static final Object[][] FILTERS = {
            {"pneumatic_tube{insertionDir:2b}", 0, 1}, {"pneumatic_storage_mono", 0, 1}, {"pneumatic_storage_exporter", 0, COUNT},
            {"crane_router", 0, 1}, {"crane_extractor", 0, 1}, {"crane_grabber", 0, 1},
            {"drone_crate_requester", 0, 1}, {"machine_autocrafter", 0, 1}, {"radio_torch_counter", 0, 1},
            {"mass_storage_iron", 1, 1},
    };

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(180_000L);
        Fixtures.platform(c, X, Y, Z, 8);
        Fixtures.giveOnly(c, "minecraft:iron_ingot", COUNT);
        c.teleport(X + 0.5, Y + 1, Z - 2.5);
        List<String> wrong = new ArrayList<>();
        for (Object[] f : FILTERS) {
            String block = (String) f[0];
            int slot = (int) f[1], expected = (int) f[2];
            Fixtures.setBlock(c, X, Y + 1, Z, "minecraft:air");
            Fixtures.setBlock(c, X, Y + 1, Z, "hbm:" + block);
            c.waitTicks(3);
            Fixtures.interact(c, X, Y + 1, Z);
            c.waitTicks(5);
            if (c.screenClass() == null) {
                wrong.add(block + " opened no screen");
                continue;
            }
            int hotbar = c.screen().getAsJsonArray("slots").size() - 9;
            c.clickSlot(hotbar);
            c.clickSlot(slot);
            c.waitTicks(10);
            c.clickSlot(hotbar);
            c.waitTicks(5);
            c.mouseMove(2, 2);
            c.screenshot(block.replaceAll("\\{.*", ""));
            JsonObject held = c.slot(slot), back = c.slot(hotbar);
            System.out.println("[Gh301] " + block + " filter " + held + " returned " + back);
            if (held.get("count").getAsInt() != expected) wrong.add(block + " shows " + held.get("count"));
            if (back.get("count").getAsInt() != COUNT) wrong.add(block + " took from the carried stack: " + back);
            c.key("escape");
            c.waitTicks(5);
        }
        savedFilter(c, wrong);
        Expect.that(wrong.isEmpty(), "filter slots hold 1.7's counts: " + wrong);
    }

    /** A tube saved with a counted filter shows one item, and an empty cursor clears it. */
    private static void savedFilter(Client c, List<String> wrong) throws Exception {
        String count = c.node().startsWith("1.20.") ? "Count:" + COUNT + "b" : "count:" + COUNT;
        Fixtures.setBlock(c, X, Y + 1, Z, "minecraft:air");
        Fixtures.setBlock(c, X, Y + 1, Z, "hbm:pneumatic_tube{insertionDir:2b,inventory:{Items:[{Slot:0b,id:\"minecraft:iron_ingot\","
                + count + "}]}}");
        c.waitTicks(3);
        String nbt = c.blockEntity(X, Y + 1, Z).get("nbt").getAsString();
        System.out.println("[Gh301] saved tube " + nbt.replaceAll("\\s+", " "));
        if (!nbt.contains("" + COUNT)) wrong.add("the saved filter was not loaded: " + nbt);
        Fixtures.interact(c, X, Y + 1, Z);
        c.waitTicks(10);
        c.screenshot("saved-filter");
        JsonObject saved = c.slot(0);
        if (saved.get("count").getAsInt() != 1) wrong.add("a saved filter shows " + saved);
        c.clickSlot(0);
        c.waitTicks(10);
        Expect.slotEmpty(c, 0);
        c.key("escape");
        c.waitTicks(5);
    }
}
