import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

/**
 * GitHub issue 240: cooling-tower steam and the other faint particles vanished under an Iris/Oculus shader pack. A part
 * emitter on its cooling-tower plume (1.7 {@code PartEmitter} effect 3) and on its grey smoke column (effect 2) stands
 * before a black and a white wall; the plume must change the frame against the emitter switched off, with and without a
 * pack. Then 1.7's white-phosphorus haze (peak alpha 0.025, below a pack's 0.1 alpha test) must change the frame too. Run with {@code ORG_GRADLE_PROJECT_shaders.run=true} and {@code enableShaders=true} in the run's
 * {@code config/iris.properties} (Forge: {@code oculus.properties}) for the pack half.
 */
public final class Gh240FaintParticlesShaders implements Scenario {

    private static final int X = 1800, Y = 100, Z = 1800, G = Y + 1;
    private static final int PLUME_PIXELS = 4000;
    private static final int HAZE_PIXELS = 2000;

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(180_000L);
        if (c.screenClass() != null) { c.key("escape"); c.waitScreen("none", 5000); }
        Fixtures.platform(c, X, Y, Z, 24);
        c.cmd("gamerule sendCommandFeedback false");
        c.cmd("time set 6000");
        c.cmd("weather clear");
        String hideGui = c.setOption("hide_gui", "true");
        try {
            boolean pack = c.query("gem", new JsonObject()).get("shaderPack").getAsBoolean();
            c.cmd("fill " + (X - 24) + " " + G + " " + (Z - 24) + " " + (X + 24) + " " + (G + 30) + " " + (Z + 24) + " minecraft:air");
            c.cmd("fill " + (X - 16) + " " + G + " " + (Z + 10) + " " + X + " " + (G + 24) + " " + (Z + 10) + " minecraft:black_concrete");
            c.cmd("fill " + (X + 1) + " " + G + " " + (Z + 10) + " " + (X + 16) + " " + (G + 24) + " " + (Z + 10) + " minecraft:white_concrete");
            Fixtures.setBlock(c, X - 4, G, Z, "hbm:part_emitter");
            Fixtures.setBlock(c, X + 5, G, Z, "hbm:part_emitter");
            c.cmd("gamemode spectator");
            c.teleport(X + 0.5, G + 4, Z - 14.5);
            c.waitTicks(4);
            c.lookAt(X + 0.5, G + 6, Z + 10);
            c.send("clear_chat");
            c.waitTicks(40);
            BufferedImage off = ImageIO.read(c.screenshot("gh240-00-off").toFile());

            c.cmd("data merge block " + (X - 4) + " " + G + " " + Z + " {effect:3}");
            c.cmd("data merge block " + (X + 5) + " " + G + " " + Z + " {effect:2}");
            int best = 0;
            for (int i = 1; i <= 8; i++) {
                c.waitTicks(20);
                BufferedImage frame = ImageIO.read(c.screenshot("gh240-" + String.format("%02d", i)).toFile());
                best = Math.max(best, changed(off, frame));
            }
            System.out.println("[Gh240] " + c.node() + " shader pack " + pack + ": plume changes " + best + " px");
            Expect.that(best >= PLUME_PIXELS, "the steam and smoke plumes are drawn (pack " + pack + "): " + best
                    + " px changed, need " + PLUME_PIXELS);
            haze(c, pack);
        } finally {
            c.cmd("data merge block " + (X - 4) + " " + G + " " + Z + " {effect:0}");
            c.cmd("data merge block " + (X + 5) + " " + G + " " + Z + " {effect:0}");
            c.cmd("gamemode creative");
            if (hideGui != null) c.setOption("hide_gui", hideGui);
        }
    }

    private static void haze(Client c, boolean pack) throws Exception {
        c.cmd("data merge block " + (X - 4) + " " + G + " " + Z + " {effect:0}");
        c.cmd("data merge block " + (X + 5) + " " + G + " " + Z + " {effect:0}");
        c.waitTicks(400);
        BufferedImage off = ImageIO.read(c.screenshot("gh240-haze-00-off").toFile());
        for (int i = 0; i < 24; i++) {
            JsonObject p = new JsonObject();
            p.addProperty("x", X - 11.5 + (i % 6) * 4.5);
            p.addProperty("y", G + 2.5 + (i / 6) * 3);
            p.addProperty("z", Z + 6.5);
            p.addProperty("age", 200);
            c.query("hbm_haze", p);
        }
        int best = 0;
        double mean = 0;
        for (int i = 1; i <= 3; i++) {
            c.waitTicks(10);
            BufferedImage frame = ImageIO.read(c.screenshot("gh240-haze-" + String.format("%02d", i)).toFile());
            best = Math.max(best, changedOnBlackWall(off, frame));
            mean = Math.max(mean, meanOnBlackWall(off, frame));
        }
        System.out.println("[Gh240] " + c.node() + " shader pack " + pack + ": haze changes " + best + " px, mean luma "
                + String.format("%.2f", mean));
        Expect.that(best >= HAZE_PIXELS, "the haze is drawn (pack " + pack + "): " + best + " px changed, need " + HAZE_PIXELS);
    }

    // The upper black wall: the haze's lava drips stay near the ground.
    private static int changedOnBlackWall(BufferedImage base, BufferedImage frame) {
        int count = 0;
        int w = base.getWidth(), h = base.getHeight();
        for (int y = h * 3 / 100; y < h * 45 / 100; y++) {
            for (int x = w / 2; x < w * 73 / 100; x++) {
                if (Math.abs(luma(base.getRGB(x, y)) - luma(frame.getRGB(x, y))) > 3) count++;
            }
        }
        return count;
    }

    private static double meanOnBlackWall(BufferedImage base, BufferedImage frame) {
        long sum = 0;
        int w = base.getWidth(), h = base.getHeight(), n = 0;
        for (int y = h * 3 / 100; y < h * 45 / 100; y++) {
            for (int x = w / 2; x < w * 73 / 100; x++, n++) sum += luma(frame.getRGB(x, y)) - luma(base.getRGB(x, y));
        }
        return (double) sum / n;
    }

    /** Pixels whose brightness moved by more than 16 against the frame with the emitters off. */
    private static int changed(BufferedImage base, BufferedImage frame) {
        int w = Math.min(base.getWidth(), frame.getWidth()), h = Math.min(base.getHeight(), frame.getHeight());
        int count = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (Math.abs(luma(base.getRGB(x, y)) - luma(frame.getRGB(x, y))) > 16) count++;
            }
        }
        return count;
    }

    private static int luma(int rgb) {
        return ((rgb >> 16 & 255) * 3 + (rgb >> 8 & 255) * 6 + (rgb & 255)) / 10;
    }
}
