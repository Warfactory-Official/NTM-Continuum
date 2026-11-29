import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

/**
 * Golem Core {@code BodyAnimations.BENDS}: modelled suits on armour stands, drawn uncut, cut at the joints with every
 * limb straight, and bent (query {@code hbm_limb_bends}). Cut and straight must look as uncut; bent must not.
 */
public final class ArmorLimbBends implements Scenario {

    private static final String[][] SETS = {
            {"t51_helmet", "t51_plate", "t51_legs", "t51_boots"},
            {"hev_helmet", "hev_plate", "hev_legs", "hev_boots"},
            {"ajr_helmet", "ajr_plate", "ajr_legs", "ajr_boots"},
    };
    private static final String[] SLOTS = {"head", "chest", "legs", "feet"};

    @Override
    public void run(Client c) throws Exception {
        c.markLog();
        if (c.screenClass() != null) { c.key("escape"); c.waitScreen("none", 5000); }
        Fixtures.platform(c, 0, 100, 0, 24);
        c.cmd("gamemode spectator");
        c.cmd("time set noon");
        c.cmd("gamerule doDaylightCycle false");
        c.cmd("weather clear");
        String hideGui = c.setOption("hide_gui", "true");
        try {
            c.cmd("kill @e[type=armor_stand]");
            for (int i = 0; i < SETS.length; i++) {
                double x = i * 2 - 1.5;
                c.cmd("summon armor_stand " + x + " 101 -9.5 {NoGravity:1b,ShowArms:1b,Tags:[\"lb\"],Rotation:[150f,0f]}");
                for (int s = 0; s < SLOTS.length; s++) {
                    c.cmd("item replace entity @e[tag=lb,limit=1,sort=nearest,x=" + x + ",y=101,z=-9.5] armor." + SLOTS[s]
                            + " with hbm:" + SETS[i][s]);
                }
            }
            c.teleport(0.5, 101, -14.5);
            c.look(0, 10);

            BufferedImage uncut = shot(c, "uncut", bends(true, 0));
            BufferedImage straight = shot(c, "cut-straight", bends(false, 0));
            BufferedImage bent = shot(c, "bent", bends(false, 60));
            int same = changed(uncut, straight), moved = changed(uncut, bent);
            System.out.println("[ArmorLimbBends] " + c.node() + ": cut and straight differs by " + same
                    + " px, bent by " + moved + " px");
            Expect.that(same <= 40, "cut but straight suits must look as uncut: " + same + " px differ");
            Expect.that(moved >= 3000, "bent suits must follow the bend: only " + moved + " px differ");
        } finally {
            c.query("hbm_limb_bends", bends(true, 0));
            c.cmd("kill @e[type=armor_stand]");
            if (hideGui != null) c.setOption("hide_gui", hideGui);
        }
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]|Exception");
    }

    private static JsonObject bends(boolean off, float degrees) {
        JsonObject p = new JsonObject();
        if (off) p.addProperty("off", true);
        else p.addProperty("degrees", degrees);
        return p;
    }

    private static BufferedImage shot(Client c, String name, JsonObject bends) throws Exception {
        c.query("hbm_limb_bends", bends);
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
