import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Scenario;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * GitHub issue 289 in generated terrain: Large Mining Drills on the surface drill through stone, caves, water and
 * deepslate down to the depth rock two blocks above a bedrock deposit at the world floor.
 */
public final class Gh289NaturalTerrain implements Scenario {

    private static final int FLOOR = -64;

    @Override
    public void run(Client c) throws Exception {
        c.useSeededWorld();
        c.waitInWorld(300_000L);
        c.cmd("gamemode spectator");
        int[][] spots = {{24, 24}, {216, 24}, {24, -232}};
        int[] surface = new int[spots.length];
        int[] lowest = new int[spots.length];
        String[] start = new String[spots.length];
        for (int i = 0; i < spots.length; i++) {
            int x = spots[i][0], z = spots[i][1];
            c.teleport(x + 0.5, 160, z + 0.5);
            c.waitTicks(100);
            int y = 150;
            while (y > 0 && is(c, x, y, z, ":air")) y--;
            surface[i] = y;
            c.cmd("place feature hbm:bedrock_ore " + x + " " + FLOOR + " " + z);
            // the bit starts four blocks under the core
            int core = y + 4;
            c.cmd("forceload add " + x + " " + z);
            c.cmd("setblock " + x + " " + core + " " + z + " hbm:machine_excavator");
            c.waitTicks(5);
            String count = c.node().startsWith("1.20.1") ? "Count:1b" : "count:1";
            c.cmd("data merge block " + x + " " + core + " " + z + " {d:1b,inventory:{Items:[{Slot:0b,id:\"hbm:battery_creative\"," + count
                    + "},{Slot:4b,id:\"hbm:drillbit_ferro\"," + count + "},{Slot:2b,id:\"hbm:upgrade_speed_3\"," + count + "}]}}");
            c.waitTicks(5);
            start[i] = nbt(c, x, core, z);
            lowest[i] = y;
            Expect.that(start[i].matches(".*[{,]d:1b.*"), "the drill at " + x + " " + core + " " + z + " runs: " + start[i]);
            boolean on = true;
            for (int second = 0; second < 200 && on; second++) {
                c.waitTicks(20);
                String n = nbt(c, x, core, z);
                on = n.matches(".*[{,]d:1b.*");
                Matcher m = Pattern.compile("[{,]t:(-?\\d+)").matcher(n);
                if (m.find()) lowest[i] = Math.min(lowest[i], core - 4 - Integer.parseInt(m.group(1)));
            }
            System.out.println("[Gh289] x " + x + " z " + z + ": surface y " + y + ", the bit got to y " + lowest[i] + ", still on " + on);
            for (int d = FLOOR; d <= FLOOR + 4; d++) {
                System.out.println("[Gh289]   y " + d + " " + c.block(x, d, z).get("block").getAsString());
            }
            c.cmd("setblock " + x + " " + core + " " + z + " minecraft:air");
            c.cmd("forceload remove " + x + " " + z);
        }
        for (int i = 0; i < spots.length; i++) {
            // a second between two readings hides the last block or two
            Expect.that(lowest[i] <= FLOOR + 8, "from y " + surface[i] + " the drill reaches the world floor, got to y " + lowest[i]);
        }
    }

    private static boolean is(Client c, int x, int y, int z, String block) {
        return c.block(x, y, z).get("block").getAsString().contains(block);
    }

    private static String nbt(Client c, int x, int y, int z) {
        JsonObject be = c.blockEntity(x, y, z);
        return be == null || !be.has("nbt") || be.get("nbt").isJsonNull() ? "" : be.get("nbt").getAsString().replaceAll("\\s", "");
    }
}
