import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/**
 * The reloads next to GitHub issue 294's: the MAS-36's rounds follow their own path beside the stripper clip and vanish
 * into the receiver, and the double barrel's lever turns about its own axle instead of floating beside the barrels.
 * One reload per shot; the rounds are compared by eye with 1.7's ItemRenderMAS36.
 */
public final class Gh294ClipReloads implements Scenario {

    private static final int X = 1760, Y = 100, Z = 1600;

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
        try {
            reload(c, "gun_mas36", "ammo_standard_r762_sp", 8, 14, 20, 26, 30, 34);
            Path open = reload(c, "gun_double_barrel", "ammo_standard_g10", 28, 6, 22, 16, 10, 13);
            int stray = besideBarrels(ImageIO.read(open.toFile()));
            System.out.println("[Gh294] " + c.node() + " beside the open barrels " + stray + " px");
            Expect.that(stray < 20, "the lever floats beside the barrels: " + stray + " px");
            Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]|NullPointer|ClassCast|IllegalState");
        } finally {
            c.cmd("clear @s");
            c.cmd("gamemode creative");
            c.cmd("gamerule sendCommandFeedback true");
            c.cmd("gamerule send_command_feedback true");
        }
    }

    private static Path reload(Client c, String gun, String ammo, int... ticks) {
        Path last = null;
        for (int tick : ticks) {
            c.cmd("clear @s");
            c.cmd("give @s hbm:" + gun);
            c.cmd("give @s hbm:" + ammo + " 64");
            c.hotbar(1);
            c.waitTicks(50);
            c.key("r");
            c.waitTicks(tick);
            last = c.screenshot(String.format("%s-%02d", gun, tick));
        }
        c.waitTicks(60);
        c.screenshot(gun + "-loaded");
        return last;
    }

    /** Pixels that are not sky left of the broken-open barrels. */
    private static int besideBarrels(BufferedImage image) {
        int w = image.getWidth(), h = image.getHeight(), count = 0;
        for (int y = h * 62 / 100; y < h * 75 / 100; y++) {
            for (int x = w * 48 / 100; x < w * 53 / 100; x++) {
                int rgb = image.getRGB(x, y);
                if ((rgb & 255) - (rgb >> 16 & 255) < 30) count++;
            }
        }
        return count;
    }
}
