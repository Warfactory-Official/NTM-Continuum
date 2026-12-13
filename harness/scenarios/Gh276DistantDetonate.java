import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Scenario;

import java.util.List;

/**
 * GitHub issue 276: a Tsar Bomba fired with the detonator from 450 blocks away, its chunk unloaded, froze the
 * integrated server for good. The server must keep answering commands while the crater runs, and the world
 * must still close.
 */
public final class Gh276DistantDetonate implements Scenario {

    private static final int X = 0;
    private static final int Y = 120;
    private static final int Z = 0;
    private static final int AWAY = 450;
    private static final long WATCH_MS = 180_000L;
    private static final long GAP_LIMIT_MS = 30_000L;

    @Override
    public void run(Client c) throws Exception {
        if (c.screenClass() != null && !c.inWorld()) c.joinWorld("harness", 180_000L);
        c.waitInWorld(180_000L);
        for (int i = 0; i < 3 && c.screenClass() != null; i++) { c.key("escape"); c.waitTicks(5); }
        c.useSeededWorld();
        c.resetWorld();
        c.cmd("gamemode creative");
        c.teleport(X + 0.5, Y + 4, Z - 4.5);
        c.waitTicks(100);
        c.cmd("fill " + (X - 3) + " " + (Y - 1) + " " + (Z - 3) + " " + (X + 3) + " " + (Y - 1) + " " + (Z + 3) + " minecraft:stone");
        c.cmd("setblock " + X + " " + Y + " " + Z + " hbm:nuke_tsar");
        c.waitTicks(4);
        String[][] fill = {{"0", "hbm:man_explosive8"}, {"1", "hbm:man_explosive8"}, {"2", "hbm:man_explosive8"},
                {"3", "hbm:man_explosive8"}, {"4", "hbm:man_core"}, {"5", "hbm:tsar_core"}};
        for (String[] f : fill) {
            c.cmd("item replace block " + X + " " + Y + " " + Z + " container." + f[0] + " with " + f[1] + " 1");
        }
        c.waitTicks(4);
        Expect.block(c, X, Y, Z, "hbm:nuke_tsar");

        c.markLog();
        c.cmd("clear");
        c.cmd("give @s hbm:detonator");
        c.hotbar(1);
        c.teleport(X + 0.5, Y, Z - 2.5);
        c.lookAt(X, Y, Z);
        c.waitTicks(10);
        c.keyDown("key.sneak");
        c.waitTicks(4);
        c.use();
        c.waitTicks(4);
        c.keyUp("key.sneak");
        Expect.that(String.join(" | ", c.logSinceMark("Position set")).contains("Position set"), "the detonator is bound");

        c.teleport(X + AWAY + 0.5, Y + 40, Z + 0.5);
        c.look(0, -90);
        c.waitTicks(600);

        c.markLog();
        c.use();
        long t0 = System.currentTimeMillis();
        long last = t0;
        long worstGap = 0;
        int answers = 0;
        int asked = 0;
        while (System.currentTimeMillis() - t0 < WATCH_MS) {
            c.cmd("time query gametime");
            asked++;
            Thread.sleep(5_000L);
            List<String> replies = c.logSinceMark("The time is");
            if (replies.size() > answers) {
                answers = replies.size();
                long now = System.currentTimeMillis();
                worstGap = Math.max(worstGap, now - last);
                last = now;
            }
        }
        worstGap = Math.max(worstGap, System.currentTimeMillis() - last);
        String chat = String.join(" | ", c.logSinceMark("Detonat"));
        List<String> nuke = c.logSinceMark("[NUKE]");
        System.out.println("[Gh276] chat " + chat);
        System.out.println("[Gh276] answered " + answers + " of " + asked + ", worst gap " + worstGap + " ms");
        nuke.forEach(l -> System.out.println("[Gh276] " + l));
        Expect.that(worstGap < GAP_LIMIT_MS, "the server kept answering (worst gap " + worstGap + " ms, "
                + answers + " of " + asked + " answered)");

        long l0 = System.currentTimeMillis();
        c.leaveWorld(120_000L);
        System.out.println("[Gh276] left the world in " + (System.currentTimeMillis() - l0) + " ms");
        Expect.that(!c.inWorld(), "left the world");
    }
}
