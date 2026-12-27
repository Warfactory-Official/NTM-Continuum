import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Runs;
import dev.golem.harness.api.Scenario;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mekanism fluid tanks on HBM ducts. The first two rows are a player's report: a tank in output mode with the duct on
 * its top, leading to an HBM fluid tank and to a drainage pipe. The rest: a buffer barrel, a second Mekanism tank, an
 * HBM barrel that only gives.
 */
@Runs(on = "1.21.1-neoforge", with = "mekanism")
public final class MekTankDucts implements Scenario {

    private static final int Y = 100, G = Y + 1, FULL = 14_000;
    private static final int DRAIN_Z = -5, BUFFER_Z = 8, PAIR_Z = 10, GIVER_Z = 12;
    private static final Pattern TANK = Pattern.compile("(?<![\\w_])tank\\s*:\\s*(-?\\d+)");
    private final List<String> failures = new ArrayList<>();

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(180_000L);
        c.markLog();
        c.cmd("gamemode creative");
        c.cmd("time set 6000");
        c.cmd("fill -14 " + G + " -14 14 " + (G + 5) + " 14 minecraft:air");
        c.waitTicks(5);
        Fixtures.platform(c, 0, Y, 0, 14);

        // the report: HBM tank, ducts up and over, Mekanism tank below the last one
        Fixtures.giveOnly(c, "hbm:machine_fluidtank", 1);
        c.teleport(0.5, G, 3.5);
        c.lookAt(0.5, Y + 0.98, 1.5);
        c.waitTicks(3);
        c.use(2);
        c.waitTicks(5);
        Expect.block(c, 0, G, 0, "hbm:machine_fluidtank");
        c.cmd("data merge block 0 " + G + " 0 {tank:0,mode:0s,tank_type:\"minecraft:water\"}");
        mek(c, 1, 4, FULL);
        ducts(c, new int[][] {{1, G, 2}, {1, G + 1, 2}, {1, G + 1, 3}, {1, G + 1, 4}});

        // the report: drainage pipe
        Fixtures.setBlock(c, -4, G, DRAIN_Z, "hbm:machine_drain[facing=east]");
        identify(c, -4, G, DRAIN_Z, false);
        mek(c, -1, DRAIN_Z, FULL);
        ducts(c, new int[][] {{-3, G, DRAIN_Z}, {-2, G, DRAIN_Z}, {-2, G + 1, DRAIN_Z}, {-1, G + 1, DRAIN_Z}});

        barrel(c, -4, BUFFER_Z, 0, 1);
        mek(c, -1, BUFFER_Z, FULL);
        ducts(c, new int[][] {{-3, G, BUFFER_Z}, {-2, G, BUFFER_Z}});

        mek(c, -4, PAIR_Z, 0);
        mek(c, -1, PAIR_Z, FULL);
        ducts(c, new int[][] {{-3, G, PAIR_Z}, {-2, G, PAIR_Z}});

        barrel(c, -4, GIVER_Z, 5_000, 2);
        mek(c, -1, GIVER_Z, 0);
        ducts(c, new int[][] {{-3, G, GIVER_Z}, {-2, G, GIVER_Z}});

        c.cmd("effect give @s minecraft:night_vision infinite 0 true");
        c.waitServerTicks(100);
        shot(c, "01-reported-tank", 5.5, G + 3, 5.5, 0.5, G, 2.0);
        shot(c, "02-reported-drain", 1.5, G + 2.5, DRAIN_Z + 4.5, -2.0, G, DRAIN_Z);
        shot(c, "03-rows", 3.5, G + 4, 11.5, -2.5, G, 10.5);

        int hbm = nbtTank(c, 0, 0), source = amount(c, 1, 4);
        report("Mekanism tank " + source + ", HBM tank " + hbm);
        check(hbm > 0 && hbm + source == FULL, "a duct on a Mekanism tank fills the HBM tank: " + source + " + " + hbm);

        int drained = amount(c, -1, DRAIN_Z);
        report("Mekanism tank on the drain " + drained);
        check(drained < FULL, "a duct on a Mekanism tank feeds the drain: " + drained + " left");

        int barrel = amount(c, -4, BUFFER_Z), feeding = amount(c, -1, BUFFER_Z);
        report("buffer barrel " + barrel + ", Mekanism tank " + feeding);
        check(barrel > 0 && barrel + feeding == FULL, "a buffer barrel and a Mekanism tank share the water: " + feeding + " + " + barrel);

