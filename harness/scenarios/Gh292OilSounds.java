import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

import java.util.ArrayList;
import java.util.List;

/**
 * GitHub issue 292: what 1.7 plays at the oil drills and the fuel burners. The derrick splashes on every pump stroke, the
 * pumpjack is silent while its beam turns, the firebox and iron furnace crackle with 1.7's {@code fire.fire}, and a mold
 * put into a strand caster by hand clicks.
 */
public final class Gh292OilSounds implements Scenario {

    private static final int X = 1720, Y = 100, Z = 1520, L = Y + 1;

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(180_000L);
        Fixtures.platform(c, X, Y, Z, 12);
        Fixtures.fill(c, X - 12, L, Z - 12, X + 12, Y + 12, Z + 12, "minecraft:air");
        c.cmd("gamerule sendCommandFeedback false");
        String capture = c.setOption("sound_capture", "true");
        List<String> wrong = new ArrayList<>();
        try {
            drill(c, "machine_well", 100_000);
            List<String> splash = heard(c, 160, "splash|swim");
            c.screenshot("derrick");
            if (splash.isEmpty() || !splash.get(0).contains("entity.generic.splash")
                    || !splash.get(0).contains("volume=2.000 pitch=0.500")) wrong.add("derrick " + splash);

            drill(c, "machine_pumpjack", 250_000);
            List<String> pumpjack = heard(c, 160, "");
            c.screenshot("pumpjack");
            String oil = nbt(c);
            System.out.println("[Gh292] pumpjack " + oil);
            if (!pumpjack.isEmpty()) wrong.add("pumpjack " + pumpjack);
            if (!oil.matches(".*\\bt0: ?[1-9].*")) wrong.add("the pumpjack pumped nothing: " + oil);

            String fuel = items(c, 0, "minecraft:coal", 8);
            Fixtures.setBlock(c, X, L, Z, "minecraft:air");
            Fixtures.setBlock(c, X, L, Z, "hbm:heater_firebox");
            c.cmd("data merge block " + X + " " + L + " " + Z + " {inventory:{Items:[" + fuel + "]}}");
            fire(c, wrong, "firebox", 300);

            Fixtures.setBlock(c, X, L, Z, "minecraft:air");
            Fixtures.setBlock(c, X, L, Z, "hbm:furnace_iron");
            c.cmd("data merge block " + X + " " + L + " " + Z + " {inventory:{Items:[" + items(c, 0, "minecraft:raw_iron", 8)
                    + "," + items(c, 1, "minecraft:coal", 8) + "]}}");
            fire(c, wrong, "iron furnace", 100);

            Fixtures.setBlock(c, X, L, Z, "minecraft:air");
            Fixtures.setBlock(c, X, L, Z, "hbm:machine_strand_caster");
            Fixtures.giveOnly(c, "hbm:mold_ingot", 1);
            c.teleport(X + 0.5, L, Z - 2.5);
            c.lookAt(X + 0.5, L + 0.5, Z + 0.5);
            Fixtures.waitForTarget(c, X, L, Z);
            c.markLog();
            c.use(2);
            c.waitTicks(10);
            List<String> plug = c.logSinceMark("harness-sound.*upgrade_plug");
            if (plug.size() != 1) wrong.add("strand caster mold " + plug);
        } finally {
            if (capture != null) c.setOption("sound_capture", capture);
        }
        c.cmd("gamerule sendCommandFeedback true");
        Expect.that(wrong.isEmpty(), "1.7's machine sounds: " + wrong);
    }

    /** Only the core, standing on its deposit, with power and empty tanks. */
    private static void drill(Client c, String id, int power) {
        Fixtures.setBlock(c, X, L, Z, "minecraft:air");
        Fixtures.setBlock(c, X, Y, Z, "hbm:ore_oil");
        Fixtures.setBlock(c, X, L, Z, "hbm:" + id);
        c.cmd("data merge block " + X + " " + L + " " + Z + " {power:" + power + "L}");
        c.teleport(X + 4.5, L, Z - 4.5);
        c.lookAt(X + 0.5, L + 1, Z + 0.5);
        c.waitTicks(10);
    }

    private static void fire(Client c, List<String> wrong, String name, int ticks) {
        List<String> fire = heard(c, ticks, "fire");
        c.screenshot(name.replace(' ', '-'));
        if (fire.isEmpty() || !fire.stream().allMatch(s -> s.contains("block.fire.ambient"))) wrong.add(name + " " + fire);
    }

    /** The sounds started within {@code ticks} near the machine. */
    private static List<String> heard(Client c, int ticks, String filter) {
        c.markLog();
        c.waitTicks(ticks);
        List<String> lines = c.logSinceMark("harness-sound.*source=block.*(" + filter + ")");
        System.out.println("[Gh292] heard /" + filter + "/ " + lines);
        return lines;
    }

    private static String items(Client c, int slot, String id, int count) {
        return "{Slot:" + slot + "b,id:\"" + id + "\"," + (c.node().startsWith("1.20.") ? "Count:" + count + "b" : "count:" + count) + "}";
    }

    private static String nbt(Client c) {
        return c.blockEntity(X, L, Z).get("nbt").getAsString().replaceAll("\\s+", " ");
    }
}
