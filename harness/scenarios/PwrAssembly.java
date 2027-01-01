import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

public final class PwrAssembly implements Scenario {
    @Override
    public void run(Client c) throws Exception {
        if (c.screenClass() != null) c.key("escape");
        c.waitTicks(5);
        c.useFlatWorld();
        c.cmd("gamemode creative");
        c.cmd("clear @s");
        Fixtures.platform(c, 0, 100, 0, 18);
        c.teleport(0.5, 101, 3.5);
        // A corner entry into a 14-cubed core gives a deep scan within the 4096-cell limit.
        c.cmd("fill -1 100 -15 14 115 0 hbm:pwr_casing");
        c.cmd("fill 0 101 -14 13 114 -1 hbm:pwr_channel");
        c.cmd("setblock 0 101 -1 hbm:pwr_fuel");
        c.cmd("setblock 0 101 -2 hbm:pwr_neutron_source");
        c.cmd("setblock 1 101 0 hbm:pwr_port");
        c.cmd("setblock 0 101 0 hbm:pwr_controller[facing=south]");
        c.lookAt(0.5, 101.5, 0.5);
        c.waitTicks(10);
        c.use();
        c.waitTicks(45);
        String data = c.blockEntity(0, 101, 0).get("nbt").getAsString().replace(" ", "");
        Expect.that(data.contains("assembled:1b") && data.contains("channelCount:2742")
                && data.contains("rodCount:1") && data.contains("sourceCount:1") && data.contains("portCount:1"), data);
        c.use();
        c.waitTicks(10);
        Expect.that(String.valueOf(c.screenClass()).endsWith(".GUIPWR"), "PWR screen " + c.screenClass());
        c.key("escape");
    }
}
