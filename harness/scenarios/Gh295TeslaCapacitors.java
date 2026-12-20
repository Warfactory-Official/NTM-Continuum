import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * GitHub issue 295: the tesla cannon's cog carries one capacitor per round the player holds, up to eight (1.7
 * ItemRenderTeslaCannon). Each count up to six must change the picture, and a shot shows the count before it was fired.
 */
public final class Gh295TeslaCapacitors implements Scenario {

    private static final int X = 1640, Y = 100, Z = 1600;
    private static final int[] COUNTS = {1, 2, 3, 4, 5, 6, 7, 8, 20};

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
        c.look(0, 0);
        c.cmd("clear @s");
        c.cmd("give @s hbm:gun_tesla_cannon");
        c.hotbar(1);
        c.waitTicks(60);
        c.raw("{\"cmd\":\"clear_chat\"}");
        try {
            BufferedImage previous = ImageIO.read(c.screenshot("count-00").toFile());
            List<String> same = new ArrayList<>();
            for (int count : COUNTS) {
                c.cmd("item replace entity @s hotbar.4 with hbm:ammo_standard_capacitor " + count);
                c.waitTicks(10);
                BufferedImage shot = ImageIO.read(c.screenshot(String.format("count-%02d", count)).toFile());
                int changed = changedOnCog(previous, shot);
                System.out.println("[Gh295] " + c.node() + " count " + count + " changed " + changed + " px");
                // The first capacitor sits behind the body, and the belt stops at eight.
                if (count > 1 && count <= 6 && changed < 150) same.add(count + " (" + changed + " px)");
                previous = shot;
            }
            c.cmd("item replace entity @s hotbar.4 with hbm:ammo_standard_capacitor 8");
            c.waitTicks(10);
            c.attack(2);
            for (int i = 0; i < 6; i++) {
                c.screenshot("fire-" + i);
                c.waitTicks(1);
            }
            Expect.that(same.isEmpty(), "the belt did not change at count " + same);
            Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]|NullPointer|ClassCast|IllegalState");
        } finally {
            c.releaseAll();
            c.cmd("clear @s");
            c.cmd("gamemode creative");
            c.cmd("gamerule sendCommandFeedback true");
            c.cmd("gamerule send_command_feedback true");
        }
    }

    private static int changedOnCog(BufferedImage a, BufferedImage b) {
        int w = a.getWidth(), h = a.getHeight(), changed = 0;
        for (int y = h / 2; y < h * 92 / 100; y++) {
            for (int x = w / 2; x < w * 65 / 100; x++) {
                int p = a.getRGB(x, y), q = b.getRGB(x, y);
                int d = Math.abs((p >> 16 & 255) - (q >> 16 & 255)) + Math.abs((p >> 8 & 255) - (q >> 8 & 255))
                        + Math.abs((p & 255) - (q & 255));
                if (d > 45) changed++;
            }
        }
        return changed;
    }
}
