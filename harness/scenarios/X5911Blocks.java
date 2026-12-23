import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * The 1.7 X5911 block changes in a real client: the cable and pipe gauges show their gauge face on the item icon and on
 * the placed block's front, and a red crate opened with a crowbar gives three items from its pool (1.7 X5911 rolls
 * three; before it gave the whole list).
 */
public final class X5911Blocks implements Scenario {

    private static final int Y = 100, G = 101;
    private static final String[] GAUGES = {"red_cable_gauge", "fluid_duct_gauge"};

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        if (c.screenClass() != null) c.key("escape");
        c.markLog();
        Fixtures.platform(c, 0, Y, 0, 12);
        c.cmd("gamerule sendCommandFeedback false");
        List<String> bad = new ArrayList<>();
        try {
            icons(c, bad);
            placedGauges(c);
            redCrates(c, bad);
        } finally {
            c.cmd("gamemode creative");
            c.cmd("gamerule sendCommandFeedback true");
            c.cmd("kill @e[type=item]");
        }
        Expect.logCleanSinceMark(c, "(?i)exception.*(gauge|crate|pool)|/(ERROR|FATAL)[]].*hbm");
        Expect.that(bad.isEmpty(), String.join("; ", bad));
    }

    /** Each icon drawn on two backdrops: the pixels that agree are the icon. The gauge face carries a red needle. */
    private void icons(Client c, List<String> bad) throws Exception {
        String filter = "^hbm:(" + String.join("|", GAUGES) + ")$";
        try {
            JsonObject page = page(c, false, filter);
            BufferedImage shot = ImageIO.read(c.screenshot("00-gauge-icons").toFile());
            page(c, true, filter);
            BufferedImage alt = ImageIO.read(c.screenshot("01-gauge-icons-alt").toFile());
            double scale = shot.getWidth() / page.get("gui_width").getAsDouble();
            int px = (int) Math.round(scale);
            for (JsonElement e : page.getAsJsonArray("slots")) {
                JsonObject slot = e.getAsJsonObject();
                String id = slot.get("id").getAsString();
                int x0 = (int) Math.round(slot.get("x").getAsInt() * scale), y0 = (int) Math.round(slot.get("y").getAsInt() * scale);
                int opaque = 0, red = 0;
                for (int y = 0; y < 16 * px; y++) for (int x = 0; x < 16 * px; x++) {
                    int a = shot.getRGB(x0 + x, y0 + y), b = alt.getRGB(x0 + x, y0 + y);
                    if (diff(a, b) > 24) continue;
                    opaque++;
                    int r = a >> 16 & 255, g = a >> 8 & 255, bl = a & 255;
                    if (r > 150 && g < 70 && bl < 70) red++;
                }
                System.out.println("[X5911Blocks] " + c.node() + " " + id + " opaque=" + opaque + " red=" + red);
                if (opaque < 150 * px * px) bad.add(id + " icon draws only " + opaque + " px");
            }
        } finally {
            JsonObject close = new JsonObject();
            close.addProperty("close", true);
            c.query("hbm_icon_audit", close);
            c.waitTicks(3);
        }
    }

    private static JsonObject page(Client c, boolean alt, String filter) {
        JsonObject params = new JsonObject();
        params.addProperty("page", 0);
        params.addProperty("alt", alt);
        params.addProperty("filter", filter);
        JsonObject reply = c.query("hbm_icon_audit", params);
        c.waitScreen("IconAuditScreen", 10_000L);
        c.waitTicks(4);
        return reply;
    }

    /** Placed by hand facing the player, so the gauge face points back at the camera. */
    private void placedGauges(Client c) {
        int x = -2;
        for (String id : GAUGES) {
            Fixtures.giveOnly(c, "hbm:" + id, 1);
            c.teleport(x + 0.5, G, -2.5);
            c.waitTicks(2);
            c.lookAt(x + 0.5, Y + 0.98, 0.5);
            Fixtures.waitForTarget(c, x, Y, 0);
            c.use(2);
            c.waitTicks(3);
            x += 3;
        }
        c.cmd("clear");
        c.teleport(0.5, G, -3.5);
        c.lookAt(0.5, G + 0.5, 0.5);
        c.waitTicks(20);
        c.screenshot("10-gauges-placed");
    }

    /** Three red crates in a row, each opened with a crowbar; every crate's loot is three single items. */
    private void redCrates(Client c, List<String> bad) {
        c.cmd("kill @e[type=item]");
        for (int i = 0; i < 3; i++) {
            int x = -6 + i * 6, z = 6;
            Fixtures.setBlock(c, x, G, z, "hbm:crate_red");
            Fixtures.giveOnly(c, "hbm:crowbar", 1);
            c.teleport(x + 0.5, G, z - 2.5);
            c.waitTicks(2);
            c.lookAt(x + 0.5, G + 0.5, z + 0.01);
            Fixtures.waitForTarget(c, x, G, z);
            c.use(2);
            c.waitTicks(4);
            c.screenshot("2" + i + "-red-crate-opened");
            String block = c.block(x, G, z).get("block").getAsString();
            if (!block.equals("minecraft:air")) bad.add("the crowbar did not open red crate " + i + ": " + block);
            List<String> loot = loot(c, x, z);
            System.out.println("[X5911Blocks] " + c.node() + " red crate " + i + " gave " + loot);
            if (loot.size() != 3) bad.add("red crate " + i + " gave " + loot.size() + " items, 1.7 X5911 gives 3: " + loot);
        }
        c.cmd("clear");
    }

    /** Walks onto the opened crate and lists what was picked up, one entry per item. */
    private static List<String> loot(Client c, int x, int z) {
        c.teleport(x + 0.5, G, z + 0.5);
        c.waitTicks(40);
        List<String> items = new ArrayList<>();
        for (JsonElement e : c.inventory().getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            String id = s.get("id").getAsString();
            if (id.equals("hbm:crowbar")) continue;
            for (int i = 0; i < s.get("count").getAsInt(); i++) items.add(id);
        }
        return items;
    }

    private static int diff(int a, int b) {
        return Math.abs((a >> 16 & 255) - (b >> 16 & 255)) + Math.abs((a >> 8 & 255) - (b >> 8 & 255))
                + Math.abs((a & 255) - (b & 255));
    }
}
