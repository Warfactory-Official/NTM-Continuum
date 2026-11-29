import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * Discord report "Dyeing in Continuum": HBM's 1.7 ore-dictionary dyes, placed by mouse clicks in a crafting table, dye
 * white wool, terracotta and dyes and make a book and quill as in 1.7 (Forge's ore-dictionary vanilla recipes).
 */
public final class DcDyeing implements Scenario {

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
        c.cmd("give @s minecraft:white_wool 5");
        c.cmd("give @s hbm:powder_coal 2");
        c.cmd("give @s hbm:powder_ash_wood 1");
        c.cmd("give @s hbm:powder_ash_misc 1");
        c.cmd("give @s hbm:oil_tar_wood 1");
        c.cmd("give @s hbm:fluorite 1");
        c.cmd("give @s hbm:cinnabar 2");
        c.cmd("give @s hbm:sulfur 1");
        c.cmd("give @s minecraft:terracotta 8");
        c.cmd("give @s minecraft:book 1");
        c.cmd("give @s minecraft:feather 1");
        c.waitTicks(4);

        c.teleport(X + 0.5, Y + 1, Z + 0.5);
        c.waitTicks(2);
        c.hotbar(9);
        c.lookAt(X + 0.5, Y + 1.5, Z + 3.5);
        c.waitTicks(1);
        c.use(2);
        c.waitScreen("Crafting", 5000);
        c.waitTicks(3);

        craft(c, "10-coal-wool", "minecraft:black_wool", 1, "hbm:powder_coal", 1, "minecraft:white_wool", 2);
        craft(c, "11-wood-ash-wool", "minecraft:light_gray_wool", 1, "hbm:powder_ash_wood", 1, "minecraft:white_wool", 2);
        craft(c, "12-ash-wool", "minecraft:gray_wool", 1, "hbm:powder_ash_misc", 1, "minecraft:white_wool", 2);
        craft(c, "13-wood-tar-wool", "minecraft:brown_wool", 1, "hbm:oil_tar_wood", 1, "minecraft:white_wool", 2);
        craft(c, "14-fluorite-wool", "minecraft:white_wool", 1, "hbm:fluorite", 1, "minecraft:white_wool", 2);
        craft(c, "20-cinnabar-terracotta", "minecraft:red_terracotta", 8, "hbm:cinnabar", 5,
                "minecraft:terracotta", 1, 2, 3, 4, 6, 7, 8, 9);
        craft(c, "30-orange-dye", "minecraft:orange_dye", 2, "hbm:cinnabar", 1, "hbm:sulfur", 2);
        craft(c, "40-book-and-quill", "minecraft:writable_book", 1, "minecraft:book", 1, "hbm:powder_coal", 2,
                "minecraft:feather", 3);

        c.key("escape");
        c.waitTicks(3);
        c.cmd("clear");
        c.cmd("gamemode creative");
        Expect.logCleanSinceMark(c, "(?i)(exception|Failed to parse|Couldn't parse).*(recipe|hbm)");
    }

    /** Places each {@code id, grid slots...} group, checks the offered result, and takes it into the inventory. */
    private static void craft(Client c, String shot, String result, int count, Object... placements) {
        String id = null;
        for (Object o : placements) {
            if (o instanceof String s) {
                id = s;
            } else {
                place(c, id, (Integer) o);
            }
        }
        c.waitTicks(4);
        c.screenshot(shot);
        JsonObject offered = c.slot(0);
        Expect.that(result.equals(id(offered)) && offered.get("count").getAsInt() == count,
                shot + ": the table offers " + count + "x " + result + ": " + offered);
        c.clickSlot(0);
        c.waitTicks(2);
        c.clickSlot(emptyInvSlot(c));
        c.waitTicks(3);
        for (int grid = 1; grid <= 9; grid++) {
            Expect.that(id(c.slot(grid)).isEmpty(), shot + ": crafting used every ingredient, slot " + grid);
        }
    }

    private static void place(Client c, String id, int grid) {
        JsonObject slot = invSlot(c, id);
        Expect.that(slot != null, "the inventory holds " + id + ": " + c.screen());
        c.clickSlot(slot.get("index").getAsInt());
        c.waitTicks(1);
        c.clickSlot(grid, 1);
        c.waitTicks(1);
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
