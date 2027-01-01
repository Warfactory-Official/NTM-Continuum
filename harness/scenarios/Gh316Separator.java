import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Runs;
import dev.golem.harness.api.Scenario;

@Runs(on = "1.21.1-neoforge", with = "mekanism")
public final class Gh316Separator implements Scenario {
    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        Fixtures.platform(c, 0, 100, 0, 10);
        c.cmd("fill -9 101 -8 9 108 8 minecraft:air");
        Fixtures.giveOnly(c, "hbm:network_separator", 1);
        c.teleport(0.5, 101, 3.5);
        c.waitTicks(4);
        c.lookAt(0.5, 100.98, 0.5);
        c.waitTicks(3);
        c.use(2);
        c.waitTicks(6);
        String state = c.block(0, 101, 0).get("state").getAsString();
        Expect.that(state.contains("network_separator") && state.contains("facing=south"), state);
        Fixtures.placeOnTop(c, "hbm:machine_battery_socket", -6, 100, 0);
        c.waitTicks(8);
        c.cmd("fill -5 101 0 -2 101 0 hbm:red_cable replace minecraft:air");
        c.cmd("setblock 2 101 0 hbm:red_cable");
        Fixtures.placeOnTop(c, "mekanism:energized_smelter", 3, 100, 0);
        c.waitTicks(10);
        Expect.that(!smelter(c).contains("stored:"), "The smelter starts empty");
        c.cmd("data merge block -6 101 0 {redLow:2s,inventory:{Items:[{Slot:0b,id:\"hbm:battery_creative\",count:1}]}}");
        c.waitTicks(80);
        String charged = smelter(c);
        Expect.that(charged.contains("stored: 20000L"), "The smelter should hold 8 kFE at 2.5 J/FE " + charged);
    }

    private static String smelter(Client c) {
        var be = c.blockEntity(3, 101, 0);
        Expect.that(be.get("block").getAsString().equals("mekanism:energized_smelter"), be.toString());
        return be.get("nbt").getAsString();
    }
}
