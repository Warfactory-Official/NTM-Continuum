import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;
import java.util.ArrayList;
import java.util.List;

/**
 * GitHub issue 299: a draining drain pipe shows its fluid at the outlet, as 1.7 does for every fluid: a puff for a
 * gaseous one, splashes in the fluid's colour for any other. 1.7 scales a splash's colour by 0.8 to 1.
 */
public final class Gh299DrainStream implements Scenario {

    private static final int X = 1680, Y = 100, Z = 1600, D = Y + 4;

    private record Fluid(String id, int color, boolean gas) {}

    private static final Fluid[] FLUIDS = {
            new Fluid("hbm:oxygen", 0x98bdf9, false), new Fluid("hbm:vitriol", 0x6E5222, false),
            new Fluid("minecraft:water", 0x3333FF, false), new Fluid("hbm:oil", 0x020202, false),
            new Fluid("hbm:hydrogen", 0x4286f4, false), new Fluid("hbm:steam", 0xe5e5e5, true)};

    /** Facing, then the outlet's offset from the core's centre: 2.5 blocks behind it. */
    private static final String[] FACINGS = {"north", "south", "west", "east"};
    private static final int[][] OUT = {{0, 1}, {0, -1}, {1, 0}, {-1, 0}};

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        c.markLog();
        Fixtures.platform(c, X, Y, Z, 10);
        c.cmd("time set 6000");
        c.cmd("weather clear");
        c.cmd("gamerule sendCommandFeedback false");
        c.cmd("gamerule send_command_feedback false");
        String gui = c.setOption("hide_gui", "true");
        c.cmd("gamemode spectator");
        List<String> failures = new ArrayList<>();
        try {
            for (Fluid fluid : FLUIDS) drain(c, fluid, 0, failures);
            for (int facing = 1; facing < 4; facing++) drain(c, FLUIDS[0], facing, failures);
        } finally {
            c.cmd("fill " + (X - 6) + " " + (Y + 1) + " " + (Z - 6) + " " + (X + 6) + " " + (Y + 7) + " " + (Z + 6) + " minecraft:air");
            c.setOption("hide_gui", gui);
            c.cmd("gamemode creative");
            c.cmd("gamerule sendCommandFeedback true");
            c.cmd("gamerule send_command_feedback true");
        }
        Expect.that(failures.isEmpty(), "drain effects: " + failures);
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]|NullPointer|ClassCast|IllegalState");
    }

    private static void drain(Client c, Fluid fluid, int facing, List<String> failures) {
        String label = fluid.id.substring(fluid.id.indexOf(':') + 1) + "-" + FACINGS[facing];
        c.cmd("fill " + (X - 6) + " " + (Y + 1) + " " + (Z - 6) + " " + (X + 6) + " " + (Y + 7) + " " + (Z + 6) + " minecraft:air");
        for (int i = 0; i < 60 && effects(c, "towers").size() + effects(c, "splashes").size() > 0; i++) c.waitTicks(5);
        Fixtures.setBlock(c, X, D, Z, "hbm:machine_drain[facing=" + FACINGS[facing] + "]");
        double ox = X + 0.5 + OUT[facing][0] * 2.5, oz = Z + 0.5 + OUT[facing][1] * 2.5;
        c.teleport(ox + 2.6, D - 1.9, oz + 1.8);
        c.waitTicks(3);
        c.lookAt(ox, D - 0.9, oz);
        c.waitTicks(5);
        for (int i = 0; i < 5; i++) {
            c.cmd("data merge block " + X + " " + D + " " + Z + " {t:2000,t_max:2000,t_type:\"" + fluid.id + "\"}");
            c.waitTicks(5);
        }
        JsonArray found = effects(c, fluid.gas ? "towers" : "splashes");
        JsonArray wrong = effects(c, fluid.gas ? "splashes" : "towers");
        c.screenshot(label);
        double nearest = Double.MAX_VALUE;
        boolean coloured = true;
        for (JsonElement e : found) {
            JsonObject p = e.getAsJsonObject();
            nearest = Math.min(nearest, Math.hypot(p.get("x").getAsDouble() - ox, p.get("z").getAsDouble() - oz));
            if (!fluid.gas) coloured &= shadeOf(p.get("color").getAsInt(), fluid.color);
        }
        System.out.println("[Gh299] " + c.node() + " " + label + ": " + found.size() + " effects, nearest to the outlet "
                + nearest + ", first " + (found.isEmpty() ? "none" : found.get(0)));
        if (found.size() < 5) failures.add(label + " shows " + found.size());
        else if (nearest > 0.3D) failures.add(label + " is " + nearest + " from the outlet");
        else if (!coloured) failures.add(label + " has the wrong colour");
        if (!wrong.isEmpty()) failures.add(label + " shows the other effect too");
    }

    private static boolean shadeOf(int color, int fluid) {
        for (int shift = 0; shift <= 16; shift += 8) {
            int want = fluid >> shift & 255, have = color >> shift & 255;
            if (have < want * 0.8D - 1.5D || have > want + 1) return false;
        }
        return true;
    }

    private static JsonArray effects(Client c, String key) {
        JsonObject all = c.query("hbm_effects", new JsonObject());
        return all.has(key) ? all.getAsJsonArray(key) : new JsonArray();
    }
}
