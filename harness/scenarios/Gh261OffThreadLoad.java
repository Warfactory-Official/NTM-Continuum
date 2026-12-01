import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 261: a painted coated duct and a pipe anchor with a fluid, whose data is then loaded into a second duct
 * and anchor on a thread that is not the client's main thread (as Krypton Hybrid does). With Sodium the re-mesh used to
 * throw "Tried to access render state from outside the main render thread" and drop the connection.
 */
public final class Gh261OffThreadLoad implements Scenario {

    private static final int Y = 100;

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        c.markLog();
        c.cmd("gamemode creative");
        c.cmd("time set noon");
        Fixtures.platform(c, 0, Y, 0, 6);
        c.cmd("fill -6 " + (Y + 1) + " -6 6 " + (Y + 6) + " 6 minecraft:air");
        Fixtures.setBlock(c, -2, Y + 1, 0, "hbm:fluid_duct_paintable");
        Fixtures.setBlock(c, 2, Y + 1, 0, "hbm:fluid_duct_paintable");
        Fixtures.setBlock(c, -2, Y + 1, 3, "hbm:pipe_anchor");
        Fixtures.setBlock(c, 2, Y + 1, 3, "hbm:pipe_anchor");

        c.cmd("clear");
        c.cmd("give @s hbm:concrete_red 8");
        c.hotbar(1);
        c.teleport(-1.5, Y + 1, -2.5);
        c.lookAt(-1.5, Y + 1.5, 0.5);
        c.waitTicks(4);
        c.use();
        c.waitTicks(4);
        c.cmd("clear");
        c.cmd("data merge block -2 " + (Y + 1) + " 3 {type:\"hbm:oil\"}");
        c.waitTicks(10);

        JsonObject duct = load(c, -2, 0, 2, 0);
        JsonObject anchor = load(c, -2, 3, 2, 3);
        System.out.println("[Gh261] duct " + duct + " anchor " + anchor);
        c.waitTicks(10);
        c.teleport(0.5, Y + 3, -4.5);
        c.lookAt(0.5, Y + 1, 1.5);
        c.waitTicks(20);
        c.screenshot("loaded");
        Expect.that(duct.has("loaded") && duct.get("loaded").getAsBoolean() && duct.get("error").getAsString().isEmpty(),
                "duct off-thread load: " + duct);
        Expect.that(anchor.has("loaded") && anchor.get("loaded").getAsBoolean() && anchor.get("error").getAsString().isEmpty(),
                "anchor off-thread load: " + anchor);
        Expect.that(c.blockEntity(-2, Y + 1, 0).toString().contains("red"), "the clicked duct is painted");
        JsonObject client = new JsonObject();
        client.addProperty("x", 2);
        client.addProperty("y", Y + 1);
        client.addProperty("z", 0);
        client.addProperty("server", false);
        JsonObject painted = c.query("block_entity", client);
        Expect.that(painted.toString().contains("red"), "the second duct took the paint on the client: " + painted);
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]|NullPointer|ClassCast|IllegalState");
    }

    private static JsonObject load(Client c, int fx, int fz, int tx, int tz) {
        JsonObject params = new JsonObject();
        params.addProperty("fx", fx);
        params.addProperty("fy", Y + 1);
        params.addProperty("fz", fz);
        params.addProperty("tx", tx);
        params.addProperty("ty", Y + 1);
        params.addProperty("tz", tz);
        return c.query("hbm_off_thread_load", params);
    }
}
