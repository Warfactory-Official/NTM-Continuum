import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 257: after the anti-materiel rifle's equip animation the bipod must stay unfolded (1.7 draws 25 and 80
 * degrees whenever no animation carries a BIPOD bus). Shots mid-equip and well after it; compare the bipod legs.
 */
public final class Gh257AmatBipod implements Scenario {

    private static final int X = 1520;
    private static final int Y = 100;
    private static final int Z = 1560;

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        c.markLog();
        Fixtures.platform(c, X, Y, Z, 8);
        c.cmd("time set 6000");
        c.cmd("gamemode survival");
        c.teleport(X + 0.5, Y + 1, Z + 0.5);
        c.setOption("camera", "first_person");
        c.cmd("clear @s");
        c.cmd("give @s hbm:gun_amat");
        c.hotbar(2);
        c.look(0, 0);
        c.waitTicks(10);
        c.raw("{\"cmd\":\"clear_chat\"}");
        c.hotbar(1);
        c.waitTicks(8);
        c.screenshot("equipping");
        c.waitTicks(60);
        c.screenshot("equipped");
        c.waitTicks(60);
        c.screenshot("idle");
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]|NullPointer|ClassCast|IllegalState");
    }
}
