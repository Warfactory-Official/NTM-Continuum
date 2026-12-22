import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Scenario;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * GitHub issue 304. Two singularities whose lens quads overlap must both show, whichever spawned first, in air and
 * through a translucent layer; and turning away from a digamma quasar must not paint patches of one colour at the screen's side.
 */
public final class Gh304BlackHoles implements Scenario {

    private static final int X = 3600;
    private static final int Z = 3600;
    private static final String HOLE = "hbm:entity_black_hole";
        private static final String QUASAR = "hbm:entity_digamma_quasar";

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        c.cmd("gamemode creative");
        c.cmd("time set noon");
        c.cmd("gamerule doDaylightCycle false");
        String hideGui = c.setOption("hide_gui", "true");
        c.markLog();
        try {
            c.teleport(X + 0.5, 112, Z - 11.5);
            c.waitTicks(40);
            c.cmd("setblock " + X + " 111 " + (Z - 12) + " minecraft:glass");
            pair(c, "air");
            layer(c, "minecraft:light_blue_stained_glass");
            pair(c, "glass");
            layer(c, "minecraft:air");
            turnAway(c);
            List<String> errors = c.logSinceMark("World effects submitted without|GL error|OpenGL debug message");
            Expect.that(errors.isEmpty(), "no render errors: " + errors);
        } finally {
            clear(c);
            layer(c, "minecraft:air");
            if (hideGui != null) c.setOption("hide_gui", hideGui);
        }
    }

    /**
     * The black hole's quad covers the quasar behind it; both must show in both spawn orders. They stand just out of
     * each other's pull (15 blocks), or they fling each other away.
     */
    private static void pair(Client c, String name) throws Exception {
        for (boolean nearFirst : new boolean[] {true, false}) {
            clear(c);
            if (nearFirst) {
                summon(c, HOLE, -3, -2);
                summon(c, QUASAR, 4, 12);
            } else {
                summon(c, QUASAR, 4, 12);
                summon(c, HOLE, -3, -2);
            }
            c.waitTicks(10);
            c.teleport(X + 0.5, 112, Z - 11.5);
            c.lookAt(X + 0.5, 114, Z + 5.5);
            c.waitTicks(8);
            BufferedImage shot = shot(c, "pair-" + name + (nearFirst ? "-near-first" : "-far-first"));
            // facing south: the quasar's red rim left of the black hole's disc, the black hole's shadow right of the middle
            int quasar = 0, hole = 0;
            for (int y = 0; y < shot.getHeight(); y++) {
                for (int x = 0; x < shot.getWidth(); x++) {
                    int rgb = shot.getRGB(x, y), r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
                    if (x < shot.getWidth() * 0.42 && r > g + 30) quasar++;
                    if (x > shot.getWidth() / 2 && r + g + b < 200) hole++;
                }
            }
            String result = c.node() + " " + name + " nearFirst=" + nearFirst + " quasar=" + quasar + " hole=" + hole;
            System.out.println("[Gh304] " + result);
            Expect.that(quasar > 300 && hole > 1000, "both show: " + result);
        }
    }

    private static void turnAway(Client c) throws Exception {
        clear(c);
        c.cmd("summon " + QUASAR + " " + (X + 0.5) + " 114 " + (Z + 50.5) + " {size:5f,breaksBlocks:0b}");
        c.waitTicks(10);
        for (int distance : new int[] {70, 30}) {
            double z = Z + 50.5 - distance;
            c.cmd("setblock " + X + " 111 " + (int) Math.floor(z) + " minecraft:glass");
            c.teleport(X + 0.5, 112, z);
            for (int yaw : new int[] {0, 45, 60, 75, 85, 95}) {
                double a = Math.toRadians(yaw);
                c.lookAt(X + 0.5 + Math.sin(a) * 100, 105, z + Math.cos(a) * 100);
                c.waitTicks(6);
                shot(c, "quasar-" + distance + "-yaw-" + yaw);
            }
        }
    }

    private static BufferedImage shot(Client c, String name) throws Exception {
        Path path = c.screenshot(name);
        return ImageIO.read(path.toFile());
    }

    private static void summon(Client c, String type, int x, int z) {
        c.cmd("summon " + type + " " + (X + x + 0.5) + " 114 " + (Z + z + 0.5) + " {size:1f,breaksBlocks:0b}");
        c.waitTicks(4);
    }

    private static void layer(Client c, String block) {
        c.cmd("fill " + (X - 14) + " 103 " + (Z - 7) + " " + (X + 16) + " 126 " + (Z - 6) + " " + block);
        c.waitTicks(10);
    }

    private static void clear(Client c) {
        for (String type : new String[] {HOLE, QUASAR}) c.cmd("kill @e[type=" + type + "]");
        c.waitTicks(3);
    }
}
