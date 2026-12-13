import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

import java.util.ArrayList;
import java.util.List;

/**
 * The 1.7 X5896 changes a player sees: the calculation relay's concatenate button (lit, tooltip, saved as {@code m})
 * and a mass storage unit in output mode drawing its count in red next to a green one.
 */
public final class X5896Screens implements Scenario {

    private static final int Y = 100, G = 101;

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        c.markLog();
        Fixtures.platform(c, 0, Y, 0, 16);
        for (int y = G; y <= Y + 8; y++) c.cmd("fill -16 " + y + " -16 16 " + y + " 16 minecraft:air");
        c.cmd("gamemode creative");
        c.cmd("gamerule sendCommandFeedback false");
        List<String> bad = new ArrayList<>();

        relay(c, bad);
        massStorage(c, bad);

        c.cmd("gamerule sendCommandFeedback true");
        Expect.logCleanSinceMark(c, "(?i)exception.*(radio|relay|mass)");
        Expect.that(bad.isEmpty(), String.join("; ", bad));
    }

    private void relay(Client c, List<String> bad) {
        int x = 0, z = -6;
        Fixtures.setBlock(c, x, G, z, "hbm:radio_torch_relay[facing=up]");
        c.waitTicks(5);
        c.cmd("clear");
        c.hotbar(9);
        c.teleport(x + 0.5, G, z + 2.5);
        c.waitTicks(3);
        c.lookAt(x + 0.5, G + 0.4, z + 0.5);
        c.waitTicks(3);
        c.use(2);
        c.waitScreen("GUIScreenRadioTorchRelay", 5_000L);
        c.waitTicks(3);
        JsonObject s = c.screen();
        int left = s.get("left").getAsInt(), top = s.get("top").getAsInt();

        c.mouseMove(left + 146, top + 26);
        c.waitTicks(3);
        c.screenshot("00-relay-calculate");
        c.click(left + 146, top + 26);
        c.waitTicks(10);
        if (!nbt(c, x, G, z).contains("m:1b")) bad.add("the concatenate button did not reach the server: " + nbt(c, x, G, z));
        c.mouseMove(left + 146, top + 26);
        c.waitTicks(3);
        c.screenshot("01-relay-concatenate");
        c.click(left + 146, top + 26);
        c.waitTicks(10);
        if (!nbt(c, x, G, z).contains("m:0b")) bad.add("a second click kept concatenate on: " + nbt(c, x, G, z));
        close(c);
    }

    private void massStorage(Client c, List<String> bad) {
        boolean legacy = c.node().startsWith("1.20.1");
        storage(c, legacy, 2, false);
        storage(c, legacy, -2, true);
        c.waitTicks(20);
        if (!nbt(c, -2, G + 1, 4).contains("output:1b")) bad.add("the unit is not in output mode: " + nbt(c, -2, G + 1, 4));
        c.setOption("hide_gui", "true");
        c.teleport(0.5, G, 1.0);
        c.lookAt(0.5, G + 1.5, 4.0);
        c.waitTicks(10);
        c.screenshot("02-mass-storage-green-and-red");
        c.setOption("hide_gui", "false");
    }

    /** A north-facing unit holding 5000 stone two blocks up from the floor; output on draws the count red. */
    private static void storage(Client c, boolean legacy, int x, boolean output) {
        int y = G + 1, z = 4;
        c.cmd("setblock " + x + " " + y + " " + z + " hbm:mass_storage_iron[facing=north]");
        String count = legacy ? "Count:1b" : "count:1";
        String flags = "stack:5000,output:" + (output ? "1b" : "0b");
        String carried = legacy ? "CarriedData:{" + flags + "}," : "";
        c.cmd("data merge block " + x + " " + y + " " + z + " {" + carried + flags
                + ",inventory:{Items:[{Slot:1b,id:\"minecraft:stone\"," + count + "}]}}");
    }

    private static void close(Client c) {
        for (int i = 0; i < 3 && c.screenClass() != null; i++) {
            c.key("escape");
            c.waitTicks(5);
        }
        c.waitScreen("none", 5_000L);
        c.waitTicks(2);
    }

    private static String nbt(Client c, int x, int y, int z) {
        JsonObject be = c.blockEntity(x, y, z);
        return be.has("nbt") && !be.get("nbt").isJsonNull() ? be.get("nbt").getAsString().replaceAll("\\s+", "") : "";
    }
}
