import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 296: 1.7 boilers stopped heating steam after X5687. A steam identifier leaves the industrial boiler on
 * water, an oil identifier retypes it, as 1.7's does.
 */
public final class Gh296BoilerSteam implements Scenario {

    private static final int Y = 100, G = 101;

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        c.cmd("gamemode creative");
        c.markLog();
        Fixtures.platform(c, 0, Y, 0, 8);
        Fixtures.giveOnly(c, "hbm:machine_industrial_boiler", 1);
        c.teleport(0.5, G, 3.5);
        c.lookAt(0.5, Y + 0.98, 1.5);
        c.waitTicks(3);
        c.use(2);
        c.waitTicks(5);
        Expect.block(c, 0, G, 0, "hbm:machine_industrial_boiler");

        String steam = retype(c, "hbm:steam");
        c.screenshot("10-after-steam-identifier");
        String oil = retype(c, "hbm:oil");
        c.screenshot("20-after-oil-identifier");
        System.out.println("[Gh296] " + c.node() + " steam: " + steam + " oil: " + oil);
        Expect.that(steam.contains("minecraft:water") && steam.contains("hbm:steam"), "a steam identifier leaves water to steam: " + steam);
        Expect.that(oil.contains("\"hbm:oil\"") && oil.contains("hbm:hotoil"), "an oil identifier makes it oil to hot oil: " + oil);
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]");
    }

    private static String retype(Client c, String fluid) {
        Fixtures.giveOnly(c, c.node().startsWith("1.20.") ? "hbm:fluid_identifier{\"hbm:fluid\":\"" + fluid + "\"}"
                : "hbm:fluid_identifier[hbm:fluid=\"" + fluid + "\"]", 1);
        c.teleport(0.5, G, 4.5);
        c.lookAt(0.5, G + 1.5, 1.5);
        c.waitTicks(3);
        c.use(1);
        c.waitTicks(10);
        JsonObject be = c.blockEntity(0, G, 0);
        return be.has("nbt") && !be.get("nbt").isJsonNull() ? be.get("nbt").getAsString() : "";
    }
}