        int left = amount(c, -4, PAIR_Z), right = amount(c, -1, PAIR_Z);
        report("two Mekanism tanks " + left + ", " + right);
        check(left > 0 && left + right == FULL, "ducts carry water between two Mekanism tanks: " + right + " + " + left);

        int giver = amount(c, -4, GIVER_Z), taker = amount(c, -1, GIVER_Z);
        report("output barrel " + giver + ", Mekanism tank " + taker);
        check(giver == 0 && taker == 5_000, "an output barrel empties into a Mekanism tank: " + giver + " + " + taker);

        c.waitServerTicks(20);
        check(amount(c, -4, BUFFER_Z) == barrel && amount(c, -4, PAIR_Z) == left, "level tanks stay as they are");
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]].*(hbm|golem|mekanism)");
        Expect.that(failures.isEmpty(), "checks failed: " + failures);
    }

    private static void report(String line) {
        System.out.println("[MekTankDucts] " + line);
    }

    private void check(boolean ok, String what) {
        if (!ok) failures.add(what);
        System.out.println((ok ? "ok   " : "FAIL ") + what);
    }

    private static void shot(Client c, String name, double x, double y, double z, double tx, double ty, double tz) {
        Fixtures.worldShot(c, name, x, y, z, tx, ty, tz);
    }

    /** A basic Mekanism fluid tank in output mode, filled through its own fluid handler. */
    private static void mek(Client c, int x, int z, int mb) {
        Fixtures.setBlock(c, x, G, z, "mekanism:basic_fluid_tank[active=true]");
        c.waitTicks(2);
        if (mb == 0) return;
        JsonObject p = at(x, z);
        p.addProperty("op", "insert");
        p.addProperty("fluid", "minecraft:water");
        p.addProperty("mb", mb);
        JsonObject moved = c.query("hbm_fluidcaps", p);
        Expect.that(moved.get("moved").getAsInt() == mb, "the Mekanism tank was filled: " + moved);
    }

    private static void barrel(Client c, int x, int z, int mb, int mode) {
        c.cmd("setblock " + x + " " + G + " " + z + " hbm:barrel_steel{tank:" + mb + ",tank_type:\"minecraft:water\",mode:" + mode + "s}");
        c.waitTicks(1);
    }

    /** Lays the run and types all of it to water with one sneaking click of the identifier on its last duct. */
    private static void ducts(Client c, int[][] run) {
        for (int[] at : run) Fixtures.setBlock(c, at[0], at[1], at[2], "hbm:fluid_duct_neo");
        int[] last = run[run.length - 1];
        identify(c, last[0], last[1], last[2], true);
        for (int[] at : run) {
            JsonObject be = c.blockEntity(at[0], at[1], at[2]);
            Expect.that(be.toString().contains("minecraft:water"), "duct typed to water: " + be);
        }
    }

    /** Clicks the top of a block with a water identifier. */
    private static void identify(Client c, int x, int y, int z, boolean sneak) {
        Fixtures.giveOnly(c, "hbm:fluid_identifier[hbm:fluid=\"minecraft:water\"]", 1);
        c.teleport(x + 0.5, y + 1.5, z + 0.5);
        c.look(0, 90);
        if (sneak) c.keyDown("key.sneak");
        c.waitTicks(4);
        c.use(1);
        c.waitTicks(4);
        if (sneak) c.keyUp("key.sneak");
        c.waitTicks(2);
    }

    private static int nbtTank(Client c, int x, int z) {
        JsonElement nbt = c.blockEntity(x, G, z).get("nbt");
        Matcher m = TANK.matcher(nbt == null || nbt.isJsonNull() ? "" : nbt.getAsString());
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    private static JsonObject at(int x, int z) {
        JsonObject p = new JsonObject();
        p.addProperty("x", x);
        p.addProperty("y", G);
        p.addProperty("z", z);
        p.addProperty("side", "up");
        return p;
    }

    /** mB of water the block's own fluid handler reports. */
    private static int amount(Client c, int x, int z) {
        JsonObject p = at(x, z);
        p.addProperty("op", "find");
        JsonObject found = c.query("hbm_fluidcaps", p);
        if (!found.has("tanks")) return -1;
        int sum = 0;
        for (JsonElement e : found.getAsJsonArray("tanks")) {
            JsonObject tank = e.getAsJsonObject();
            if (tank.has("fluid") && tank.get("fluid").getAsString().equals("minecraft:water")) sum += tank.get("amount").getAsInt();
        }
        return sum;
    }
}
