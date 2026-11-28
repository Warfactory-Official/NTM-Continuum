import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 237: JEI listed HBM's sulfuric acid (and NTM: Space's water fluids) under {@code #minecraft:water}, so
 * other mods took them for water. Only Fabric before 26.1 still needs that tag to move entities; everywhere else the
 * acid is in {@code golemcore:water_like} alone, and must still drown a player, draw water fog and set lava into
 * obsidian, as 1.7's {@code Material.water} did.
 */
public final class Gh237WaterTag implements Scenario {

    private static final int X = 2300, Y = 100, Z = 2300;

    private static void check(List<String> fails, boolean ok, String message) {
        if (!ok) fails.add(message);
    }

    private static List<String> hbm(JsonObject result) {
        List<String> out = new ArrayList<>();
        JsonArray members = result.getAsJsonArray("members");
        if (members != null) members.forEach(m -> {
            // the JEI query answers "Display Name = namespace:id"
            String id = m.getAsString().substring(m.getAsString().indexOf(" = ") + 1).replaceFirst("^= ", "");
            if (id.startsWith("hbm:")) out.add(id);
        });
        if (result.has("ready") && !result.get("ready").getAsBoolean()) out.add("JEI not ready");
        return out;
    }

    private static JsonObject query(Client c, String op, String tag) {
        JsonObject params = new JsonObject();
        params.addProperty("op", op);
        params.addProperty("tag", tag);
        return c.query("hbm_fluidcaps", params);
    }

    /** A survival player held 60 ticks deep in a pool of {@code block}: the air it lost and the height it sank to. */
    private static double[] submerge(Client c, String block, String shot) throws Exception {
        Fixtures.fill(c, X - 7, Y + 1, Z - 7, X + 7, Y + 12, Z + 7, "minecraft:glass");
        Fixtures.fill(c, X - 6, Y + 1, Z - 6, X + 6, Y + 11, Z + 6, block);
        c.waitTicks(5);
        c.cmd("gamemode survival");
        c.cmd("effect give @s minecraft:resistance 30 4 true");
        c.teleport(X + 0.5, Y + 8, Z + 0.5);
        c.look(0, 0);
        c.waitTicks(10);
        int before = c.player().get("air").getAsInt();
        c.waitTicks(60);
        JsonObject player = c.player();
        c.cmd("gamemode spectator");
        c.teleport(X - 5.5, Y + 6, Z + 0.5);
        c.look(-90, 0);
        c.waitTicks(5);
        System.out.println("[Gh237] " + block + ": air " + before + " -> " + player.get("air") + ", y " + player.get("y"));
        c.screenshot(shot);
        c.cmd("gamemode creative");
        c.cmd("effect clear @s");
        Fixtures.fill(c, X - 7, Y + 1, Z - 7, X + 7, Y + 12, Z + 7, "minecraft:air");
        return new double[] {before - player.get("air").getAsInt(), player.get("y").getAsDouble()};
    }

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        List<String> fails = new ArrayList<>();
        boolean vanillaTag = c.node().endsWith("-fabric") && !c.node().startsWith("26.");

        List<String> tagged = hbm(query(c, "tag", "minecraft:water"));
        List<String> jei = hbm(query(c, "jeitag", "minecraft:water"));
        List<String> waterLike = hbm(query(c, "tag", "golemcore:water_like"));
        System.out.println("[Gh237] " + c.node() + " minecraft:water " + tagged + ", JEI " + jei + ", golemcore:water_like " + waterLike);
        List<String> expected = vanillaTag ? List.of("hbm:flowing_sulfuric_acid_fluid", "hbm:sulfuric_acid_fluid") : List.of();
        check(fails, tagged.size() == expected.size() && tagged.containsAll(expected), "client minecraft:water holds " + tagged);
        List<String> expectedJei = vanillaTag ? List.of("hbm:sulfuric_acid_fluid") : List.of();
        check(fails, jei.equals(expectedJei), "JEI's minecraft:water holds " + jei);
        check(fails, waterLike.contains("hbm:sulfuric_acid_fluid"), "golemcore:water_like holds " + waterLike);

        Fixtures.platform(c, X, Y, Z, 8);
        c.cmd("time set 6000");
        c.markLog();
        double[] water = submerge(c, "minecraft:water", "01-in-water");
        double[] acid = submerge(c, "hbm:sulfuric_acid_block", "02-in-acid");
        check(fails, water[0] - acid[0] == 0, "air lost in acid " + acid[0] + ", in water " + water[0]);
        check(fails, Math.abs(water[1] - acid[1]) < 0.05, "sank to y " + acid[1] + " in acid, " + water[1] + " in water");

        Fixtures.fill(c, X - 3, Y + 1, Z - 3, X + 3, Y + 8, Z + 3, "minecraft:air");
        Fixtures.setBlock(c, X, Y + 1, Z, "hbm:sulfuric_acid_block");
        Fixtures.setBlock(c, X + 1, Y + 1, Z, "minecraft:lava");
        c.waitTicks(4);
        String beside = c.block(X + 1, Y + 1, Z).get("block").getAsString();
        check(fails, beside.equals("minecraft:obsidian"), "lava beside sulfuric acid must set into obsidian: " + beside);
        Fixtures.fill(c, X - 3, Y + 1, Z - 3, X + 3, Y + 8, Z + 3, "minecraft:air");

        check(fails, c.logSinceMark("/(ERROR|FATAL)[]]").isEmpty(), "log clean since the mark");
        Expect.that(fails.isEmpty(), "issue 237: " + fails);
    }
}
