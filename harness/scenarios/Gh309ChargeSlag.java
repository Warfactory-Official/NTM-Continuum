import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Scenario;

public final class Gh309ChargeSlag implements Scenario {
    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(180_000L);
        c.cmd("gamemode creative");
        c.teleport(0.5, 130, -18.5);
        c.cmd("fill -15 111 -15 15 120 15 minecraft:dirt");
        c.cmd("summon hbm:entity_bullet_mk4 0.5 124 0.5 {config:\"hbm:ct_mortar_charge\",Motion:[0d,-1d,0d]}");
        c.waitTicks(60);
        c.teleport(0.5, 134, -16.5);
        c.lookAt(0.5, 119, 0.5);
        c.waitTicks(3);
        c.screenshot("charge-crater");
        String replace = "fill -15 111 -15 15 120 15 minecraft:air replace hbm:block_slag[cracked=";
        var cracked = c.tryCmd(replace + "true]");
        Expect.that(!cracked.failed() && !cracked.nothingToDo(), "cracked slag in crater " + cracked);
        var plain = c.tryCmd(replace + "false]");
        Expect.that(plain.nothingToDo(), "no plain slag in crater " + plain);
    }
}
