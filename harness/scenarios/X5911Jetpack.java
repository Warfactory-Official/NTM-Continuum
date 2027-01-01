import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The 1.7 X5911 modular jetpack in a real client: worn by right-click, parts installed by right-clicking them while it
 * is worn (a second flight part sends the first back), the mode key steps through the modes the parts allow, the LMG
 * wings fire while gliding, and a sneak right-click with the jetpack in hand gives every part back. The jetpack's
 * saved data is read through {@code /data get}, so the checks see the server's stack.
 */
public final class X5911Jetpack implements Scenario {

    private static final int Y = 100, G = 101;
    private static final Pattern PART = Pattern.compile("jetpack_part_([a-z_]+):\\s*1b");
    private static final Pattern MODE = Pattern.compile("jetpack_mode:\\s*\"([A-Z_]+)\"");
    private static final String[] PARTS = {"tank_kerosene", "thrusters", "stabilizer", "wings_lmg"};

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        if (c.screenClass() != null) c.key("escape");
        c.markLog();
        Fixtures.platform(c, 0, Y, 0, 12);
        List<String> bad = new ArrayList<>();
        try {
            c.cmd("gamemode survival");
            c.cmd("effect give @s minecraft:resistance 600 4 true");
            c.cmd("clear");
            c.cmd("give @s hbm:jetpack_modular 1");
            for (String part : PARTS) c.cmd("give @s hbm:jetpack_part_" + part + " 1");
            c.waitTicks(5);

            use(c, "hbm:jetpack_modular");
            String chest = chestId(c);
            System.out.println("[X5911Jetpack] " + c.node() + " chest after use: " + chest);
            if (!"hbm:jetpack_modular".equals(chest)) bad.add("right-click did not put the jetpack on: chest=" + chest);

            for (String part : PARTS) {
                use(c, "hbm:jetpack_part_" + part);
                String data = chestData(c);
                System.out.println("[X5911Jetpack] " + c.node() + " after " + part + ": " + parts(data) + " mode=" + mode(data));
                if (!parts(data).contains(part)) bad.add(part + " was not installed: " + parts(data));
                if (count(c, "hbm:jetpack_part_" + part) != 0) bad.add(part + " was not used up");
            }
            String data = chestData(c);
            if (parts(data).contains("stabilizer")) bad.add("the wings did not replace the stabilizer: " + parts(data));
            if (count(c, "hbm:jetpack_part_stabilizer") != 1) bad.add("the replaced stabilizer did not come back to the inventory");

            c.cmd("gamemode creative");
            c.waitTicks(3);
            List<String> modes = new ArrayList<>();
            modes.add(mode(chestData(c)));
            for (int i = 0; i < 4; i++) {
                c.key("key.hbm.cycleJetpack", 2);
                c.waitTicks(6);
                modes.add(mode(chestData(c)));
            }
            System.out.println("[X5911Jetpack] " + c.node() + " modes " + modes);
            List<String> expected = List.of("TILT_CONTROLS", "TILT_HOVER", "POWERED_GLIDER", "GLIDE", "TILT_CONTROLS");
            if (!modes.equals(expected)) bad.add("the mode key stepped " + modes + ", expected " + expected);

            c.key("key.hbm.cycleJetpack", 2);
            c.waitTicks(4);
            c.key("key.hbm.cycleJetpack", 2);
            c.waitTicks(4);
            c.key("key.hbm.cycleJetpack", 2);
            c.waitTicks(6);
            if (!"GLIDE".equals(mode(chestData(c)))) bad.add("could not select GLIDE: " + mode(chestData(c)));

            hud(c);
            fire(c, bad);
            remove(c, bad);
        } finally {
            c.releaseAll();
            c.cmd("gamemode creative");
            c.cmd("effect clear @s");
            c.cmd("clear");
            c.cmd("item replace entity @s armor.chest with minecraft:air");
            c.teleport(0.5, G, 0.5);
        }
        Expect.logCleanSinceMark(c, "(?i)exception.*(jetpack|bullet|hud|magazine)|/(ERROR|FATAL)[]].*hbm");
        Expect.that(bad.isEmpty(), String.join("; ", bad));
    }

    /** The jetpack HUD on the ground, mirrored to the bottom right at 1.7's default scale. */
    private void hud(Client c) {
        c.teleport(0.5, G, 0.5);
        c.look(0, 10);
        c.hotbar(9);
        c.waitTicks(20);
        c.screenshot("10-hud-ground");
    }

    /** Gliding from 40 blocks up with 5.56 rounds in the inventory: the left button fires the wing guns. */
    private void fire(Client c, List<String> bad) {
        c.cmd("give @s hbm:ammo_standard_r556_sp 64");
        c.waitTicks(4);
        int before = count(c, "hbm:ammo_standard_r556_sp");
        c.cmd("gamemode survival");
        c.cmd("gamemode creative");
        c.teleport(0.5, G + 40, 0.5);
        c.look(0, -5);
        c.waitTicks(10);
        c.screenshot("20-glide-first-person");
        c.attack(30);
        c.waitTicks(4);
        int after = count(c, "hbm:ammo_standard_r556_sp");
        System.out.println("[X5911Jetpack] " + c.node() + " 5.56 rounds " + before + " -> " + after);
        if (after >= before) bad.add("the LMG wings fired nothing while gliding (" + before + " -> " + after + " rounds)");
        c.screenshot("21-glide-after-firing");

        c.key("key.togglePerspective");
        c.waitTicks(8);
        c.screenshot("22-glide-third-person");
        c.key("key.togglePerspective");
        c.key("key.togglePerspective");
        c.waitTicks(4);
        c.teleport(0.5, G, 0.5);
        c.waitTicks(10);
    }

    /** Sneak right-click with the jetpack in hand returns all three installed parts and leaves the jetpack bare. */
    private void remove(Client c, List<String> bad) {
        if (!sneakWorks(c)) return;
        c.cmd("gamemode survival");
        c.cmd("clear @s hbm:jetpack_part_stabilizer");
        c.cmd("item replace entity @s hotbar.4 from entity @s armor.chest");
        c.cmd("item replace entity @s armor.chest with minecraft:air");
        c.hotbar(5);
        for (int i = 0; i < 40 && !c.player().getAsJsonObject("main_hand").toString().contains("jetpack_modular"); i++) {
            c.waitTicks(1);
        }
        c.look(0, -30);
        c.keyDown("key.sneak");
        c.waitTicks(5);
        c.use(2);
        c.waitTicks(6);
        c.keyUp("key.sneak");
        c.waitTicks(4);
        String left = handData(c);
        System.out.println("[X5911Jetpack] " + c.node() + " after sneak-use: " + parts(left));
        if (!parts(left).isEmpty()) bad.add("parts stayed in the jetpack after sneak right-click: " + parts(left));
        for (String part : new String[] {"tank_kerosene", "thrusters", "wings_lmg"}) {
            if (count(c, "hbm:jetpack_part_" + part) != 1) bad.add(part + " did not come back on sneak right-click");
        }
        c.screenshot("30-parts-removed");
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

    private static void use(Client c, String id) {
        int slot = -1;
        for (JsonElement e : c.inventory().getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            if (s.get("id").getAsString().equals(id) && s.get("slot").getAsInt() < 9) slot = s.get("slot").getAsInt();
        }
        Expect.that(slot >= 0, id + " is not in the hotbar: " + c.inventory());
        c.hotbar(slot + 1);
        c.look(0, -30);
        c.waitTicks(3);
        c.use(2);
        c.waitTicks(6);
    }

    private static String chestId(Client c) {
        for (JsonElement e : c.inventory().getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            if (s.get("slot").getAsInt() == 38) return s.get("id").getAsString();
        }
        return "";
    }

    private static int count(Client c, String id) {
        int n = 0;
        for (JsonElement e : c.inventory().getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            if (s.get("id").getAsString().equals(id) && s.get("slot").getAsInt() < 36) n += s.get("count").getAsInt();
        }
        return n;
    }

    private static String chestData(Client c) {
        return entityData(c, c.node().startsWith("26.") || c.node().startsWith("1.21.11") ? "equipment.chest" : "Inventory[{Slot:102b}]");
    }

    private static String handData(Client c) {
        return entityData(c, "Inventory[{Slot:4b}]");
    }

    private static final AtomicInteger READS = new AtomicInteger();

    /** {@code /data get entity @s <path>}, read back from the chat line the client logs after a marker line. */
    private static String entityData(Client c, String path) {
        String marker = "x5911-read-" + Long.toHexString(System.nanoTime()) + "-" + READS.incrementAndGet() + ".";
        c.cmd("say " + marker);
        c.cmd("data get entity @s " + path);
        for (int i = 0; i < 40; i++) {
            c.waitTicks(1);
            List<String> lines = c.log(400, marker + "|has the following entity data|Found no elements");
            boolean seen = false;
            for (String line : lines) {
                if (line.contains(marker)) seen = true;
                else if (seen) return line;
            }
        }
        return "";
    }

    private static List<String> parts(String data) {
        List<String> found = new ArrayList<>();
        Matcher m = PART.matcher(data);
        while (m.find()) found.add(m.group(1));
        return found;
    }

    private static String mode(String data) {
        Matcher m = MODE.matcher(data);
        return m.find() ? m.group(1) : "TILT_CONTROLS";
    }
}
