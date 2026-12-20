import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 302: 1.7 draws four silver pipe stubs on the fracking tower's centre column, one per side, half a block
 * up. Shoots them on towers placed from two sides, then runs one through them: fracking solution in from the north, oil
 * out to the south, gas out to the east, a cable on the west.
 */
public final class Gh302FrackingPorts implements Scenario {

    private static final int X = 1660, Y = 100, Z = 1520, SECOND = X + 16;

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(180_000L);
        c.cmd("gamerule sendCommandFeedback false");
        Fixtures.platform(c, X + 8, Y, Z, 16);
        Fixtures.fill(c, X - 8, Y + 1, Z - 10, X + 24, Y + 28, Z + 10, "minecraft:air");
        c.cmd("time set 6000");

        place(c, X, 0, -2.5);
        place(c, SECOND, 2.5, 0);
        for (int x : new int[] {X, SECOND}) {
            System.out.println("[Gh302] tower " + c.block(x, Y + 1, Z).get("state"));
            shot(c, x, 1.4, 1.4, "stubs-" + x + "-southeast");
            shot(c, x, -1.4, -1.4, "stubs-" + x + "-northwest");
        }
        c.teleport(X + 6.5, Y + 1, Z + 9.5);
        c.lookAt(X + 0.5, Y + 4, Z + 0.5);
        c.waitTicks(10);
        c.screenshot("tower-from-outside");
        c.teleport(X + 8.5, Y + 1, Z + 12.5);
        c.lookAt(X + 0.5, Y + 12, Z + 0.5);
        c.waitTicks(10);
        c.screenshot("lattice");

        Fixtures.setBlock(c, X, Y, Z, "hbm:ore_bedrock_oil");
        // before the ducts: 1.20.1 saves a filled tower's item data too, and that wins over the merged power
        c.cmd("data merge block " + X + " " + (Y + 1) + " " + Z + " {power:5000000L}");
        Fixtures.setBlock(c, X - 1, Y + 1, Z, "hbm:red_cable");
        Fixtures.setBlock(c, X - 2, Y + 1, Z, "hbm:red_cable");
        line(c, 0, -1, "hbm:fracksol", 16_000, 2);
        line(c, 0, 1, "hbm:oil", 0, 0);
        line(c, 1, 0, "hbm:gas", 0, 0);
        c.waitTicks(200);
        String tower = nbt(c, 0, 0), solution = nbt(c, 0, -2), oil = nbt(c, 0, 2), gas = nbt(c, 2, 0);
        System.out.println("[Gh302] tower " + tower + "\n solution " + solution + "\n oil " + oil + "\n gas " + gas);
        shot(c, X, 1.4, 1.4, "ducts-southeast");
        shot(c, X, -1.4, -1.4, "ducts-northwest");
        Expect.that(amount(solution) < 16_000, "the tower drew fracking solution from the north duct: " + solution);
        Expect.that(amount(oil) > 0, "oil left through the south duct: " + oil);
        Expect.that(amount(gas) > 0, "gas left through the east duct: " + gas);
        c.cmd("gamerule sendCommandFeedback true");
    }

    private static void place(Client c, int x, double dx, double dz) {
        Fixtures.giveOnly(c, "hbm:machine_fracking_tower", 1);
        c.teleport(x + 0.5 + dx, Y + 1, Z + 0.5 + dz);
        c.waitTicks(4);
        c.lookAt(x + 0.5, Y + 0.98, Z + 0.5);
        Fixtures.waitForTarget(c, x, Y, Z);
        c.use(2);
        c.waitTicks(10);
        Expect.block(c, x, Y + 1, Z, "hbm:machine_fracking_tower");
    }

    /** Duct next to the core and a barrel behind it. */
    private static void line(Client c, int dx, int dz, String fluid, int fill, int mode) {
        Fixtures.setBlock(c, X + dx, Y + 1, Z + dz, "hbm:fluid_duct_neo{type:\"" + fluid + "\"}");
        Fixtures.setBlock(c, X + 2 * dx, Y + 1, Z + 2 * dz,
                "hbm:barrel_steel{tank:" + fill + ",tank_type:\"" + fluid + "\",mode:" + mode + "s}");
    }

    private static void shot(Client c, int x, double dx, double dz, String name) {
        c.hotbar(9);
        c.teleport(x + 0.5 + dx, Y + 1, Z + 0.5 + dz);
        c.lookAt(x + 0.5, Y + 1.5, Z + 0.5);
        c.waitTicks(10);
        c.screenshot(name);
    }

    private static String nbt(Client c, int dx, int dz) {
        return c.blockEntity(X + dx, Y + 1, Z + dz).get("nbt").getAsString().replaceAll("\\s+", " ");
    }

    private static int amount(String barrel) {
        return Integer.parseInt(barrel.replaceAll(".*\\btank: ?(\\d+).*", "$1"));
    }
}
