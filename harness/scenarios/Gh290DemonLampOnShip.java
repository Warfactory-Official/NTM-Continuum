import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 290: a demon lamp on a Sable sub-level froze the server in its ray to the first living thing near it.
 * The server keeps ticking and the lamp kills a pig in the world beside the ship. Needs a client started with
 * {@code ORG_GRADLE_PROJECT_sable.run=true} (1.21.1); without Sable it checks a lamp in the world.
 */
public final class Gh290DemonLampOnShip implements Scenario {

    private static final int Y = 100, D = Y + 1;

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(180_000L);
        c.resetWorld();
        c.waitInWorld(180_000L);
        c.cmd("gamemode creative");
        boolean sable = c.node().startsWith("1.21.1") && !c.log(8000, "Sable present").isEmpty();
        System.out.println("[Gh290] Sable: " + sable);
        Fixtures.platform(c, 0, Y, 0, 14);
        c.cmd("fill -2 " + D + " -2 2 " + D + " 2 minecraft:iron_block");
        c.teleport(0.5, D + 4, -11.5);
        c.waitTicks(5);
        c.lookAt(0.5, D + 1, 0.5);
        c.cmd("summon minecraft:pig 8.5 " + D + " 0.5 {NoAI:1b}");
        c.waitTicks(10);
        Expect.that(pigs(c) == 1, "a pig stands beside the deck");
        if (sable) {
            c.cmd("sable assemble area -2 " + D + " -2 2 " + D + " 2");
            c.waitTicks(20);
            c.markLog();
            c.cmd("sable info @e");
            c.waitTicks(5);
            Expect.that(!c.logSinceMark("Position:").isEmpty(), "the deck is a sub-level");
        }
        // placed by hand, so it lands on the ship wherever the ship settled
        Fixtures.giveOnly(c, "hbm:lamp_demon", 1);
        c.teleport(0.5, D + 2, -0.5);
        c.waitTicks(5);
        c.look(0, 60);
        c.waitTicks(2);
        c.use(2);
        c.teleport(0.5, D + 4, -11.5);
        c.lookAt(0.5, D + 1, 0.5);
        long before = time(c);
        c.waitServerTicks(60);
        long passed = time(c) - before;
        c.screenshot("lamp");
        int left = pigs(c);
        System.out.println("[Gh290] " + passed + " server ticks passed, pigs left " + left);
        if (sable) c.cmd("sable remove @e");
        Expect.that(passed >= 60, "the server kept ticking: " + passed);
        Expect.that(left == 0, "the lamp killed the pig eight blocks away");
    }

    private static long time(Client c) {
        return c.query("entities", radius()).get("game_time").getAsLong();
    }

    private static JsonObject radius() {
        JsonObject json = new JsonObject();
        json.addProperty("radius", 1);
        return json;
    }

    private static int pigs(Client c) {
        int pigs = 0;
        for (JsonElement entity : c.entities(40)) if (entity.toString().contains("minecraft:pig")) pigs++;
        return pigs;
    }
}
