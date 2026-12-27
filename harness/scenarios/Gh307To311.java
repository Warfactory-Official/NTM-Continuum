import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

public final class Gh307To311 implements Scenario {
    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(180_000L);
        c.cmd("gamemode creative");
        c.markLog();
        Fixtures.platform(c, 0, 100, 0, 12);
        c.cmd("fill -12 101 -12 12 107 12 minecraft:air");
        barrel(c);
        hemp(c);
        poison(c);
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]");
    }

    private static void barrel(Client c) {
        Fixtures.giveOnly(c, "hbm:machine_fluidtank", 1);
        c.teleport(0.5, 101, 3.5);
        c.lookAt(0.5, 100.98, 1.5);
        c.waitTicks(3);
        c.use(2);
        c.waitTicks(6);
        Expect.block(c, 0, 101, 0, "hbm:machine_fluidtank");
        c.cmd("data merge block 0 101 0 {tank:16000,tank_type:\"hbm:oil\"}");
        c.cmd("item replace block 0 101 0 container.4 with hbm:fluid_barrel");
        c.waitTicks(10);
        c.cmd("data merge block 0 101 0 {tank:251060}");
        open(c);
        c.clickSlot(5);
        c.clickSlot(2);
        c.waitTicks(10);
        checkSlots(c, 2, 3);
        Expect.that(c.blockEntity(0, 101, 0).toString().contains("11060"), "expected 11,060 mB left in the barrel");
        c.screenshot("partial-input");
        c.key("escape");
        c.waitTicks(5);
        c.cmd("item replace block 0 101 0 container.4 with hbm:fluid_barrel");
        c.waitTicks(10);
        open(c);
        checkSlots(c, 3, 2);
        c.screenshot("empty-output");
        c.key("escape");
        c.waitTicks(5);
    }

    private static void open(Client c) {
        c.hotbar(9);
        c.teleport(3.5, 101, 0.5);
        c.lookAt(1.5, 102.2, 0.5);
        c.waitTicks(3);
        c.use(2);
        c.waitScreen("GUIMachineFluidTank", 5_000L);
        c.waitTicks(5);
    }

    private static void checkSlots(Client c, int occupied, int vacant) {
        Expect.slotHolds(c, occupied, "hbm:fluid_barrel", 1);
        Expect.that(c.slot(vacant).get("empty").getAsBoolean(), "expected empty slot " + vacant);
    }

    private static void hemp(Client c) {
        c.cmd("setblock 7 100 1 minecraft:dirt");
        Fixtures.placeOnTop(c, "hbm:plant_tall_weed", 7, 100, 1);
        Expect.block(c, 7, 101, 1, "hbm:plant_tall_weed");
        Expect.block(c, 7, 102, 1, "hbm:plant_tall_weed");
        c.teleport(3.5, 101, 8.5);
        c.cmd("setblock 7 101 5 hbm:machine_thresher[facing=north]{t:100,t_type:\"hbm:woodoil\",isOn:1b}");
        c.waitTicks(10);
        Expect.block(c, 7, 101, 1, "hbm:plant_flower_weed");
        Expect.block(c, 7, 102, 1, "minecraft:air");
        c.cmd("execute if entity @e[type=minecraft:item,x=7,y=100,z=6,dx=4,dy=2,dz=4,nbt={Item:{id:\"hbm:plant_flower_weed\"}}]");
    }

    private static void poison(Client c) {
        c.cmd("setblock 8 101 -8 minecraft:grass_block");
        c.cmd("setblock -8 101 -8 hbm:bomb_multi");
        for (int slot = 0; slot < 6; slot++) {
            String item = slot == 2 || slot == 5 ? "hbm:powder_poison" : "minecraft:tnt";
            c.cmd("item replace block -8 101 -8 container." + slot + " with " + item);
        }
        c.cmd("setblock -8 102 -8 minecraft:redstone_block");
        c.waitTicks(15);
        Expect.block(c, 8, 101, -8, "hbm:waste_earth");
    }
}
