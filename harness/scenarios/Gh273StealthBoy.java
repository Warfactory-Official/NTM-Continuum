import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

/**
 * GitHub issue 273: the stealth boy gives Invisibility II, and 1.7 skips the whole player render above level I, armour
 * and held items included. Shot from the front: diamond armour shows under Invisibility I, and after using the stealth
 * boy the frame must match one with no player at all.
 */
public final class Gh273StealthBoy implements Scenario {

    @Override
    public void run(Client c) throws Exception {
        c.markLog();
        if (c.screenClass() != null) { c.key("escape"); c.waitScreen("none", 5000); }
        Fixtures.platform(c, 0, 100, 0, 12);
        c.cmd("gamemode survival");
        c.cmd("time set noon");
        c.cmd("gamerule doDaylightCycle false");
        c.cmd("weather clear");
        c.cmd("clear");
        c.cmd("effect clear @s");
        c.teleport(0.5, 101, 0.5);
        c.look(0, -40);
        String hideGui = c.setOption("hide_gui", "true");
        String clouds = c.setOption("clouds", "off");
        String camera = c.setOption("camera", "third_person_front");
        try {
            c.cmd("effect give @s minecraft:invisibility 120 1 true");
            BufferedImage empty = shot(c, "1-no-player");
            c.cmd("effect clear @s");

            for (String[] piece : new String[][] {{"head", "diamond_helmet"}, {"chest", "diamond_chestplate"},
                    {"legs", "diamond_leggings"}, {"feet", "diamond_boots"}}) {
                c.cmd("item replace entity @s armor." + piece[0] + " with minecraft:" + piece[1]);
            }
            c.cmd("effect give @s minecraft:invisibility 120 0 true");
            BufferedImage plain = shot(c, "2-invisibility-1-armour");
            c.cmd("effect clear @s");

            c.cmd("item replace entity @s weapon.mainhand with hbm:stealth_boy");
            c.waitTicks(2);
            c.use();
            BufferedImage stealth = shot(c, "3-stealth-boy-armour");

            int shown = changed(empty, plain), hidden = changed(empty, stealth);
            System.out.println("[Gh273StealthBoy] " + c.node() + ": invisibility I differs by " + shown
                    + " px, stealth boy by " + hidden + " px");
            Expect.that(shown >= 2000, "armour must show under invisibility I: only " + shown + " px differ");
            Expect.that(hidden <= 300, "the stealth boy must hide the armoured player: " + hidden + " px differ");
        } finally {
            if (camera != null) c.setOption("camera", camera);
            if (clouds != null) c.setOption("clouds", clouds);
            if (hideGui != null) c.setOption("hide_gui", hideGui);
            c.cmd("effect clear @s");
            c.cmd("clear");
            c.cmd("gamemode creative");
        }
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]|Exception");
    }

    private static BufferedImage shot(Client c, String name) throws Exception {
        c.waitTicks(20);
        return ImageIO.read(c.screenshot(name).toFile());
    }

    private static int changed(BufferedImage a, BufferedImage b) {
        int count = 0;
        for (int y = 0; y < Math.min(a.getHeight(), b.getHeight()); y++) {
            for (int x = 0; x < Math.min(a.getWidth(), b.getWidth()); x++) {
                int p = a.getRGB(x, y), q = b.getRGB(x, y);
                int d = Math.abs((p >> 16 & 255) - (q >> 16 & 255)) + Math.abs((p >> 8 & 255) - (q >> 8 & 255))
                        + Math.abs((p & 255) - (q & 255));
                if (d > 24) count++;
            }
        }
        return count;
    }
}
