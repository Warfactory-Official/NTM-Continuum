import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * GitHub issue 248: a transport drone crate in fluid mode, receiving, holding 4,000 mB of sulfuric acid empties into
 * the steel barrel beside it. Both GUIs are opened by a right-click and shot.
 */
public final class Gh248DroneCrateFluid implements Scenario {

    private static final int X = 0;
    private static final int Y = 100;
    private static final int Z = 0;

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        c.markLog();
        Fixtures.platform(c, X, Y, Z, 8);
        int cy = Y + 1;
        c.cmd("setblock " + X + " " + cy + " " + (Z + 3) + " hbm:drone_crate");
        c.cmd("setblock " + (X + 1) + " " + cy + " " + (Z + 3) + " hbm:barrel_steel");
        c.waitTicks(5);
        c.cmd("data merge block " + X + " " + cy + " " + (Z + 3)
                + " {type:0b,mode:0b,t:4000,t_type:\"hbm:sulfuric_acid\"}");
        c.cmd("data merge block " + (X + 1) + " " + cy + " " + (Z + 3) + " {mode:0s,tank_type:\"hbm:sulfuric_acid\"}");
        c.waitServerTicks(80);

        int crate = fill(c, X, cy, Z + 3, "t");
        int barrel = fill(c, X + 1, cy, Z + 3, "tank");
        c.teleport(X + 0.5, Y + 1, Z + 0.5);
        c.waitTicks(2);
        Fixtures.interact(c, X, cy, Z + 3);
        c.waitTicks(10);
        c.screenshot("10-crate-gui");
        c.key("escape");
        c.waitTicks(5);
        Fixtures.interact(c, X + 1, cy, Z + 3);
        c.waitTicks(10);
        c.screenshot("20-barrel-gui");
        c.key("escape");
        c.waitTicks(5);
        Expect.that(barrel > 0 && crate < 4_000,
                "the receiving crate kept its acid: crate " + crate + " mB, barrel " + barrel + " mB");
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]");
    }

    private static int fill(Client c, int x, int y, int z, String key) {
        String nbt = c.blockEntity(x, y, z).get("nbt").getAsString();
        Matcher m = Pattern.compile("(?:^|[{,\\s])" + key + ":\\s*(-?\\d+)").matcher(nbt);
        Expect.that(m.find(), "no " + key + " in " + nbt);
        return Integer.parseInt(m.group(1));
    }
}
