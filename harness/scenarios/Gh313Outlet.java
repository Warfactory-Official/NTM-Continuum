import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

public final class Gh313Outlet implements Scenario {
    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        Fixtures.platform(c, 0, 100, 0, 6);
        c.cmd("fill -5 101 -5 5 106 5 minecraft:air");
        c.cmd("time set noon");
        for (String item : new String[]{"foundry_outlet", "foundry_slagtap"}) {
            c.cmd("setblock 0 101 0 hbm:" + item + "[facing=west]");
            c.setOption("hide_gui", "true");
            try {
                checkSide(c, item + "-front", -0.4);
                checkSide(c, item + "-back", 2.4);
            } finally {
                c.setOption("hide_gui", "false");
            }
            Fixtures.giveOnly(c, "hbm:" + item, 1);
            c.lookAt(4, 102, 4);
            c.waitTicks(10);
            c.screenshot(item + "-held");
        }
        JsonObject page = new JsonObject();
        page.addProperty("page", 0);
        page.addProperty("filter", "foundry_");
        c.query("hbm_icon_audit", page);
        try {
            c.waitScreen("IconAuditScreen", 10_000L);
            c.waitTicks(5);
            c.screenshot("icons");
        } finally {
            JsonObject close = new JsonObject();
            close.addProperty("close", true);
            c.query("hbm_icon_audit", close);
        }
    }

    private static void checkSide(Client c, String name, double x) throws Exception {
        c.teleport(x, 101, 1.25);
        c.lookAt(0.5, 101.25, 0.5);
        int open = pixels(c, name + "-open");
        c.cmd("data merge block 0 101 0 {invert:1b}");
        int closed = pixels(c, name + "-closed");
        c.cmd("data merge block 0 101 0 {invert:0b}");
        int reopened = pixels(c, name + "-reopened");
        Expect.that(closed > Math.max(open, reopened) + 10,
                name + " gate pixels (open, closed, reopened) " + open + ", " + closed + ", " + reopened);
        c.cmd("data merge block 0 101 0 {filter:\"iron\"}");
        int filtered = pixels(c, name + "-filtered");
        Expect.that(filtered > reopened + 10, name + " filter pixels " + filtered + " vs " + reopened);
        c.cmd("data remove block 0 101 0 filter");
    }

    private static int pixels(Client c, String name) throws Exception {
        c.waitTicks(15);
        BufferedImage image = ImageIO.read(c.screenshot(name).toFile());
        int count = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int rgb = image.getRGB(x, y);
                if ((rgb >> 16 & 255) < 45 && (rgb >> 8 & 255) < 45 && (rgb & 255) < 45) count++;
            }
        }
        return count;
    }
}
