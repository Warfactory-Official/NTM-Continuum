import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * GitHub issue 289: a Large Mining Drill placed by hand, above y 0 and under it, drills through deepslate to the depth
 * rock over a generated bedrock deposit at the world floor, as in 1.7, and mines the ore once that rock is gone.
 */
public final class Gh289BedrockDrill implements Scenario {

    private static final int X = 8, Z = 8, FLOOR = -64;

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(180_000L);
        c.resetWorld();
        c.waitInWorld(180_000L);
        c.cmd("gamemode creative");
        c.cmd("gamerule sendCommandFeedback false");
        c.cmd("effect give @s minecraft:night_vision infinite 0 true");
        c.markLog();
        drill(c, 24, "above_zero");
        drill(c, -30, "under_zero");
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]");
    }

    private static void drill(Client c, int y, String name) throws Exception {
        c.teleport(X + 0.5, y + 12, Z + 0.5);
        c.waitTicks(20);
        box(c, 7, FLOOR + 1, y - 1, "minecraft:deepslate");
        box(c, 7, FLOOR, FLOOR, "minecraft:bedrock");
        box(c, 8, y, y + 14, "minecraft:air");
        c.waitTicks(10);
        c.cmd("place feature hbm:bedrock_ore " + X + " " + FLOOR + " " + Z);
        c.waitTicks(10);
        int[] ore = null;
        for (int x = X - 3; x <= X + 3; x++) for (int z = Z - 3; z <= Z + 3; z++) {
            if (ore == null && is(c, x, FLOOR, z, "ore_bedrock") && is(c, x + 2, FLOOR + 1, z, "stone_depth")
                    && is(c, x - 2, FLOOR + 1, z, "stone_depth")) ore = new int[]{x, FLOOR, z};
        }
        Expect.that(ore != null, "the deposit was placed at the floor");

        Fixtures.platform(c, X, y, Z, 7, "minecraft:deepslate");
        c.waitTicks(5);
        Fixtures.placeOnTop(c, "hbm:machine_excavator", X + 3, y, Z);
        c.waitTicks(10);
        int[] core = findCore(c, y);
        Expect.that(core != null, "the Large Mining Drill was placed");

        String count = c.node().startsWith("1.20.1") ? "Count:1b" : "count:1";
        String items = "{Slot:0b,id:\"hbm:battery_creative\"," + count + "},{Slot:4b,id:\"hbm:drillbit_ferro\"," + count
                + "},{Slot:2b,id:\"hbm:upgrade_speed_3\"," + count + "}";
        set(c, core, "{inventory:{Items:[" + items + "]}}");
        toggle(c, core, y);

        follow(c, core, 240);
        int hole = core[1] - 4;
        while (hole > FLOOR && is(c, core[0], hole - 1, core[2], "air")) hole--;
        String under = c.block(core[0], hole - 1, core[2]).get("block").getAsString();
        System.out.println("[Gh289] " + name + ": core y " + core[1] + ", the hole ends at y " + hole + " on " + under);
        Expect.that(hole == FLOOR + 3 && under.equals("hbm:stone_depth"),
                name + ": the drill stops on the depth rock at y -62, the hole ends at " + hole + " on " + under);

        // what 1.7 leaves to explosives
        box(c, 5, FLOOR + 1, FLOOR + 6, "minecraft:air");
        String deposit = nbt(c, ore);
        Matcher m = Pattern.compile("fluid:\"([^\"]+)\"").matcher(deposit);
        String fluid = m.find() ? m.group(1) : "hbm:none";
        System.out.println("[Gh289] deposit " + deposit + " fluid " + fluid);
        set(c, core, "{tank:16000,tank_type:\"" + fluid + "\",inventory:{Items:[" + items + "]}}"); // empties the buffer: a full one voids the ore, as in 1.7
        toggle(c, core, y);
        boolean mined = false;
        int deepest = core[1];
        for (int i = 0; i < 400 && !mined; i++) {
            c.waitTicks(20);
            String n = nbt(c, core);
            mined = n.contains("bedrock_ore_base");
            deepest = Math.min(deepest, core[1] - 4 - number(n, "t"));
            if (i == 20) {
                c.cmd("gamemode spectator");
                c.teleport(core[0] + 0.5, FLOOR + 3, core[2] + 3.5);
                c.waitTicks(5);
                c.lookAt(core[0] + 0.5, FLOOR + 2.5, core[2] + 0.5);
                c.waitTicks(15);
                c.screenshot(name + "_bit_at_the_floor");
                c.look(0, -80);
                c.teleport(core[0] + 0.5, FLOOR + 6, core[2] + 1.8);
                c.waitTicks(15);
                c.screenshot(name + "_shaft_from_below");
            }
        }
        System.out.println("[Gh289] " + name + ": deepest y " + deepest + " mined " + mined + " " + nbt(c, core));
        c.teleport(core[0] + 0.5, y + 6, core[2] - 8.5);
        c.lookAt(core[0] + 0.5, y + 2, core[2] + 0.5);
        c.waitTicks(15);
        c.screenshot(name + "_machine");
        c.cmd("gamemode creative");
        Expect.that(deepest == FLOOR && mined, name + ": the drill mines ore at y -64, deepest " + deepest + ", mined " + mined);
        c.teleport(X + 0.5, y + 12, Z + 0.5);
        box(c, 8, y, y + 14, "minecraft:air");
        c.waitTicks(10);
    }

    /** Opens the drill by hand and clicks its first lever. */
    private static void toggle(Client c, int[] core, int y) {
        c.teleport(core[0] + 0.5, y + 1, core[2] - 5.5);
        c.waitTicks(10);
        Fixtures.interact(c, core[0], core[1], core[2]);
        JsonObject gui = c.waitScreen("GUIMachineExcavator", 10_000L);
        c.click(gui.get("left").getAsInt() + 16, gui.get("top").getAsInt() + 62);
        c.waitTicks(5);
        c.key("escape");
        c.waitTicks(5);
    }

    /** Waits until the drill turns itself off. */
    private static void follow(Client c, int[] core, int steps) {
        for (int i = 0; i < steps; i++) {
            c.waitTicks(10);
            String n = nbt(c, core);
            if (!n.matches(".*[{,]d:1b.*")) return;
            if (i % 10 == 0) System.out.println("[Gh289] bit at y " + (core[1] - 4 - number(n, "t")));
        }
    }

    private static int[] findCore(Client c, int y) {
        for (int dy = 1; dy <= 5; dy++) for (int x = X - 4; x <= X + 7; x++) for (int z = Z - 5; z <= Z + 5; z++) {
            String n = nbt(c, new int[]{x, y + dy, z});
            if (number(n, "t") >= 0 && n.contains("tank")) return new int[]{x, y + dy, z};
        }
        return null;
    }

    private static void box(Client c, int half, int y1, int y2, String block) {
        for (int y = y1; y <= y2; y += 100) {
            c.cmd("fill " + (X - half) + " " + y + " " + (Z - half) + " " + (X + half) + " " + Math.min(y + 99, y2) + " " + (Z + half) + " " + block);
        }
    }

    private static void set(Client c, int[] pos, String data) {
        c.cmd("data merge block " + pos[0] + " " + pos[1] + " " + pos[2] + " " + data);
        c.waitTicks(3);
    }

    private static boolean is(Client c, int x, int y, int z, String block) {
        return c.block(x, y, z).toString().contains(block);
    }

    private static int number(String nbt, String key) {
        Matcher m = Pattern.compile("[{,]" + key + ":(-?\\d+)").matcher(nbt);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    private static String nbt(Client c, int[] pos) {
        JsonObject be = c.blockEntity(pos[0], pos[1], pos[2]);
        return be == null || !be.has("nbt") || be.get("nbt").isJsonNull() ? "" : be.get("nbt").getAsString().replaceAll("\\s", "");
    }
}
