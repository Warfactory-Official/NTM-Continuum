import dev.golem.harness.api.*;

/** GitHub issue 254: the fuel column is clipped at its glass at every fill; a station on a barrel takes nothing. */
public final class Gh254FuelColumn implements Scenario {

    private static final int L = 101;

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        c.cmd("gamerule sendCommandFeedback false");
        c.cmd("fill 6 " + L + " -3 18 " + (L + 3) + " 3 minecraft:air");
        c.cmd("setblock 8 " + L + " 0 hbm:barrel_steel{tank:16000,tank_type:\"hbm:kerosene\",mode:2s}");
        c.cmd("setblock 8 " + (L + 1) + " 0 hbm:refueler[facing=south]");
        int[] fills = {0, 50, 100};
        for (int i = 0; i < fills.length; i++) {
            int x = 11 + i * 3;
            c.cmd("setblock " + x + " " + L + " 0 hbm:refueler[facing=south]");
            c.cmd("data merge block " + x + " " + L + " 0 {t:" + fills[i] + "}");
        }
        c.teleport(12.5, L + 1, 6.5);
        c.lookAt(12.5, L + 0.5, 0.5);
        c.waitTicks(80);
        String station = c.blockEntity(8, L + 1, 0).get("nbt").getAsString();
        Expect.that(station.contains("t: 0,"), "a station on top of a barrel takes nothing from it: " + station);
        c.screenshot("00-columns-empty-half-full");
        c.teleport(12.5, L + 0.3, 2.2);
        c.lookAt(11.5, L + 0.2, 0.5);
        c.waitTicks(10);
        c.screenshot("01-empty-column-close");
        c.cmd("gamerule sendCommandFeedback true");
    }
}
