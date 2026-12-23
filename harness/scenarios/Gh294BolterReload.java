import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

/**
 * GitHub issue 294: the Bolter's magazine swings down and back during a reload (1.7 rotates it about -X), never through
 * the top of the gun. The strip of sky above the receiver must stay clear while the magazine is out.
 */
public final class Gh294BolterReload implements Scenario {

    private static final int X = 1600, Y = 100, Z = 1600;

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        c.markLog();
        Fixtures.platform(c, X, Y, Z, 8);
        c.cmd("time set 6000");
        c.cmd("weather clear");
        c.cmd("gamerule sendCommandFeedback false");
        c.cmd("gamerule send_command_feedback false");
        c.cmd("gamemode survival");
        c.teleport(X + 0.5, Y + 1, Z + 0.5);
        c.look(0, -10);
        c.waitTicks(5);
        c.raw("{\"cmd\":\"clear_chat\"}");
        try {
            double worst = 0D;
            // The magazine is out for half a second of wall time, so each reload is caught at one later moment.
            for (int tick = 9; tick <= 21; tick += 2) {
                c.cmd("clear @s");
                c.cmd("give @s hbm:gun_bolter");
                c.cmd("give @s hbm:ammo_standard_b75 64");
                c.hotbar(1);
                c.waitTicks(50);
                c.key("r");
                c.waitTicks(tick);
                worst = Math.max(worst, darkAbove(ImageIO.read(c.screenshot(String.format("reload-%02d", tick)).toFile())));
            }
            c.waitTicks(40);
            c.screenshot("loaded");
            System.out.println("[Gh294] " + c.node() + " dark share above the gun " + worst);
            Expect.that(worst < 0.02D, "the magazine crosses the sky above the gun: " + worst);
            Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]|NullPointer|ClassCast|IllegalState");
        } finally {
            c.cmd("clear @s");
            c.cmd("gamemode creative");
            c.cmd("gamerule sendCommandFeedback true");
            c.cmd("gamerule send_command_feedback true");
        }
    }

    /** Share of near-black pixels in the sky over the receiver, where 1.7 shows none. */
    private static double darkAbove(BufferedImage image) {
        int w = image.getWidth(), h = image.getHeight();
        int dark = 0, total = 0;
        for (int y = 0; y < h / 12; y++) {
            for (int x = w * 7 / 10; x < w; x++) {
                int rgb = image.getRGB(x, y);
                if ((rgb & 255) < 90) dark++;
                total++;
            }
        }
        return dark / (double) total;
    }
}
