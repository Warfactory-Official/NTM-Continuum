import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issues 299 and 300 as reported, on the world the client is in, a dedicated server included: a drain fed with
 * liquid oxygen and vitriol from a barrel through ducts streams while it is fed and stops after, and a strand caster
 * filled on the server shows its billet to the client. The player must be an operator.
 */
public final class Gh299DuctFedDrain implements Scenario {

    private static final int X = 1800, Y = 100, Z = 1600, G = Y + 4;

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        c.markLog();
        c.cmd("gamemode creative");
        Fixtures.platform(c, X, Y, Z, 12);
        c.cmd("time set 6000");
        c.cmd("fill " + (X - 8) + " " + (Y + 1) + " " + (Z - 8) + " " + (X + 8) + " " + (Y + 8) + " " + (Z + 8) + " minecraft:air");
        c.cmd("fill " + X + " " + (G - 1) + " " + (Z - 1) + " " + (X + 4) + " " + (G - 1) + " " + (Z + 4) + " minecraft:stone");
        c.waitTicks(20);
        for (String fluid : new String[] {"hbm:oxygen", "hbm:vitriol"}) fed(c, fluid);
        caster(c);
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]|NullPointer|ClassCast|IllegalState");
    }

    private static void fed(Client c, String fluid) {
        String name = fluid.substring(4);
        c.cmd("fill " + (X - 4) + " " + G + " " + (Z - 2) + " " + (X + 4) + " " + G + " " + (Z + 2) + " minecraft:air");
        c.waitTicks(5);
        Fixtures.setBlock(c, X, G, Z, "hbm:machine_drain[facing=east]");
        Fixtures.giveOnly(c, identifier(c, fluid), 1);
        aim(c, X, G + 0.5);
        c.use(1);
        c.waitTicks(4);
        for (int x = X + 1; x <= X + 2; x++) {
            Fixtures.giveOnly(c, "hbm:fluid_duct_neo", 1);
            aim(c, x, G - 0.02);
            c.use(1);
            c.waitTicks(4);
            Fixtures.giveOnly(c, identifier(c, fluid), 1);
            aim(c, x, G + 0.5);
            c.use(1);
            c.waitTicks(4);
        }
        c.cmd("setblock " + (X + 3) + " " + G + " " + Z + " hbm:barrel_tcalloy{tank:16000,tank_type:\"" + fluid + "\",mode:2s}");
        c.teleport(X - 5.5, G - 2.5, Z + 3.5);
        c.waitTicks(3);
        c.lookAt(X - 2.0, G - 0.8, Z + 0.5);
        c.waitTicks(10);
        int live = splashes(c).size();
        c.screenshot(name + "-fed");
        System.out.println("[Gh299] " + c.node() + " " + name + " through ducts: " + live + " drops, drain " + c.blockEntity(X, G, Z));
        c.cmd("setblock " + (X + 3) + " " + G + " " + Z + " minecraft:air");
        c.waitTicks(80);
        int after = splashes(c).size();
        Expect.that(live >= 5, "a drain fed " + fluid + " through ducts streams: " + live);
        Expect.that(after == 0, "the stream stops with the supply: " + after);
    }

    private static void caster(Client c) {
        c.cmd("fill " + (X - 8) + " " + (Y + 1) + " " + (Z - 8) + " " + (X + 8) + " " + (Y + 8) + " " + (Z + 8) + " minecraft:air");
        c.waitTicks(5);
        Fixtures.setBlock(c, X, Y + 1, Z, "hbm:machine_strand_caster[facing=north]");
        c.waitTicks(5);
        c.cmd("item replace block " + X + " " + (Y + 1) + " " + Z + " container.0 with hbm:mold_ingot");
        c.cmd("data merge block " + X + " " + (Y + 1) + " " + Z + " {type:\"iron\",amount:648}");
        c.teleport(X + 4.5, Y + 3, Z + 8.5);
        c.waitTicks(3);
        c.lookAt(X + 1.0, Y + 2, Z + 3.5);
        c.waitTicks(15);
        c.screenshot("caster-iron");
        System.out.println("[Gh300] " + c.node() + " caster " + c.blockEntity(X, Y + 1, Z));
    }

    private static JsonArray splashes(Client c) {
        return c.query("hbm_effects", new JsonObject()).getAsJsonArray("splashes");
    }

    private static void aim(Client c, int x, double y) {
        c.teleport(x + 0.5, G, Z + 2.5);
        c.waitTicks(3);
        c.lookAt(x + 0.5, y, Z + 0.5);
        c.waitTicks(1);
    }

    private static String identifier(Client c, String fluid) {
        return c.node().startsWith("1.20.") ? "hbm:fluid_identifier{\"hbm:fluid\":\"" + fluid + "\"}"
                : "hbm:fluid_identifier[hbm:fluid=\"" + fluid + "\"]";
    }
}
