import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * Discord report: a Desh Crate holding items set as a mass storage unit's type, refused by the input slot, came back
 * one more each time the player double-clicked the input slot, because vanilla's collect-all took the type slot's
 * copy. 1.7's {@code SlotPattern} is never taken. Each case counts the item in the inventory plus the stockpile
 * before and after real clicks, and the shots show the GUI after the double-clicks.
 */
public final class DcMassStorageDupe implements Scenario {

    private static final int X = 2400, Y = 100, Z = 2400;
    private static final Pattern STACK = Pattern.compile("\\bstack\\W{1,4}(\\d+)");

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        c.markLog();
        Fixtures.platform(c, X, Y, Z, 5);
        c.cmd("gamemode survival");
        boolean legacy = c.node().startsWith("1.20.1");
        String filledCrate = legacy
                ? "hbm:crate_desh{BlockEntityTag:{Items:[{Slot:0b,id:\"minecraft:stone\",Count:5b}]}}"
                : "hbm:crate_desh[minecraft:container=[{slot:0,item:{id:\"minecraft:stone\",count:5}}]]";

        List<String> fails = new ArrayList<>();
        refused(c, fails, "hbm:crate_desh", filledCrate, 1, "00-filled-crate");
        refused(c, fails, "hbm:crate_desh", "hbm:crate_desh", 6, "01-empty-crates");
        refused(c, fails, "minecraft:shulker_box", "minecraft:shulker_box", 1, "02-shulker");
        unstocked(c, fails, "minecraft:cobblestone", 10, "03-cobblestone");
        stocked(c, fails, "minecraft:diamond", "04-diamond-stocked");

        Expect.logCleanSinceMark(c, "(?i)(exception).*(mass|storage|menu)");
        Expect.that(fails.isEmpty(), String.join("; ", fails));
    }

    /** The reporter's steps: the type is set to an item the input refuses, then the input slot is double-clicked. */
    private static void refused(Client c, List<String> fails, String id, String give, int count, String shot) {
        reset(c);
        c.cmd("give @s " + give + " " + count);
        c.waitTicks(3);
        int before = inventoryCount(c, id);
        open(c);
        int from = playerSlot(c, id);
        c.clickSlot(from);
        c.clickSlot(1);
        c.clickSlot(0);
        for (int i = 0; i < 5; i++) {
            c.doubleClickSlot(0);
            c.waitTicks(3);
            c.clickSlot(1);
            c.waitTicks(2);
        }
        c.screenshot(shot);
        int carried = carried(c, id);
        close(c);
        int after = inventoryCount(c, id);
        System.out.println("[DcMassStorageDupe] " + shot + ": " + id + " before " + before + ", carried " + carried
                + ", after " + after + ", stockpile " + stockpile(c));
        if (after != before) fails.add(shot + ": " + id + " " + before + " -> " + after);
    }

    /** A plain block as the type of an empty unit, collected from a player slot while the type slot shows it. */
    private static void unstocked(Client c, List<String> fails, String id, int count, String shot) {
        reset(c);
        Fixtures.give(c, id, count);
        open(c);
        int from = playerSlot(c, id);
        c.clickSlot(from);
        c.clickSlot(1);
        c.doubleClickSlot(from);
        c.waitTicks(3);
        c.screenshot(shot);
        c.clickSlot(from);
        close(c);
        int after = inventoryCount(c, id);
        System.out.println("[DcMassStorageDupe] " + shot + ": " + id + " before " + count + ", after " + after);
        if (after != count) fails.add(shot + ": " + id + " " + count + " -> " + after);
    }

    /**
     * A stocked unit: 64 stored, 10 more collected with a double-click, then shift-click, number-key swap and throw
     * on the type slot. The stored 64 must survive and the type must stay.
     */
    private static void stocked(Client c, List<String> fails, String id, String shot) {
        reset(c);
        Fixtures.give(c, id, 64);
        open(c);
        int from = playerSlot(c, id);
        c.clickSlot(from);
        c.clickSlot(1);
        c.clickSlot(0);
        c.waitTicks(5);
        close(c);
        Fixtures.give(c, id, 10);
        open(c);
        from = playerSlot(c, id);
        c.clickSlot(from);
        c.doubleClickSlot(from);
        c.waitTicks(3);
        c.screenshot(shot);
        c.clickSlot(from);
        c.slotClick(1, 0, "QUICK_MOVE");
        c.slotClick(1, 8, "SWAP");
        c.slotClick(1, 0, "THROW");
        c.waitTicks(5);
        c.screenshot(shot + "-after-keys");
        close(c);
        c.waitTicks(5);
        int inventory = inventoryCount(c, id);
        int stored = stockpile(c);
        String nbt = c.blockEntity(X, Y + 1, Z + 2).toString();
        System.out.println("[DcMassStorageDupe] " + shot + ": inventory " + inventory + " + stockpile " + stored
                + " (74 given)");
        if (inventory + stored != 74) fails.add(shot + ": " + inventory + " + " + stored + " != 74");
        if (!nbt.contains(id)) fails.add(shot + ": type slot lost " + id + ": " + nbt);
    }

    private static void reset(Client c) {
        c.cmd("clear");
        c.cmd("kill @e[type=item]");
        c.cmd("setblock " + X + " " + (Y + 1) + " " + (Z + 2) + " minecraft:air");
        c.cmd("setblock " + X + " " + (Y + 1) + " " + (Z + 2) + " hbm:mass_storage_desh[facing=north]");
        c.teleport(X + 0.5, Y + 1, Z + 0.5);
        c.waitTicks(3);
    }

    private static void open(Client c) {
        Fixtures.interact(c, X, Y + 1, Z + 2);
        c.waitScreen("Storage", 5000);
    }

    private static void close(Client c) {
        c.key("escape");
        c.waitTicks(5);
        Expect.noScreen(c);
    }

    private static int playerSlot(Client c, String id) {
        for (JsonElement e : c.screen().getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            if (s.get("player_inventory").getAsBoolean() && !s.get("empty").getAsBoolean()
                    && s.get("id").getAsString().equals(id)) return s.get("index").getAsInt();
        }
        throw new AssertionError("no " + id + " in the player inventory");
    }

    private static int carried(Client c, String id) {
        JsonObject s = c.screen().getAsJsonObject("carried");
        return !s.get("empty").getAsBoolean() && s.get("id").getAsString().equals(id) ? s.get("count").getAsInt() : 0;
    }

    private static int inventoryCount(Client c, String id) {
        int n = 0;
        for (JsonElement e : c.inventory().getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            if (s.get("id").getAsString().equals(id)) n += s.get("count").getAsInt();
        }
        return n;
    }

    private static int stockpile(Client c) {
        Matcher m = STACK.matcher(c.blockEntity(X, Y + 1, Z + 2).toString());
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }
}
