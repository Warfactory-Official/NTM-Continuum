import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * The 1.7 X5911 screens in a real client: the new ZIRNOX panel (230 x 251, measured against gui_zirnox.png, then lit),
 * AUTOCAL suspended and resumed through a Redstone-over-Radio controller with its log turning orange while suspended,
 * and the satellite cargo pad, whose shift-click moves only a satellite chip, into the chip slot.
 */
public final class X5911Screens implements Scenario {

    private static final int Y = 100, G = 101;
    private static final Path ZIRNOX_TEXTURE = Path.of("src/main/resources/assets/hbm/textures/gui/reactors/gui_zirnox.png");

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        if (c.screenClass() != null) c.key("escape");
        c.markLog();
        Fixtures.platform(c, 0, Y, 0, 16);
        c.cmd("gamerule sendCommandFeedback false");
        String scale = c.setOption("gui_scale", "2");
        List<String> bad = new ArrayList<>();
        try {
            zirnox(c, bad);
            autocal(c, bad);
            satDock(c, bad);
        } finally {
            close(c);
            if (scale != null) c.setOption("gui_scale", scale);
            c.cmd("gamemode creative");
            c.cmd("gamerule sendCommandFeedback true");
        }
        Expect.logCleanSinceMark(c, "(?i)exception.*(zirnox|autocal|satdock|sat_dock|screen|menu)|/(ERROR|FATAL)[]].*hbm");
        Expect.that(bad.isEmpty(), String.join("; ", bad));
    }

    private void zirnox(Client c, List<String> bad) throws Exception {
        int x = 0, z = 2;
        Fixtures.giveOnly(c, "hbm:machine_zirnox", 1);
        c.teleport(x + 0.5, G, z - 2.5);
        c.waitTicks(3);
        c.lookAt(x + 0.5, Y + 0.98, z + 0.5);
        Fixtures.waitForTarget(c, x, Y, z);
        c.use(2);
        c.waitTicks(10);
        c.cmd("clear");
        c.teleport(x + 0.5, G, z - 2.5);
        Fixtures.interact(c, x, G, z);
        c.waitScreen("GUIReactorZirnox", 5_000L);
        c.mouseMove(1, 1);
        c.waitTicks(10);
        JsonObject screen = c.screen();
        int w = screen.get("image_width").getAsInt(), h = screen.get("image_height").getAsInt();
        if (w != 230 || h != 251) bad.add("ZIRNOX screen is " + w + "x" + h + ", 1.7 X5911 draws 230x251");
        BufferedImage shot = ImageIO.read(c.screenshot("10-zirnox").toFile());
        double match = matchTexture(c, shot, screen);
        System.out.println("[X5911Screens] " + c.node() + " ZIRNOX background match " + String.format("%.3f", match));
        if (match < 0.85) bad.add("ZIRNOX background matches gui_zirnox.png at " + String.format("%.3f", match));

        int carbonIn = -1, carbonOut = -1, inventory = 0;
        for (JsonElement e : screen.getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            if (s.get("player_inventory").getAsBoolean()) { inventory++; continue; }
            int sx = s.get("x").getAsInt() - screen.get("left").getAsInt(), sy = s.get("y").getAsInt() - screen.get("top").getAsInt();
            if (sx == 154 && sy == 122) carbonIn = s.get("index").getAsInt();
            if (sx == 172 && sy == 122) carbonOut = s.get("index").getAsInt();
        }
        if (carbonIn != 24 || carbonOut != 25) bad.add("CO2 slots at 1.7's (154,122)/(172,122): in=" + carbonIn + " out=" + carbonOut);
        if (screen.getAsJsonArray("slots").size() != 26 + 36 || inventory != 36) {
            bad.add("ZIRNOX menu has " + screen.getAsJsonArray("slots").size() + " slots, expected 24 rods, 2 CO2 and 36");
        }

        // the control switch at (157, 26) turns the reactor on and lights the rod grid
        int left = screen.get("left").getAsInt(), top = screen.get("top").getAsInt();
        c.click(left + 165, top + 34);
        c.waitTicks(10);
        c.mouseMove(1, 1);
        c.waitTicks(4);
        c.screenshot("11-zirnox-on");
        String nbt = c.blockEntity(x, G, z + 2).toString().replaceAll("\\s", "");
        if (!nbt.contains("isOn:1b")) bad.add("the ZIRNOX control switch did not turn it on: " + nbt);
        c.click(left + 165, top + 34);
        c.waitTicks(6);
        close(c);
    }

    /** Pixels of the opaque texture that the screenshot shows unchanged, over the GUI's own area. */
    private static double matchTexture(Client c, BufferedImage shot, JsonObject screen) throws Exception {
        if (!Files.exists(ZIRNOX_TEXTURE)) return 0;
        BufferedImage tex = ImageIO.read(ZIRNOX_TEXTURE.toFile());
        double scale = shot.getWidth() / c.status().get("gui_width").getAsDouble();
        double texScale = tex.getWidth() / 256.0;
        int left = screen.get("left").getAsInt(), top = screen.get("top").getAsInt();
        int total = 0, same = 0;
        for (int v = 0; v < 251; v++) for (int u = 0; u < 230; u++) {
            int t = tex.getRGB((int) (u * texScale), (int) (v * texScale));
            if ((t >>> 24) < 255) continue;
            int sx = (int) ((left + u + 0.5) * scale), sy = (int) ((top + v + 0.5) * scale);
            if (sx < 0 || sy < 0 || sx >= shot.getWidth() || sy >= shot.getHeight()) continue;
            total++;
            if (diff(t, shot.getRGB(sx, sy)) <= 24) same++;
        }
        return total == 0 ? 0 : (double) same / total;
    }

    /**
     * An AUTOCAL running a loop, a controller on its side on channel x5911: suspend stops the program and colours the
     * log orange, the on button resumes it, disable and enable switch it off and on.
     */
    private void autocal(Client c, List<String> bad) {
        int x = 8, z = 2;
        JsonObject placed = Fixtures.placeOnTop(c, "hbm:radio_autocal", x, Y, z);
        if (!placed.toString().contains("radio_autocal")) {
            bad.add("the AUTOCAL was not placed: " + placed);
            return;
        }
        c.cmd("data merge block " + x + " " + G + " " + z
                + " {isOn:1b,script:[\"dest loop\",\"buffer tick\",\"nop\",\"jmp loop\"]}");
        c.waitTicks(10);

        // 1.7 attaches a controller only to a block entity right behind it: the AUTOCAL's lower block, not its top
        if (sneakWorks(c)) {
            Fixtures.giveOnly(c, "hbm:radio_torch_controller", 1);
            c.teleport(x + 2.5, G, z + 0.5);
            c.waitTicks(2);
            c.lookAt(x + 0.99, G + 0.5, z + 0.5);
            Fixtures.waitForTarget(c, x, G, z);
            // the AUTOCAL has a screen, so the controller goes on with a sneak-click
            c.keyDown("key.sneak");
            c.waitTicks(5);
            c.use(2);
            c.waitTicks(4);
            c.keyUp("key.sneak");
            close(c);
        } else {
            Fixtures.setBlock(c, x + 1, G, z, "hbm:radio_torch_controller[facing=east]");
        }
        c.cmd("clear");
        String controller = c.block(x + 1, G, z).toString();
        if (!controller.contains("radio_torch_controller")) {
            bad.add("the controller was not placed on the AUTOCAL: " + controller);
            return;
        }
        c.cmd("data merge block " + (x + 1) + " " + G + " " + z + " {channel:\"x5911\"}");
        c.waitTicks(4);

        String state = autocalNbt(c, x, z);
        if (!state.contains("isOn:1b")) bad.add("the AUTOCAL is not running its loop: " + state);
        openAutocal(c, x, z);
        int[] running = logColours(c, "20-autocal-running");
        close(c);

        send(c, "x5911", "suspend");
        state = autocalNbt(c, x, z);
        System.out.println("[X5911Screens] " + c.node() + " after suspend: " + state);
        if (!state.contains("suspended:1b") || !state.contains("isOn:1b")) bad.add("RoR suspend did not suspend: " + state);
        String program = programIndex(state);
        c.waitTicks(20);
        if (!programIndex(autocalNbt(c, x, z)).equals(program)) bad.add("the suspended program kept running");
        openAutocal(c, x, z);
        int[] suspended = logColours(c, "21-autocal-suspended");
        JsonObject screen = c.screen();
        c.click(screen.get("left").getAsInt() + 17, screen.get("top").getAsInt() + 45);
        c.waitTicks(10);
        c.mouseMove(1, 1);
        int[] resumed = logColours(c, "22-autocal-resumed-by-button");
        close(c);
        state = autocalNbt(c, x, z);
        if (!state.contains("suspended:0b") || !state.contains("isOn:1b")) bad.add("the on button did not resume: " + state);

        System.out.println("[X5911Screens] " + c.node() + " log green/orange running " + running[0] + "/" + running[1]
                + " suspended " + suspended[0] + "/" + suspended[1] + " resumed " + resumed[0] + "/" + resumed[1]);
        if (running[0] < 20 || running[1] > 0) bad.add("the running log is not green: " + running[0] + "/" + running[1]);
        if (suspended[1] < 20 || suspended[0] > 0) bad.add("the suspended log is not orange: " + suspended[0] + "/" + suspended[1]);
        if (resumed[0] < 20 || resumed[1] > 0) bad.add("the resumed log is not green: " + resumed[0] + "/" + resumed[1]);

        send(c, "x5911", "disable");
        state = autocalNbt(c, x, z);
        if (!state.contains("isOn:0b")) bad.add("RoR disable did not shut it down: " + state);
        send(c, "x5911", "enable");
        state = autocalNbt(c, x, z);
        if (!state.contains("isOn:1b")) bad.add("RoR enable did not start it: " + state);
        c.cmd("fill " + x + " " + G + " " + z + " " + (x + 1) + " " + (G + 1) + " " + z + " minecraft:air");
    }

    /** Whether holding the sneak key makes the player sneak; on legacy Fabric JEI's Shift mapping can take the key. */
    private static boolean sneakWorks(Client c) {
        c.keyDown("key.sneak");
        c.waitTicks(5);
        boolean sneaking = c.player().get("sneaking").getAsBoolean();
        c.keyUp("key.sneak");
        c.waitTicks(3);
        if (!sneaking) System.out.println("[X5911] " + c.node() + " the sneak key does not make the player sneak; sneak-click steps are skipped or done by command");
        return sneaking;
    }

    private static void openAutocal(Client c, int x, int z) {
        c.teleport(x + 0.5, G, z - 2.5);
        Fixtures.interact(c, x, G, z);
        c.waitScreen("Autocal", 5_000L);
        c.mouseMove(1, 1);
        c.waitTicks(8);
    }

    /** Green (0x00ff00) and orange (0xff8000) pixels in the log panel, which starts at (7, 63). */
    private static int[] logColours(Client c, String name) {
        try {
            BufferedImage shot = ImageIO.read(c.screenshot(name).toFile());
            JsonObject screen = c.screen();
            double scale = shot.getWidth() / c.status().get("gui_width").getAsDouble();
            int left = screen.get("left").getAsInt(), top = screen.get("top").getAsInt();
            int green = 0, orange = 0;
            for (int v = 63; v < 135; v++) for (int u = 5; u < 170; u++) {
                int sx = (int) ((left + u + 0.5) * scale), sy = (int) ((top + v + 0.5) * scale);
                if (sx >= shot.getWidth() || sy >= shot.getHeight()) continue;
                int p = shot.getRGB(sx, sy);
                int r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255;
                if (r < 40 && g > 215 && b < 40) green++;
                if (r > 215 && g > 100 && g < 156 && b < 40) orange++;
            }
            return new int[] {green, orange};
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String autocalNbt(Client c, int x, int z) {
        return c.blockEntity(x, G, z).toString().replaceAll("\\s", "");
    }

    private static String programIndex(String nbt) {
        int i = nbt.indexOf("current:");
        return i < 0 ? nbt : nbt.substring(i, Math.min(nbt.length(), i + 12));
    }

    private static void send(Client c, String channel, String message) {
        JsonObject q = new JsonObject();
        JsonArray a = new JsonArray();
        a.add(channel);
        a.add(message);
        q.add("rtty", a);
        c.query("hbm_gapsc", q);
        c.waitTicks(8);
    }

    /** Shift-clicking a satellite chip lands in slot 15; any other item stays where it is. */
    private void satDock(Client c, List<String> bad) {
        int x = 0, z = -8;
        Fixtures.giveOnly(c, "hbm:sat_dock", 1);
        c.cmd("give @s hbm:sat_chip 1");
        c.cmd("give @s minecraft:iron_ingot 16");
        c.teleport(x + 0.5, G, z - 2.5);
        c.waitTicks(3);
        c.lookAt(x + 0.5, Y + 0.98, z + 0.5);
        Fixtures.waitForTarget(c, x, Y, z);
        c.use(2);
        c.waitTicks(10);
        c.teleport(x + 0.5, G, z - 2.5);
        Fixtures.interact(c, x, G, z + 1);
        c.waitScreen("SatDock", 5_000L);
        c.waitTicks(5);

        int chip = playerSlot(c, "hbm:sat_chip"), iron = playerSlot(c, "minecraft:iron_ingot");
        Expect.that(chip >= 0 && iron >= 0, "the chip and the iron are in the inventory: " + c.screen());
        shiftClick(c, iron);
        shiftClick(c, chip);
        c.mouseMove(1, 1);
        c.waitTicks(5);
        c.screenshot("30-satdock-shift-click");
        JsonObject s15 = c.slot(15);
        System.out.println("[X5911Screens] " + c.node() + " sat dock slot 15 " + s15);
        if (!s15.toString().contains("hbm:sat_chip")) bad.add("the shift-clicked chip did not reach slot 15: " + s15);
        for (int i = 0; i < 15; i++) {
            JsonObject s = c.slot(i);
            if (s.has("id") && !s.get("id").isJsonNull()) bad.add("shift-click put " + s.get("id") + " into pad slot " + i);
        }
        if (playerSlot(c, "minecraft:iron_ingot") < 0) bad.add("the shift-clicked iron left the inventory");
        close(c);
    }

    private static void shiftClick(Client c, int index) {
        c.slotClick(index, 0, "QUICK_MOVE");
        c.waitTicks(4);
    }

    private static int playerSlot(Client c, String id) {
        for (JsonElement e : c.screen().getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            if (s.get("player_inventory").getAsBoolean() && s.has("id") && !s.get("id").isJsonNull()
                    && s.get("id").getAsString().equals(id)) return s.get("index").getAsInt();
        }
        return -1;
    }

    private static void close(Client c) {
        for (int i = 0; i < 3 && c.screenClass() != null; i++) {
            c.key("escape");
            c.waitTicks(5);
        }
    }

    private static int diff(int a, int b) {
        return Math.abs((a >> 16 & 255) - (b >> 16 & 255)) + Math.abs((a >> 8 & 255) - (b >> 8 & 255))
                + Math.abs((a & 255) - (b & 255));
    }
}
