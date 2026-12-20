import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Discord report: the Large Mining Drill stops at y 0 on 1.21.1 instead of reaching bedrock ore at the world floor.
 * A deepslate column over a bedrock deposit in chunk (0, 0); the drill starts above y 0 and is followed down.
 */
public final class DiscordBedrockDrill implements Scenario {

    private static final int X = 8, Z = 8, Y = 20;

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        c.cmd("gamemode creative");
        c.markLog();

        int floor = -64;
        c.cmd("fill " + (X - 6) + " " + (floor + 1) + " " + (Z - 6) + " " + (X + 6) + " " + (Y - 1) + " " + (Z + 6) + " minecraft:deepslate");
        c.cmd("fill " + (X - 6) + " " + floor + " " + (Z - 6) + " " + (X + 6) + " " + floor + " " + (Z + 6) + " minecraft:bedrock");
        c.cmd("fill " + (X - 6) + " " + (Y + 1) + " " + (Z - 6) + " " + (X + 6) + " " + (Y + 8) + " " + (Z + 6) + " minecraft:air");
        c.waitTicks(10);
        c.cmd("place feature hbm:bedrock_ore " + X + " " + floor + " " + Z);
        c.waitTicks(10);
        int ores = 0;
        for (int x = X - 2; x <= X + 3; x++) for (int z = Z - 2; z <= Z + 3; z++) {
            if (c.block(x, floor, z).toString().contains("ore_bedrock")) ores++;
        }
        System.out.println("[BedrockDrill] bedrock ore blocks at the floor: " + ores);
        Expect.that(ores > 0, "the deposit was placed at the floor");

        Fixtures.platform(c, X, Y, Z, 6, "minecraft:deepslate");
        c.waitTicks(5);
        // the core sits three blocks behind the clicked block, toward the player
        Fixtures.placeOnTop(c, "hbm:machine_excavator", X + 3, Y, Z);
        c.waitTicks(10);
        int[] core = findCore(c);
        Expect.that(core != null, "the Large Mining Drill was placed");
        System.out.println("[BedrockDrill] core at " + core[0] + " " + core[1] + " " + core[2] + " " + nbt(c, core));

        String items = c.node().startsWith("1.20.1")
                ? "{Slot:0b,id:\"hbm:battery_creative\",Count:1b},{Slot:4b,id:\"hbm:drillbit_ferro\",Count:1b}"
                : "{Slot:0b,id:\"hbm:battery_creative\",count:1},{Slot:4b,id:\"hbm:drillbit_ferro\",count:1}";
        c.cmd("data merge block " + core[0] + " " + core[1] + " " + core[2] + " {d:1b,inventory:{Items:[" + items + "]}}");
        c.teleport(core[0] + 0.5, Y + 8, core[2] - 6.5);

        int deepest = follow(c, core, 120);
        c.screenshot("stopped");
        Expect.that(deepest < 0, "the drill passed y 0, deepest shaft y " + deepest);

        for (int y = floor; y <= floor + 4; y++) {
            System.out.println("[BedrockDrill] y " + y + " under the core: " + c.block(core[0], y, core[2]));
        }
        // 1.7: depth rock stops the drill and only explosions remove it
        c.cmd("fill " + (X - 4) + " " + (floor + 1) + " " + (Z - 4) + " " + (X + 4) + " " + (floor + 6) + " " + (Z + 4) + " minecraft:air replace hbm:stone_depth");
        String fluid = "minecraft:empty";
        for (int x = core[0] - 1; x <= core[0] + 1; x++) for (int z = core[2] - 1; z <= core[2] + 1; z++) {
            String ore = nbt(c, new int[]{x, floor, z});
            if (!ore.isEmpty()) System.out.println("[BedrockDrill] ore " + x + " " + z + " " + ore);
            Matcher m = Pattern.compile("fluid:\"([^\"]+)\"").matcher(ore);
            if (m.find()) fluid = m.group(1);
        }
        c.cmd("data merge block " + core[0] + " " + core[1] + " " + core[2] + " {d:1b,tank:16000,tank_type:\"" + fluid + "\",inventory:{Items:[" + items + "]}}");
        boolean mined = false;
        for (int i = 0; i < 200 && !mined; i++) {
            c.waitTicks(20);
            String n = nbt(c, core);
            mined = n.contains("bedrock_ore");
            if (i % 10 == 0) System.out.println("[BedrockDrill] e" + i + " depth " + intAfter(n, "t:") + " on " + n.contains("d:1b") + " tank " + intAfter(n, "tank:"));
        }
        System.out.println("[BedrockDrill] final " + nbt(c, core));
        c.screenshot("extracting");
        Expect.that(mined, "the drill extracted bedrock ore");
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]");
    }

    /** Follows the drill until it turns off or stops moving; returns the deepest shaft y. */
    private static int follow(Client c, int[] core, int seconds) {
        int lastDepth = -1, still = 0, deepest = core[1];
        for (int i = 0; i < seconds && still < 12; i++) {
            c.waitTicks(20);
            String n = nbt(c, core);
            int depth = intAfter(n, "t:");
            boolean on = n.contains("d:1b");
            int shaft = core[1] - depth - 4;
            if (i % 5 == 0 || !on) System.out.println("[BedrockDrill] s" + i + " shaft y " + shaft + " on " + on);
            deepest = Math.min(deepest, shaft);
            still = depth == lastDepth ? still + 1 : 0;
            lastDepth = depth;
            if (!on) break;
        }
        return deepest;
    }

    private static int[] findCore(Client c) {
        for (int dy = 1; dy <= 5; dy++) for (int x = X - 3; x <= X + 6; x++) for (int z = Z - 3; z <= Z + 3; z++) {
            String n = nbt(c, new int[]{x, Y + dy, z});
            if (intAfter(n, "t:") >= 0 && n.contains("tank")) return new int[]{x, Y + dy, z};
        }
        return null;
    }

    private static int intAfter(String s, String key) {
        Matcher m = Pattern.compile("[{,]" + key + "(-?\\d+)").matcher(s);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    private static String nbt(Client c, int[] pos) {
        JsonObject be = c.blockEntity(pos[0], pos[1], pos[2]);
        return be == null || !be.has("nbt") || be.get("nbt").isJsonNull() ? "" : be.get("nbt").getAsString().replaceAll("\\s", "");
    }
}
