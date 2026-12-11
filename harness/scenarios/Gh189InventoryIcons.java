import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

/**
 * GitHub issue 189: frame rate with the inventory open, empty and then full of the heaviest machine and gun icons
 * (36 slots), one {@code /golem profiler 10} capture each, and prints the mean fps of both. Then the inventory
 * slots are shot with Core's resident meshes on, off and on again: the icons must be the same pixels either way.
 */
public final class Gh189InventoryIcons implements Scenario {

    private static final String[] HEAVY = {
            "gun_m2", "machine_chemical_factory", "machine_combustion_engine", "nuke_tsar", "nuke_gadget",
            "machine_catalytic_reformer", "machine_purex", "machine_turbofan", "machine_assembly_factory",
            "machine_electrolyser", "machine_steam_engine", "turret_chekhov", "machine_condenser_powered",
            "machine_vacuum_distill", "machine_chemical_plant", "machine_mining_laser", "machine_assembly_machine",
            "machine_arc_furnace", "gun_amat", "gun_chemthrower"};

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        if (c.screenClass() != null) { c.key("escape"); c.waitScreen("none", 5000); }
        String maxFps = c.setOption("max_fps", "260");
        String vsync = c.setOption("vsync", "false");
        String inactivity = c.setOption("inactivity_fps", "minimized");
        c.window(false);
        try {
            Fixtures.platform(c, 1900, 100, 1900, 8);
            c.cmd("gamerule sendCommandFeedback false");
            c.cmd("gamemode survival");
            c.cmd("clear @s");
            double empty = measure(c, "gh189-empty");
            for (int slot = 0; slot < 36; slot++) {
                String item = HEAVY[slot % HEAVY.length];
                c.cmd("item replace entity @s " + (slot < 9 ? "hotbar." + slot : "inventory." + (slot - 9)) + " with hbm:" + item);
            }
            double full = measure(c, "gh189-full");
            System.out.println("[Gh189] " + c.node() + " inventory open: empty " + String.format("%.1f", empty)
                    + " fps, 36 heavy icons " + String.format("%.1f", full) + " fps");
            compare(c);
            hands(c);
        } finally {
            if (c.screenClass() != null) c.key("escape");
            c.cmd("clear @s");
            c.cmd("gamemode creative");
            c.cmd("gamerule sendCommandFeedback true");
            if (maxFps != null) c.setOption("max_fps", maxFps);
            if (vsync != null) c.setOption("vsync", vsync);
            if (inactivity != null) c.setOption("inactivity_fps", inactivity);
            c.window(true);
        }
    }

    private static void compare(Client c) throws Exception {
        c.key("e");
        c.waitTicks(40);
        JsonObject status = c.status();
        int cx = status.get("gui_width").getAsInt() / 2, cy = status.get("gui_height").getAsInt() / 2;
        // The 36 slots only: the player preview's held machine animates between any two shots.
        int[] panel = {cx - 88, cy - 3, 176, 86};
        BufferedImage on = ImageIO.read(c.screenshot("gh189-panel-on", panel).toFile());
        BufferedImage onAgain = ImageIO.read(c.screenshot("gh189-panel-on2", panel).toFile());
        JsonObject off = new JsonObject();
        off.addProperty("mode", "off");
        c.query("golem_static_meshes", off);
        c.waitTicks(5);
        BufferedImage immediate = ImageIO.read(c.screenshot("gh189-panel-off", panel).toFile());
        JsonObject back = new JsonObject();
        back.addProperty("mode", "on");
        JsonObject meshes = c.query("golem_static_meshes", back);
        int noise = differing(on, onAgain), resident = differing(on, immediate);
        System.out.println("[Gh189] " + c.node() + " panel pixels differing: on/on " + noise + ", on/off " + resident
                + " (resident draws " + meshes.get("draws").getAsLong() + ", fallbacks " + meshes.get("fallbacks").getAsLong() + ")");
        Expect.that(resident == 0, "resident icons draw the immediate path's pixels: " + resident
                + " pixels differ, " + noise + " between two shots of the same path");
        c.key("escape");
        c.waitTicks(10);
    }

    /**
     * The held gun (slot 0) and machine (slot 1), resident against immediate: in first person the pixels must match;
     * in third person vanilla's idle arm bob moves between shots, so it is reported for inspection only.
     */
    private static void hands(Client c) throws Exception {
        int presses = 0;
        try {
            c.look(0, 20);
            for (int slot = 0; slot < 2; slot++) {
                c.hotbar(slot + 1);
                for (String view : new String[]{"first", "third"}) {
                    if (view.equals("third")) {
                        c.key("f5");
                        presses++;
                    }
                    // the HUD stays: hiding it hides the hand; the held item's name fades within 60 ticks
                    c.waitTicks(60);
                    String name = "gh189-hand-" + slot + "-" + view;
                    BufferedImage on = ImageIO.read(c.screenshot(name + "-on").toFile());
                    staticMeshes(c, "off");
                    BufferedImage immediate = ImageIO.read(c.screenshot(name + "-off").toFile());
                    staticMeshes(c, "on");
                    BufferedImage onAgain = ImageIO.read(c.screenshot(name + "-on2").toFile());
                    int noise = differing(on, onAgain), resident = steadyButDifferent(on, onAgain, immediate);
                    System.out.println("[Gh189] " + c.node() + " " + name + ": on/on " + noise
                            + ", steady pixels the immediate path changes " + resident);
                    if (view.equals("first")) {
                        Expect.that(resident == 0, name + ": " + resident + " pixels steady in both resident shots"
                                + " differ in the immediate one");
                    }
                }
                while (presses % 3 != 0) {
                    c.key("f5");
                    presses++;
                }
            }
        } finally {
            while (presses % 3 != 0) {
                c.key("f5");
                presses++;
            }
            staticMeshes(c, "on");
        }
    }

    private static void staticMeshes(Client c, String mode) {
        JsonObject params = new JsonObject();
        params.addProperty("mode", mode);
        c.query("golem_static_meshes", params);
    }

    // Pixels in the lower right, where the hand is, equal in both resident shots (not animating) that the immediate
    // shot draws differently. The sky above can hold a drifting particle.
    private static int steadyButDifferent(BufferedImage on, BufferedImage onAgain, BufferedImage immediate) {
        int count = 0;
        for (int y = on.getHeight() / 3; y < on.getHeight(); y++) {
            for (int x = on.getWidth() / 3; x < on.getWidth(); x++) {
                int rgb = on.getRGB(x, y);
                if (rgb == onAgain.getRGB(x, y) && rgb != immediate.getRGB(x, y)) count++;
            }
        }
        return count;
    }

    private static int differing(BufferedImage a, BufferedImage b) {
        int count = 0;
        for (int y = 0; y < Math.min(a.getHeight(), b.getHeight()); y++) {
            for (int x = 0; x < Math.min(a.getWidth(), b.getWidth()); x++) {
                if (a.getRGB(x, y) != b.getRGB(x, y)) count++;
            }
        }
        return count;
    }

    private static double measure(Client c, String name) throws Exception {
        c.key("e");
        c.waitTicks(40);
        c.screenshot(name);
        c.cmd("golem profiler 10");
        double sum = 0;
        int n = 0;
        for (int i = 0; i < 10; i++) {
            c.waitTicks(20);
            JsonObject s = c.status();
            sum += s.get("fps").getAsDouble();
            n++;
        }
        c.waitTicks(60);
        c.key("escape");
        c.waitTicks(10);
        return sum / n;
    }
}
