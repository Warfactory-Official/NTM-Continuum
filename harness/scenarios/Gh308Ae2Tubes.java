import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Runs;
import dev.golem.harness.api.Scenario;

@Runs(on = {"26.1-neoforge", "1.21.1-neoforge", "1.20.1-forge", "1.20.1-fabric"}, with = "ae2")
public final class Gh308Ae2Tubes implements Scenario {
    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(180_000L);
        Fixtures.platform(c, 0, 100, 0, 8);
        c.cmd("gamemode creative");
        Fixtures.giveOnly(c, "hbm:screwdriver", 1);
        c.hotbar(1);
        String cable = "ae2:cable_bus{cable:{id:\"ae2:fluix_glass_cable\"},west:{id:\"ae2:";
        for (String block : new String[]{"ae2:interface", "ae2:pattern_provider",
                cable + "cable_interface\"}}", cable + "cable_pattern_provider\"}}"}) {
            c.cmd("fill -3 101 -3 3 106 3 minecraft:air");
            Fixtures.setBlock(c, 1, 101, 0, block);
            boolean isolated = block.equals("ae2:interface");
            if (!isolated) {
                Fixtures.setBlock(c, 2, 101, 0, "ae2:creative_energy_cell");
                Fixtures.setBlock(c, 2, 101, 1, "ae2:creative_energy_cell");
                Fixtures.setBlock(c, 1, 101, 1, "ae2:drive{inv:{item0:{id:\"ae2:item_storage_cell_1k\",count:1,Count:1b}}}");
            }
            Fixtures.setBlock(c, 0, 101, 0, "hbm:pneumatic_tube");
            c.teleport(0.5, 103, 0.5);
            c.lookAt(0.5, 102, 0.5);
            Fixtures.waitForTarget(c, 0, 101, 0);
            for (boolean sneak : new boolean[]{false, true}) {
                if (sneak) {
                    c.use(1);
                    c.waitTicks(8);
                    c.keyDown("key.sneak");
                }
                c.waitTicks(3);
                c.use(1);
                c.waitTicks(6);
                if (sneak) c.keyUp("key.sneak");
                c.waitTicks(3);
                String nbt = c.blockEntity(0, 101, 0).toString().replaceAll("\\s+", "");
                Expect.that(nbt.contains((sneak ? "ejectionDir" : "insertionDir") + ":5b"), block + " " + nbt);
            }
            Fixtures.setBlock(c, -2, 101, 0, "minecraft:chest");
            Fixtures.setBlock(c, -1, 101, 0, "hbm:pneumatic_tube");
            c.cmd("item replace block -2 101 0 container.0 with minecraft:cobblestone 16");
            c.teleport(-0.5, 103, 0.5);
            c.lookAt(-0.5, 102, 0.5);
            Fixtures.waitForTarget(c, -1, 101, 0);
            c.use(1);
            c.waitTicks(10);
            c.cmd("data merge block -1 101 0 {tank:4000}");
            c.waitTicks(100);
            String drive = isolated ? "" : c.blockEntity(1, 101, 1).toString();
            String buffer = c.blockEntity(1, 101, 0).toString();
            Expect.that((drive + buffer).contains("minecraft:cobblestone"), block + " buffer " + buffer);
            Expect.that(!c.blockEntity(-2, 101, 0).toString().contains("minecraft:cobblestone"), "source emptied");
            if (isolated) {
                c.cmd("fill -1 101 0 0 101 0 minecraft:air");
                Fixtures.setBlock(c, -1, 101, 0, "hbm:pneumatic_tube{ejectionDir:4b}");
                Fixtures.setBlock(c, 0, 101, 0, "hbm:pneumatic_tube{insertionDir:5b,tank:4000,tank_p:1s,tank_type:\"hbm:air\"}");
                c.waitTicks(80);
                String chest = c.blockEntity(-2, 101, 0).get("nbt").getAsString().replaceAll("\\s+", "");
                Expect.that(chest.contains("minecraft:cobblestone") && chest.toLowerCase().contains("count:16"), chest);
                Expect.that(!c.blockEntity(1, 101, 0).toString().contains("minecraft:cobblestone"), "interface emptied");
            }
        }
    }
}
