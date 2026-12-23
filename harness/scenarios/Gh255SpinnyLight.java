import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 255: a floor and a ceiling spinny light in a dark stone room, unpowered, powered white, red and orange (two frames apart to
 * show the turn). With GemRender shading the beams are spot lights; with {@code up --without gemrender} they are the
 * additive cones. Compare {@code off}, {@code white}, {@code red-a}/{@code red-b} and {@code orange}; {@code held} and
 * {@code icons} show the item next to the other lights.
 */
public final class Gh255SpinnyLight implements Scenario {

    private static final int X = 1340;
    private static final int Y = 100;
    private static final int Z = 1340;

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        c.markLog();
        String hideGui = c.setOption("hide_gui", "true");
        String forceload = (X - 8) + " " + (Z - 8) + " " + (X + 28) + " " + (Z + 28);
        try {
            c.cmd("forceload add " + forceload);
            c.cmd("gamemode creative");
            c.cmd("difficulty peaceful");
            c.cmd("time set 18000");
            c.cmd("gamerule advance_time false");
            c.cmd("gamerule doDaylightCycle false");
            c.cmd("fill " + X + " " + Y + " " + Z + " " + (X + 20) + " " + (Y + 8) + " " + (Z + 20) + " minecraft:air");
            c.cmd("fill " + X + " " + Y + " " + Z + " " + (X + 20) + " " + (Y + 8) + " " + (Z + 20) + " minecraft:stone hollow");
            c.cmd("clear @s");
            int lx = X + 10, ly = Y + 1, lz = Z + 10;
            c.cmd("setblock " + lx + " " + ly + " " + lz + " hbm:spinny_light[facing=up]");
            c.cmd("setblock " + lx + " " + (Y + 7) + " " + (lz - 4) + " hbm:spinny_light[facing=down]");
            c.teleport(X + 3.5, Y + 2, Z + 3.5);
            c.lookAt(lx + 0.5, ly + 0.5, lz + 0.5);
            c.setOption("camera", "first_person");
            c.waitTicks(60);
            c.screenshot("off");
            JsonObject off = query(c);
            System.out.println("off: " + off);
            Expect.that(off.get("loaded").getAsInt() >= 2, "the client tracks both lights: " + off);
            Expect.that(off.get("spots_last_frame").getAsInt() == 0, "no beams while unpowered: " + off);
            int conesOff = off.get("cones_drawn").getAsInt();

            c.cmd("setblock " + lx + " " + ly + " " + (lz + 1) + " minecraft:redstone_block");
            c.cmd("setblock " + (lx + 1) + " " + (Y + 7) + " " + (lz - 4) + " minecraft:redstone_block");
            c.waitTicks(40);
            c.screenshot("white");
            JsonObject white = query(c);
            System.out.println("white: " + white);
            boolean gem = white.get("shading").getAsBoolean();
            if (gem) Expect.that(white.get("spots_last_frame").getAsInt() == 4, "two spot lights per light: " + white);
            int cones = white.get("cones_drawn").getAsInt() - conesOff;
            if (gem) Expect.that(cones == 0, "no cones while shading: " + white);
            else Expect.that(cones > 0, "without shading the cones are drawn: " + white);

            c.cmd("data merge block " + lx + " " + ly + " " + lz + " {color:\"red\"}");
            c.waitTicks(20);
            c.screenshot("red-a");
            c.waitTicks(5);
            c.screenshot("red-b");

            c.cmd("data merge block " + lx + " " + ly + " " + lz + " {color:\"orange\"}");
            c.waitTicks(20);
            c.screenshot("orange");

            c.cmd("clear @s");
            c.cmd("give @s hbm:spinny_light");
            c.hotbar(1);
            c.setOption("hide_gui", "false");
            c.waitTicks(10);
            c.screenshot("held");
            JsonObject page = new JsonObject();
            page.addProperty("page", 0);
            page.addProperty("filter", "light");
            c.query("hbm_icon_audit", page);
            c.waitScreen("IconAuditScreen", 10_000L);
            c.waitTicks(4);
            c.screenshot("icons");
            JsonObject close = new JsonObject();
            close.addProperty("close", true);
            c.query("hbm_icon_audit", close);
            Expect.logCleanSinceMark(c, "(Exception|ERROR.*(hbm|golem|gemrender))");
        } finally {
            c.releaseAll();
            c.cmd("time set 6000");
            if (hideGui != null) c.setOption("hide_gui", hideGui);
            c.cmd("forceload remove " + forceload);
        }
    }

    private static JsonObject query(Client c) {
        return c.query("hbm_spinny_lights", new JsonObject());
    }
}
