import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Rcon;
import dev.golem.harness.api.Runs;
import dev.golem.harness.api.Scenario;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * GitHub issue 293 over a real connection: a dedicated server sends JEI each Core component recipe type, again after
 * {@code /reload}. Needs a client joined to a dedicated server (harness up --server, player RcServer).
 */
@Runs(manual = "needs a dedicated server (README, Multiplayer)")
public final class Gh293ServerRecipes implements Scenario {

    private static final String[][] MADE = {
            {"hbm:inf_water", "minecraft:crafting"}, {"hbm:chocolate_milk", "minecraft:crafting"},
            {"hbm:rod_zirnox_les_fuel", "minecraft:crafting"}, {"hbm:ingot_chainsteel", "minecraft:smelting"},
            {"hbm:inf_water_mk2", "minecraft:crafting"}};

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        c.markLog();
        try (Rcon rcon = new Rcon("127.0.0.1", rconPort(c), "rc")) {
            rcon.command("gamemode creative RcServer");
            String joined = missing(c, rcon);
            rcon.command("reload");
            c.waitTicks(200);
            String reloaded = missing(c, rcon);
            Expect.that(joined.isEmpty() && reloaded.isEmpty(),
                    "JEI has no recipe for: after joining" + joined + ", after /reload" + reloaded);
        }
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]");
    }

    private static String missing(Client c, Rcon rcon) {
        StringBuilder missing = new StringBuilder();
        for (String[] made : MADE) {
            rcon.command("clear RcServer");
            rcon.command("give RcServer " + made[0]);
            c.hotbar(1);
            c.waitTicks(10);
            JsonObject p = new JsonObject();
            p.addProperty("focus", "output");
            JsonObject found = c.query("jei", p);
            System.out.println("[Gh293Server] " + c.node() + " " + made[0] + " " + found);
            if (!found.getAsJsonObject("counts").has(made[1])) missing.append(' ').append(made[0]);
        }
        return missing.toString();
    }

    private static int rconPort(Client c) throws IOException {
        for (String line : Files.readAllLines(Path.of("versions", c.node(), "runs", "server", "server.properties"))) {
            if (line.startsWith("rcon.port=")) return Integer.parseInt(line.substring("rcon.port=".length()).trim());
        }
        throw new IllegalStateException("rcon.port missing in server.properties of " + c.node());
    }
}
