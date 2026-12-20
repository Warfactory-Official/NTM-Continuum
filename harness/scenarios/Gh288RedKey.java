import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 288: the red key is made on pedestals, as in 1.7. Every item is put down with a right-click, a lever
 * starts the ritual, and an empty hand takes the key.
 */
public final class Gh288RedKey implements Scenario {

    private static final int Y = 100, G = 101;

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        c.markLog();
        Fixtures.platform(c, 0, Y, 0, 8);
        c.cmd("gamemode survival");
        c.cmd("clear @s");

        Object[][] pedestals = {{0, 0, "hbm:key_red_cracked"}, {0, -3, "hbm:item_secret_selenium_steel"},
                {-3, 0, "hbm:item_secret_selenium_steel"}, {3, 0, "hbm:item_secret_selenium_steel"}, {0, 3, "hbm:gem_alexandrite"}};
        for (Object[] p : pedestals) {
            int x = (int) p[0], z = (int) p[1];
            Fixtures.setBlock(c, x, G, z, "hbm:pedestal");
            Fixtures.giveOnly(c, (String) p[2], 1);
            click(c, x, z);
            Expect.that(nbt(c, x, z).contains((String) p[2]), p[2] + " lies on its pedestal: " + nbt(c, x, z));
        }
        c.teleport(4.5, G + 3, 6.5);
        c.lookAt(0.5, G + 1, 0.5);
        c.waitTicks(10);
        c.screenshot("10-laid-out");

        Fixtures.setBlock(c, 1, G, 0, "minecraft:lever[face=floor,facing=north]");
        c.cmd("clear @s");
        c.teleport(1.5, G, 2.5);
        c.lookAt(1.5, G + 0.2, 0.5);
        Fixtures.waitForTarget(c, 1, G, 0);
        c.use(1);
        c.waitTicks(5);
        Expect.that(c.block(1, G, 0).toString().contains("powered=true"), "the lever is pulled: " + c.block(1, G, 0));
        c.teleport(4.5, G + 3, 6.5);
        c.lookAt(0.5, G + 1, 0.5);
        c.waitTicks(20);
        c.screenshot("20-ritual-done");
        Expect.that(nbt(c, 0, 0).contains("hbm:key_red\""), "the lever made the red key: " + nbt(c, 0, 0));
        Expect.that(!nbt(c, 0, 3).contains("gem_alexandrite"), "the alexandrite is consumed: " + nbt(c, 0, 3));

        click(c, 0, 0);
        Expect.inventoryHolds(c, "hbm:key_red", 1);
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]");
        c.cmd("clear @s");
        c.cmd("gamemode creative");
    }

    private static void click(Client c, int x, int z) {
        c.teleport(x + 0.5, G, z + 2.5);
        c.lookAt(x + 0.5, G + 0.5, z + 0.9);
        c.waitTicks(3);
        c.use(1);
        c.waitTicks(5);
    }

    private static String nbt(Client c, int x, int z) {
        JsonObject be = c.blockEntity(x, G, z);
        return be.has("nbt") && !be.get("nbt").isJsonNull() ? be.get("nbt").getAsString() : "";
    }
}
