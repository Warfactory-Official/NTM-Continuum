import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

import java.util.ArrayList;
import java.util.List;

/**
 * The 1.7 X5894 sky and radar visuals in a real client: the satellite break-up of the client command
 * {@code /ntmclientdbg sat} (flash, shockwave, burning debris) shot over a few seconds looking up, and the tracking
 * radar's dish rising and turning once it runs. The break-up has no query to read, so its proof is the shots.
 */
public final class X5894Sky implements Scenario {

    private static final int Y = 100, G = 101;

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        c.markLog();
        Fixtures.platform(c, 0, Y, 0, 12);
        for (int y = G; y <= Y + 12; y++) c.cmd("fill -12 " + y + " -12 12 " + y + " 12 minecraft:air");
        c.cmd("gamemode creative");
        List<String> bad = new ArrayList<>();

        asat(c, bad);
        radarDish(c, bad);

        c.cmd("time set 6000");
        Expect.logCleanSinceMark(c, "(?i)exception.*(sky|asat|satdebris|satexplosion|tracking)");
        Expect.that(bad.isEmpty(), String.join("; ", bad));
    }

    /** Typed in chat, because only the client's dispatcher knows the command; the debris spreads over about 10 s. */
    private void asat(Client c, List<String> bad) {
        c.cmd("time set 18000");
        c.teleport(0.5, G, 0.5);
        c.look(0, -90);
        c.key("f1");
        c.waitTicks(20);
        c.screenshot("00-sky-before");

        c.markLog();
        c.key("t");
        c.waitTicks(4);
        c.type("/ntmclientdbg sat");
        c.waitTicks(2);
        c.key("enter");
        c.waitTicks(1);
        List<String> unknown = c.logSinceMark("Unknown or incomplete command|Unknown command");
        if (!unknown.isEmpty()) bad.add("/ntmclientdbg is not a client command: " + unknown);

        int[] at = {2, 10, 30, 60, 100, 160};
        int waited = 1;
        for (int i = 0; i < at.length; i++) {
            c.waitTicks(at[i] - waited);
            waited = at[i];
            c.screenshot(String.format("%02d-asat-t%03d", i + 1, at[i]));
        }
        // the break-up lies up to a few hundred blocks off; a ring of shots 40 degrees up catches where it went
        for (int yaw = 0; yaw < 360; yaw += 90) {
            c.look(yaw, -40);
            c.waitTicks(3);
            c.screenshot("07-asat-ring-yaw" + yaw);
        }
        c.key("f1");
        c.waitTicks(2);
    }

    /** A powered radar in a mode is active under open sky: the dish lifts from -85 to -45 and turns to -15. */
    private void radarDish(Client c, List<String> bad) {
        c.cmd("time set 6000");
        int x = 0, z = -2;
        Fixtures.giveOnly(c, "hbm:machine_tracking_radar", 1);
        c.teleport(x + 0.5, G, z + 3.5);
        c.waitTicks(4);
        c.lookAt(x + 0.5, Y + 0.98, z + 0.5);
        Fixtures.waitForTarget(c, x, Y, z);
        c.use(2);
        c.waitTicks(10);
        int[] core = null;
        for (int dz = 0; dz >= -2 && core == null; dz--) for (int dx = -1; dx <= 1; dx++) {
            JsonElement be = c.block(x + dx, G, z + dz).get("block_entity");
            if (be != null && !be.isJsonNull() && be.getAsString().endsWith(".TileEntityMachineTrackingRadar")) {
                core = new int[] {x + dx, G, z + dz};
                break;
            }
        }
        if (core == null) {
            bad.add("the tracking radar formed no core");
            return;
        }
        c.cmd("clear");
        c.teleport(core[0] + 9.5, G + 4, core[2] + 9.5);
        c.lookAt(core[0] + 0.5, G + 7, core[2] + 0.5);
        c.waitTicks(20);
        c.screenshot("10-dish-idle");

        String battery = c.node().startsWith("1.20.1")
                ? "{Slot:0b,id:\"hbm:battery_creative\",Count:1b}"
                : "{Slot:0b,id:\"hbm:battery_creative\",count:1}";
        c.cmd("data merge block " + core[0] + " " + core[1] + " " + core[2] + " {mode:0,inventory:{Items:[" + battery + "]}}");
        c.waitTicks(20);
        String data = nbt(c, core);
        System.out.println("[X5894Sky] " + c.node() + " radar " + data);
        if (!data.contains("mode:0")) bad.add("the radar did not take mode 0: " + data);
        if (!data.contains("battery_creative")) bad.add("the creative battery is not in the radar: " + data);
        if (data.contains("power:0L")) bad.add("the creative battery did not charge the radar: " + data);
        c.screenshot("11-dish-rising");
        c.waitTicks(40);
        c.screenshot("12-dish-turning");
        c.waitTicks(120);
        c.screenshot("13-dish-up");
    }

    private static String nbt(Client c, int[] at) {
        JsonObject be = c.blockEntity(at[0], at[1], at[2]);
        return be.has("nbt") && !be.get("nbt").isJsonNull() ? be.get("nbt").getAsString().replaceAll("\\s+", "") : "";
    }
}
