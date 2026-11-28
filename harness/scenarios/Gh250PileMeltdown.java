import com.google.gson.JsonArray;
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
 * GitHub issue 250: a Chicago pile meltdown sprays its 15 hot graphite chunks in all directions (1.7 scatters a unit
 * up-vector by 0.35 per axis), and where a chunk lands it sets fire without breaking blocks. The pile is built and
 * drilled by hand; the fuel channel's heat is raised past 800 through its saved data. Look at the shots.
 */
public final class Gh250PileMeltdown implements Scenario {

    private static final int X = 1900, Y = 100, Z = 1900, R = 24;
    private static final int CX = X + 2, CZ = Z + 2;

    private static void check(List<String> fails, boolean ok, String message) {
        if (!ok) fails.add(message);
    }

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        List<String> fails = new ArrayList<>();
        Fixtures.platform(c, CX, Y, CZ, R, "minecraft:grass_block");
        Fixtures.fill(c, CX - R, Y - 4, CZ - R, CX + R, Y - 1, CZ + R, "minecraft:dirt");
        Fixtures.fill(c, CX - R, Y + 9, CZ - R, CX + R, Y + 24, CZ + R, "minecraft:air");
        c.cmd("time set 6000");
        c.markLog();
        Fixtures.fill(c, X, Y + 1, Z, X + 4, Y + 5, Z + 4, "hbm:pile_brick");

        Fixtures.giveOnly(c, "hbm:hand_drill", 1);
        drill(c, X + 2, Y + 3);
        drill(c, X + 1, Y + 3);
        String core = nbt(c, X + 2, Y + 3, Z);
        check(fails, core.contains("dir:\\\"south\\\""), "a fuel channel was drilled: " + core);

        c.cmd("clear");
        Fixtures.setBlock(c, CX, Y + 11, CZ - 27, "minecraft:glass");
        c.teleport(CX + 0.5, Y + 12, CZ - 26.5);
        c.waitTicks(2);
        c.lookAt(CX + 0.5, Y + 2, CZ + 0.5);
        c.waitTicks(10);
        c.screenshot("01-pile");

        c.cmd("data modify block " + (X + 2) + " " + (Y + 3) + " " + Z + " fuelChannels[0].heat set value 2000.0d");
        double spread = 0;
        int seen = 0;
        for (int t = 0; t < 12; t++) {
            c.waitServerTicks(1);
            JsonObject q = new JsonObject();
            q.addProperty("radius", 64);
            q.addProperty("type", "bullet");
            q.addProperty("server", true);
            JsonArray bullets = c.query("entities", q).getAsJsonArray("entities");
            seen = Math.max(seen, bullets.size());
            for (JsonElement e : bullets) {
                JsonObject b = e.getAsJsonObject();
                // 1.7 spawns them over the fuel channels' mean centre
                double dx = b.get("x").getAsDouble() - (X + 1.5), dz = b.get("z").getAsDouble() - (Z + 2.5);
                spread = Math.max(spread, Math.sqrt(dx * dx + dz * dz));
            }
            if (t == 6) c.screenshot("02-spray");
        }
        System.out.println("[Gh250] fragments seen " + seen + ", widest horizontal reach after 12 ticks " + spread);
        // sampling starts a query round trip after the blast, when chunks that hit the pile remains are gone
        check(fails, seen >= 5, "the meltdown spawned the graphite chunks, saw " + seen);
        check(fails, spread > 2.0, "the chunks fly out sideways (1.7 scatter 0.35 per axis), widest " + spread);

        c.waitServerTicks(28);
        c.screenshot("03-landed");
        c.waitServerTicks(20);
        Fixtures.setBlock(c, CX, Y + 29, CZ - 15, "minecraft:glass");
        c.teleport(CX + 0.5, Y + 30, CZ - 14.5);
        c.waitTicks(2);
        c.lookAt(CX + 0.5, Y, CZ + 0.5);
        c.waitTicks(10);
        c.screenshot("04-aftermath");

        int fires = count(c, "fill " + (CX - R) + " " + (Y + 1) + " " + (CZ - R) + " " + (CX + R) + " " + (Y + 8) + " "
                + (CZ + R) + " minecraft:air replace minecraft:fire");
        int craterDeep = count(c, "fill " + (CX - R) + " " + (Y - 4) + " " + (CZ - R) + " " + (CX + R) + " " + (Y - 1) + " "
                + (CZ + R) + " minecraft:dirt replace minecraft:air");
        System.out.println("[Gh250] fire blocks " + fires + ", ground blocks gone below the surface " + craterDeep);
        check(fails, fires >= 15, "the landed chunks set fires, counted " + fires);

        c.cmd("fill " + (CX - R) + " " + (Y + 1) + " " + (CZ - R) + " " + (CX + R) + " " + (Y + 8) + " " + (CZ + R)
                + " minecraft:air");
        c.cmd("kill @e[type=!player]");
        check(fails, c.logSinceMark("/(ERROR|FATAL)[]]").isEmpty(), "log clean since the mark");
        Expect.that(fails.isEmpty(), "issue 250: " + fails);
    }

    private static void drill(Client c, int x, int y) {
        c.teleport(x + 0.5, Y + 1, Z - 2.5);
        c.waitTicks(2);
        c.lookAt(x + 0.5, y + 0.5, Z + 0.01);
        Fixtures.waitForTarget(c, x, y, Z);
        c.use(2);
        c.waitTicks(4);
    }

    /** Runs a fill and reads its block count from the chat feedback (0 when vanilla reports nothing filled). */
    private static int count(Client c, String fill) {
        c.markLog();
        c.cmd(fill);
        c.waitTicks(4);
        Pattern p = Pattern.compile("[Ff]illed (\\d+) block");
        for (String line : c.logSinceMark("illed")) {
            Matcher m = p.matcher(line);
            if (m.find()) return Integer.parseInt(m.group(1));
        }
        return 0;
    }

    private static String nbt(Client c, int x, int y, int z) {
        return c.blockEntity(x, y, z).toString().replaceAll("\\s", "");
    }
}
