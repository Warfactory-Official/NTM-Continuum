import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 271: a barrel knocked loose by an explosion is drawn as the barrel drum (1.7 renders the primed block
 * as its item), not as a cube wrapped in the drum's texture. Compare the frozen primed barrels with the placed ones.
 */
public final class Gh271PrimedBarrel implements Scenario {

    private static final int X = 1640;
    private static final int Y = 120;
    private static final int Z = 1640;
    private static final String[] BARRELS = {"yellow_barrel", "red_barrel", "vitrified_barrel"};
    private static final int[] KINDS = {22, 20, 23};

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        c.markLog();
        Fixtures.platform(c, X, Y, Z, 10);
        c.cmd("time set 6000");
        c.cmd("gamerule sendCommandFeedback false");
        c.cmd("gamemode creative");
        for (int i = 0; i < BARRELS.length; i++) {
            c.cmd("setblock " + (X - 3 + i * 3) + " " + (Y + 1) + " " + Z + " hbm:" + BARRELS[i]);
            c.cmd("summon hbm:entity_ntm_tnt_primed " + (X - 3 + i * 3 + 0.5) + " " + (Y + 3) + " " + (Z + 0.5)
                    + " {NoGravity:1b,fuse:400,kind:" + KINDS[i] + "}");
        }
        c.teleport(X + 0.5, Y + 3, Z + 7.5);
        c.lookAt(X + 0.5, Y + 2.5, Z + 0.5);
        c.waitTicks(4);
        c.cmd("tick freeze");
        c.waitTicks(10);
        c.screenshot("00-primed-barrels-frozen");
        c.cmd("kill @e[type=hbm:entity_ntm_tnt_primed]");
        c.cmd("tick unfreeze");
        c.cmd("gamerule sendCommandFeedback true");
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]|NullPointer|ClassCast|IllegalState");
    }
}
