import dev.golem.harness.api.*;

/** GitHub issue 254: a sending barrel behind a station, placed by hand in either order, feeds it and a worn jetpack. */
public final class Gh254Refueler implements Scenario {

    private static final int Y = 100, L = 101;
    private static final int[] XS = {0, 4};

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        c.markLog();
        Fixtures.platform(c, 0, Y, 0, 10);
        c.cmd("fill -10 " + L + " -10 10 " + (L + 4) + " 10 minecraft:air");
        c.cmd("gamerule sendCommandFeedback false");
        c.cmd("time set 6000");
        c.cmd("attribute @s minecraft:player.block_interaction_range base set 6");

        // from the south the station faces south, so its port is north, where the barrel goes
        placeStation(c, XS[0]);
        placeBarrel(c, XS[0]);
        placeBarrel(c, XS[1]);
        placeStation(c, XS[1]);
        for (int x : XS) c.cmd("data merge block " + x + " " + L + " -1 {tank:16000,tank_type:\"hbm:kerosene\",mode:2s}");
        c.teleport(0.5, L, 4.5);
        c.lookAt(0.5, L + 0.5, 0.5);
        c.waitTicks(40);
        for (int x : XS) expectFilled(c, x, "placed");

        for (int x : XS) c.cmd("data merge block " + x + " " + L + " 0 {t:0}");
        String world = c.currentWorld();
        c.leaveWorld(60_000L);
        c.joinWorld(world, 120_000L);
        c.waitInWorld(120_000L);
        c.waitTicks(40);
        for (int x : XS) expectFilled(c, x, "rejoined");

        c.teleport(2.5, L + 1, 3.5);
        c.lookAt(2.5, L + 0.5, -0.5);
        c.waitTicks(10);
        c.screenshot("00-stations-and-barrels");

        c.cmd("clear @s");
        c.cmd("item replace entity @s armor.chest with hbm:jetpack_fly");
        c.teleport(0.5, L, 0.7);
        c.look(180, 20);
        c.waitTicks(60);
        String barrel = c.blockEntity(0, L, -1).get("nbt").getAsString();
        int left = Integer.parseInt(barrel.replaceAll("(?s).*\\btank: ?(\\d+),.*", "$1"));
        System.out.println("[Gh254] barrel after refueling " + left + " mB");
        c.screenshot("01-standing-in-station");
        // far more than the station's own 100 mB passes through it while the worn jetpack fills
        Expect.that(left < 15_000, "the worn jetpack took kerosene through the station: barrel holds " + left + " mB");

        c.cmd("gamerule sendCommandFeedback true");
        Expect.logCleanSinceMark(c, "(?i)(exception|error).*(refuel|barrel)");
    }

    private static void expectFilled(Client c, int x, String when) {
        String station = c.blockEntity(x, L, 0).get("nbt").getAsString();
        String barrel = c.blockEntity(x, L, -1).get("nbt").getAsString();
        System.out.println("[Gh254] " + when + " x=" + x + " station " + station.replaceAll("\\s+", " ")
                + " barrel " + barrel.replaceAll("\\s+", " "));
        Expect.that(station.matches("(?s).*\\bt: ?100,.*"), when + ": the station at x=" + x + " took kerosene: " + station);
    }

    private static void placeStation(Client c, int x) {
        place(c, "hbm:refueler", x, 0, 3.5);
        String state = c.block(x, L, 0).get("state").getAsString();
        Expect.that(state.contains("facing=south"), "the station faces south: " + state);
    }

    private static void placeBarrel(Client c, int x) {
        place(c, "hbm:barrel_steel", x, -1, -4.5);
    }

    private static void place(Client c, String item, int x, int z, double fromZ) {
        Fixtures.giveOnly(c, item, 1);
        c.teleport(x + 0.5, L, fromZ);
        c.waitTicks(4);
        c.lookAt(x + 0.5, Y + 0.98, z + 0.5);
        Fixtures.waitForTarget(c, x, Y, z);
        c.use(2);
        c.waitTicks(6);
    }
}
