import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

/**
 * GitHub issue 285: radiation fog turned black for the frame an item was picked up. Vanilla's pickup particle draws
 * before every mod particle layer and leaves the lightmap unbound, so the fog sampled a black lightmap. Radiation fog
 * fills the view; a held pickup particle (Core query {@code golem_pickup_particle}, below 26.1 only) must not darken the
 * frame against the fog alone.
 */
public final class Gh285FogPickup implements Scenario {

    private static final int X = 1850, Y = 100, Z = 1850, G = Y + 1;
    private static final double MAX_DARKENING = 3.0;

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(180_000L);
        if (c.screenClass() != null) { c.key("escape"); c.waitScreen("none", 5000); }
        Fixtures.platform(c, X, Y, Z, 48);
        c.cmd("gamerule sendCommandFeedback false");
        c.cmd("time set 6000");
        c.cmd("weather clear");
        String hideGui = c.setOption("hide_gui", "true");
        try {
            c.cmd("fill " + (X - 40) + " " + G + " " + (Z - 10) + " " + (X + 40) + " " + (G + 30) + " " + (Z + 45) + " minecraft:air");
            c.cmd("fill " + (X - 40) + " " + G + " " + (Z + 45) + " " + (X + 40) + " " + (G + 30) + " " + (Z + 45) + " minecraft:white_concrete");
            c.cmd("gamemode spectator");
            c.teleport(X + 0.5, G + 4, Z - 6.5);
            c.waitTicks(4);
            c.lookAt(X + 0.5, G + 4, Z + 45);
            c.send("clear_chat");
            c.waitTicks(20);
            BufferedImage clear = ImageIO.read(c.screenshot("gh285-00-clear").toFile());

            for (int fx = X - 10; fx <= X + 40; fx += 10) {
                for (int fz = Z + 10; fz <= Z + 60; fz += 10) {
                    JsonObject p = new JsonObject();
                    p.addProperty("x", fx + 0.5);
                    p.addProperty("y", G + 3.0);
                    p.addProperty("z", fz + 0.5);
                    p.addProperty("radfog", true);
                    c.query("hbm_haze", p);
                }
            }
            // 1.7's fade peaks at 200 ticks
            c.waitTicks(190);
            BufferedImage fog = ImageIO.read(c.screenshot("gh285-01-fog").toFile());
            double fogShift = meanUpper(fog) - meanUpper(clear);

            JsonObject p = new JsonObject();
            p.addProperty("x", X + 2.0);
            p.addProperty("y", G + 2.6);
            p.addProperty("z", Z - 3.0);
            p.addProperty("ticks", 60);
            JsonObject reply = c.query("golem_pickup_particle", p);
            boolean supported = reply.has("supported") && reply.get("supported").getAsBoolean();
            c.waitTicks(10);
            BufferedImage pickup = ImageIO.read(c.screenshot("gh285-02-pickup").toFile());
            c.waitTicks(60);
            BufferedImage after = ImageIO.read(c.screenshot("gh285-03-after").toFile());

            double base = (meanUpper(fog) + meanUpper(after)) / 2.0;
            double darkening = base - meanUpper(pickup);
            System.out.println("[Gh285] " + c.node() + " fog shifts the frame by " + String.format("%.2f", fogShift)
                    + ", pickup particle (supported " + supported + ") darkens it by " + String.format("%.2f", darkening));
            Expect.that(Math.abs(fogShift) > 1.0, "the radiation fog is visible: mean luma shift " + fogShift);
            Expect.that(darkening < MAX_DARKENING, "the fog keeps its light while an item is picked up: darkened by "
                    + darkening + ", allowed " + MAX_DARKENING);
        } finally {
            c.cmd("gamemode creative");
            if (hideGui != null) c.setOption("hide_gui", hideGui);
        }
    }

    // The upper 60% of the frame: the pickup particle's item sits below it.
    private static double meanUpper(BufferedImage img) {
        long sum = 0;
        int n = 0;
        for (int y = 0; y < img.getHeight() * 6 / 10; y++) {
            for (int x = 0; x < img.getWidth(); x++, n++) sum += luma(img.getRGB(x, y));
        }
        return (double) sum / n;
    }

    private static int luma(int rgb) {
        return ((rgb >> 16 & 255) * 3 + (rgb >> 8 & 255) * 6 + (rgb & 255)) / 10;
    }
}
