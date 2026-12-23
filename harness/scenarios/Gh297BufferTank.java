import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * GitHub issue 297, the reporter's layout: a tank that only sends, a tank that only receives, a combustion engine, one
 * pipe between each pair. The receiving tank keeps the fluid; clicked over to buffer in its GUI, it passes fluid on.
 */
public final class Gh297BufferTank implements Scenario {

    private static final int Y = 100, G = 101;
    private static final int SOURCE = 4, BUFFER = 0, ENGINE = -3;

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        c.cmd("gamemode creative");
        c.markLog();

        build(c);
        int[] input = measure(c, "10-input", true);
        int[] buffer = measure(c, "20-buffer", false);

        Expect.that(input[1] > 0 && input[2] == 0, "input only: the tank fills, the engine stays dry, got " + input[1] + " and " + input[2]);
        Expect.that(buffer[2] > 0, "buffer: the engine fills, got " + buffer[2]);
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]");
    }

    private static void build(Client c) {
        c.cmd("fill -12 " + G + " -12 12 " + (G + 5) + " 12 minecraft:air");
        c.waitTicks(5);
        Fixtures.platform(c, 0, Y, 0, 12);
        place(c, "hbm:machine_combustion_engine", 0.5, ENGINE + 2.5, ENGINE);
        place(c, "hbm:machine_fluidtank", 0.5, BUFFER + 3.5, BUFFER + 1);
        place(c, "hbm:machine_fluidtank", 0.5, SOURCE + 3.5, SOURCE + 1);
        for (int z : new int[] {SOURCE, BUFFER}) Expect.block(c, 0, G, z, "hbm:machine_fluidtank");
        Expect.block(c, 0, G, ENGINE, "hbm:machine_combustion_engine");
        String fluid = ",tank_type:\"hbm:heatingoil\"";
        c.cmd("data merge block 0 " + G + " " + BUFFER + " {tank:0,mode:0s" + fluid + "}");
        c.cmd("data merge block 0 " + G + " " + ENGINE + " {tank:0" + fluid + "}");
        pipe(c, "hbm:fluid_duct_neo", BUFFER + 2);
        pipe(c, "hbm:fluid_duct_neo", BUFFER - 2);
        c.cmd("data merge block 0 " + G + " " + SOURCE + " {tank:100000,mode:2s" + fluid + "}");
    }

    /** Reads the three tanks, then opens the middle one; {@code next} clicks its mode button once. */
    private static int[] measure(Client c, String shot, boolean next) {
        c.waitServerTicks(40);
        Fixtures.setBlock(c, 7, G + 5, 0, "minecraft:glass");
        c.teleport(7.5, G + 6, 0.5);
        c.lookAt(0.5, G, 0.5);
        c.waitTicks(10);
        c.screenshot(shot);
        int[] fill = {fill(c, SOURCE), fill(c, BUFFER), fill(c, ENGINE)};
        System.out.println("[Gh297] " + c.node() + " " + shot + ": source " + fill[0] + ", buffer " + fill[1] + ", engine " + fill[2]);
        c.hotbar(9);
        c.teleport(3.5, G, 0.5);
        c.lookAt(1.5, G + 1.2, 0.5);
        c.waitTicks(3);
        c.use(2);
        c.waitScreen("GUIMachineFluidTank", 5_000L);
        c.waitTicks(5);
        c.screenshot(shot + "-tank-gui");
        if (next) {
            JsonObject gui = c.screen();
            c.click(gui.get("left").getAsInt() + 160, gui.get("top").getAsInt() + 44);
            c.waitTicks(5);
        }
        c.key("escape");
        c.waitTicks(5);
        return fill;
    }

    private static void place(Client c, String item, double px, double pz, int bz) {
        Fixtures.giveOnly(c, item, 1);
        c.teleport(px, G, pz);
        c.lookAt(0.5, Y + 0.98, bz + 0.5);
        c.waitTicks(3);
        c.use(2);
        c.waitTicks(5);
    }

    private static void pipe(Client c, String item, int z) {
        Fixtures.setBlock(c, 1, G, z, item);
        Fixtures.giveOnly(c, c.node().startsWith("1.20.") ? "hbm:fluid_identifier{\"hbm:fluid\":\"hbm:heatingoil\"}"
                : "hbm:fluid_identifier[hbm:fluid=\"hbm:heatingoil\"]", 1);
        c.teleport(5.0, G, z + 0.5);
        c.lookAt(1.5, G + 0.5, z + 0.5);
        c.waitTicks(3);
        c.use(1);
        c.waitTicks(4);
        JsonObject be = c.blockEntity(1, G, z);
        Expect.that(be.toString().contains("hbm:heatingoil"), item + " typed to heating oil: " + be);
    }

    private static final Pattern TANK = Pattern.compile("(?<![\\w_])tank\\s*:\\s*(-?\\d+)");

    private static int fill(Client c, int z) {
        JsonElement nbt = c.blockEntity(0, G, z).get("nbt");
        if (nbt == null || nbt.isJsonNull()) return -1;
        Matcher m = TANK.matcher(nbt.getAsString());
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }
}
