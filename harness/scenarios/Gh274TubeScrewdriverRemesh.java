import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/**
 * GitHub issue 274. A screwdriver click turns a tube next to a chest into a compressor, and the insertion nozzle must
 * show at once: the shot after the click has to match one taken after a neighbour change forced a re-mesh, and differ
 * from the plain tube.
 */
public final class Gh274TubeScrewdriverRemesh implements Scenario {

    private static final int Y = 100, G = Y + 1;
    private static final int LARGE_CHANGE = 40;

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(180_000L);
        c.markLog();
        Fixtures.platform(c, 0, Y, 0, 8);
        c.cmd("gamemode creative");
        c.cmd("time set noon");
        c.cmd("gamerule doDaylightCycle false");
        c.cmd("fill -4 " + G + " -4 4 " + (G + 4) + " 4 minecraft:air");
        Fixtures.setBlock(c, 1, G, 0, "minecraft:chest");
        Fixtures.setBlock(c, 0, G, 0, "hbm:pneumatic_tube");
        Fixtures.giveOnly(c, "hbm:screwdriver", 1);
        c.hotbar(1);
        String hideGui = c.setOption("hide_gui", "true");
        try {
            BufferedImage before = shot(c, "before");
            String plain = c.blockEntity(0, G, 0).toString();

            c.teleport(0.5, G + 2, 0.5);
            c.lookAt(0.5, G + 1, 0.5);
            Fixtures.waitForTarget(c, 0, G, 0);
            c.use(2);
            c.waitTicks(20);
            String server = c.blockEntity(0, G, 0).toString();
            Expect.that(!server.equals(plain), "the click made the tube a compressor: " + plain + " then " + server);
            BufferedImage clicked = shot(c, "clicked");

            // a neighbour change re-meshes the section, as breaking an adjacent block did for the reporter
            c.cmd("setblock 0 " + G + " -1 minecraft:stone");
            c.waitTicks(5);
            c.cmd("setblock 0 " + G + " -1 minecraft:air");
            c.waitTicks(10);
            BufferedImage forced = shot(c, "forced");

            double nozzle = changedFraction(before, forced);
            double stale = changedFraction(clicked, forced);
            System.out.println("[Gh274] nozzle " + nozzle + " clicked vs forced " + stale);
            Expect.that(nozzle > 0.01, "the nozzle changes the picture: " + nozzle);
            Expect.that(stale < nozzle / 4, "the click re-meshed the tube without a neighbour change: " + stale);
        } finally {
            if (hideGui != null) c.setOption("hide_gui", hideGui);
            c.cmd("setblock 0 " + G + " 0 minecraft:air");
            c.cmd("setblock 1 " + G + " 0 minecraft:air");
            c.cmd("clear @s");
        }
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]|NullPointer|ClassCast|IllegalState");
    }

    private static BufferedImage shot(Client c, String name) throws Exception {
        c.teleport(0.5, G, 2.5);
        c.waitTicks(2);
        c.lookAt(0.5, G + 0.5, 0.5);
        c.waitTicks(10);
        Path path = c.screenshot("gh274-" + name);
        return ImageIO.read(path.toFile());
    }

    /** Fraction of the centre's pixels that differ a lot between the two shots. */
    private static double changedFraction(BufferedImage a, BufferedImage b) {
        int w = a.getWidth(), h = a.getHeight();
        int changed = 0, total = 0;
        for (int y = h / 4; y < h * 3 / 4; y++) {
            for (int x = w / 4; x < w * 3 / 4; x++) {
                int p = a.getRGB(x, y), q = b.getRGB(x, y);
                int d = Math.max(Math.abs((p >> 16 & 255) - (q >> 16 & 255)),
                        Math.max(Math.abs((p >> 8 & 255) - (q >> 8 & 255)), Math.abs((p & 255) - (q & 255))));
                if (d > LARGE_CHANGE) changed++;
                total++;
            }
        }
        return changed / (double) total;
    }
}
