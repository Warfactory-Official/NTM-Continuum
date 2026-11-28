import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * GitHub issue 251: the Redstone-over-Radio gauge's screwdriver screen played no click sound. 1.7
 * {@code GUIScreenRBMKGauge} plays {@code gui.button.press} at 0.5 + 0.25 when a toggle turns on, 0.5 when it turns
 * off, and 1.0 on save; its siblings (keypad, lever, numitron, graph, indicator) do the same. Every panel is opened with
 * a sneak + screwdriver right-click and its toggles and save button are clicked for real.
 */
public final class Gh251RorPanelSounds implements Scenario {

    private static final int X = 2200, Y = 100, Z = 2200, PY = Y + 2;
    private static final Pattern PITCH = Pattern.compile("pitch=([0-9.]+)");

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(180_000L);
        if (c.screenClass() != null) { c.key("escape"); c.waitScreen("none", 5000); }
        Fixtures.platform(c, X, Y, Z, 12);
        c.cmd("gamemode creative");
        String[] panels = {"rbmk_gauge", "rbmk_key_pad", "rbmk_lever", "rbmk_numitron", "rbmk_graph", "rbmk_indicator"};
        for (int i = 0; i < panels.length; i++) Fixtures.setBlock(c, X - 5 + i * 2, PY, Z, "hbm:" + panels[i] + "[facing=south]");
        List<String> failures = new ArrayList<>();

        open(c, X - 5, "Gauge");
        int[] gui = gui(c, 256, 204);
        String previous = c.setOption("sound_capture", "true");
        try {
            click(c, gui[0] + 119, gui[1] + 62, "gauge active on", 0.75F, failures);
            click(c, gui[0] + 119, gui[1] + 62, "gauge active off", 0.5F, failures);
            click(c, gui[0] + 137, gui[1] + 98, "gauge polling on", 0.75F, failures);
            click(c, gui[0] + 218, gui[1] + 26, "gauge save", 1.0F, failures);
            c.screenshot("gh251-gauge");
            close(c);

            open(c, X - 3, "Keypad");
            gui = gui(c, 256, 204);
            click(c, gui[0] + 119, gui[1] + 62, "keypad active on", 0.75F, failures);
            click(c, gui[0] + 137, gui[1] + 62, "keypad polling on", 0.75F, failures);
            click(c, gui[0] + 218, gui[1] + 26, "keypad save", 1.0F, failures);
            close(c);

            open(c, X - 1, "Lever");
            gui = gui(c, 256, 150);
            click(c, gui[0] + 119, gui[1] + 62, "lever active on", 0.75F, failures);
            click(c, gui[0] + 218, gui[1] + 26, "lever save", 1.0F, failures);
            close(c);

            open(c, X + 1, "Numeric Display");
            gui = gui(c, 256, 150);
            click(c, gui[0] + 132, gui[1] + 62, "numitron active on", 0.75F, failures);
            click(c, gui[0] + 204, gui[1] + 62, "numitron shorten off (1.7 default on)", 0.5F, failures);
            click(c, gui[0] + 218, gui[1] + 26, "numitron save", 1.0F, failures);
            close(c);

            open(c, X + 3, "Graph");
            gui = gui(c, 256, 150);
            click(c, gui[0] + 119, gui[1] + 62, "graph active on", 0.75F, failures);
            click(c, gui[0] + 218, gui[1] + 26, "graph save", 1.0F, failures);
            close(c);

            open(c, X + 5, "Indicator Lights");
            gui = gui(c, 256, 258);
            click(c, gui[0] + 119, gui[1] + 44, "indicator active on", 0.75F, failures);
            click(c, gui[0] + 218, gui[1] + 17, "indicator save", 1.0F, failures);
            close(c);
        } finally {
            c.setOption("sound_capture", previous);
            if (c.screenClass() != null) c.key("escape");
        }
        JsonObject gauge = c.blockEntity(X - 5, PY, Z);
        String nbt = gauge.get("nbt").getAsString().replaceAll("\\s", "");
        System.out.println("[Gh251] " + c.node() + " gauge after save: " + nbt);
        Expect.that(failures.isEmpty(), "panel clicks: " + failures);
    }

    private static void click(Client c, int x, int y, String what, float pitch, List<String> failures) {
        c.markLog();
        c.click(x, y);
        c.waitTicks(4);
        List<String> clicks = c.logSinceMark("\\[harness-sound\\] id=minecraft:ui\\.button\\.click");
        List<String> seen = new ArrayList<>();
        for (String line : clicks) {
            Matcher m = PITCH.matcher(line);
            seen.add(m.find() ? m.group(1) : "?");
        }
        String shown = seen.isEmpty() ? "none" : String.join(",", seen);
        System.out.println("[Gh251] " + c.node() + " " + what + ": " + shown);
        if (seen.size() != 1 || Math.abs(Float.parseFloat(seen.get(0)) - pitch) > 0.01F) {
            failures.add(what + " played " + shown + ", 1.7 plays one click at pitch " + String.format(Locale.ROOT, "%.2f", pitch));
        }
    }

    /** Sneak + screwdriver right-click on the panel's front face, then wait for its screen. */
    private static void open(Client c, int x, String title) {
        Fixtures.giveOnly(c, "hbm:screwdriver", 1);
        c.teleport(x + 0.5, Y + 1, Z + 2.5);
        c.waitTicks(3);
        c.lookAt(x + 0.5, PY + 0.5, Z + 0.74);
        c.waitTicks(1);
        c.keyDown("key.sneak");
        c.waitTicks(2);
        c.use(2);
        c.waitTicks(2);
        c.keyUp("key.sneak");
        c.waitScreen(title, 5000);
        c.waitTicks(3);
    }

    private static void close(Client c) {
        c.key("escape");
        c.waitScreen("none", 5000);
        c.waitTicks(2);
    }

    /** {guiLeft, guiTop} for a centred sheet of the given size. */
    private static int[] gui(Client c, int w, int h) {
        JsonObject status = c.status();
        int width = status.get("gui_width").getAsInt(), height = status.get("gui_height").getAsInt();
        return new int[] {(width - w) / 2, (height - h) / 2};
    }
}
