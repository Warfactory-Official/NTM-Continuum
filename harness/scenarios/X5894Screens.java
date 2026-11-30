import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

import java.util.ArrayList;
import java.util.List;

/**
 * The 1.7 X5894 screens in a real client: the satellite tracking radar's mode buttons, the RoR calculation relay's
 * expression saved to the server, the recipe selector's search box focused on open, the FEnSU priority tooltip,
 * shift-click routing into the barrel, mixer and solidifier, and the fluid storage and network item tooltips.
 */
public final class X5894Screens implements Scenario {

    private static final int Y = 100, G = 101;

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        c.markLog();
        Fixtures.platform(c, 0, Y, 0, 30);
        for (int y = G; y <= Y + 12; y++) c.cmd("fill -30 " + y + " -30 30 " + y + " 30 minecraft:air");
        c.cmd("gamemode creative");
        c.cmd("gamerule sendCommandFeedback false");
        c.cmd("kill @e[type=item]");
        List<String> bad = new ArrayList<>();

        trackingRadar(c, bad);
        relay(c, bad);
        recipeSelector(c, bad);
        redd(c, bad);
        shiftClicks(c, bad);
        tooltips(c, bad);

        c.cmd("gamemode creative");
        c.cmd("gamerule sendCommandFeedback true");
        Expect.logCleanSinceMark(c, "(?i)exception.*(tracking|radio|relay|selector|redd|barrel|mixer|solidifier|tooltip)");
        Expect.that(bad.isEmpty(), String.join("; ", bad));
    }

    /** Mode button 0 makes it the primary radar ("No known satellites"), a second click clears it, button 1 makes it secondary. */
    private void trackingRadar(Client c, List<String> bad) {
        int x = 0, z = -10;
        int[] core = place(c, "hbm:machine_tracking_radar", x, z, "TileEntityMachineTrackingRadar");
        if (core == null) {
            bad.add("the tracking radar formed no core");
            return;
        }
        open(c, x, z, "GUITrackingRadar");
        JsonObject s = c.screen();
        int left = s.get("left").getAsInt(), top = s.get("top").getAsInt();
        c.mouseMove(4, 4);
        c.waitTicks(3);
        c.screenshot("00-radar-no-mode");
        if (!nbt(c, core).contains("mode:-1")) bad.add("a new radar has no mode: " + nbt(c, core));

        c.click(left + 16, top + 22);
        c.waitTicks(8);
        if (!nbt(c, core).contains("mode:0")) bad.add("button 0 made no primary radar: " + nbt(c, core));
        if (!nbt(c, core).contains("satCount:0")) bad.add("the list is not empty: " + nbt(c, core));
        c.mouseMove(4, 4);
        c.waitTicks(3);
        c.screenshot("01-radar-primary-empty-list");

        c.click(left + 16, top + 22);
        c.waitTicks(8);
        if (!nbt(c, core).contains("mode:-1")) bad.add("a second click on button 0 kept the mode: " + nbt(c, core));
        c.click(left + 16, top + 31);
        c.waitTicks(8);
        if (!nbt(c, core).contains("mode:1")) bad.add("button 1 made no secondary radar: " + nbt(c, core));
        c.mouseMove(4, 4);
        c.waitTicks(3);
        c.screenshot("02-radar-secondary");
        close(c);
    }

    /** Typed channel and expression reach the tile through Save; the expression's $a$ becomes a variable. */
    private void relay(Client c, List<String> bad) {
        int x = 10, z = -8;
        Fixtures.setBlock(c, x, G, z, "hbm:radio_torch_relay[facing=up]");
        c.waitTicks(5);
        Expect.block(c, x, G, z, "hbm:radio_torch_relay");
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

        c.click(left + 60, top + 26);
        c.waitTicks(2);
        c.type("x5894");
        c.click(left + 100, top + 62);
        c.waitTicks(2);
        c.type("$a$*2+1");
        c.waitTicks(2);
        List<String> values = editValues(c);
        if (!values.contains("x5894") || !values.contains("$a$*2+1")) bad.add("the relay's fields did not take the text: " + values);
        c.mouseMove(left + 218, top + 26);
        c.waitTicks(3);
        c.screenshot("03-relay-typed");
        c.click(left + 218, top + 26);
        c.waitTicks(10);
        String data = nbt(c, new int[] {x, G, z});
        System.out.println("[X5894Screens] " + c.node() + " relay " + data);
        if (!data.contains("c:\"x5894\"")) bad.add("the channel was not saved: " + data);
        if (!data.contains("e:\"$a$*2+1\"")) bad.add("the expression was not saved: " + data);
        if (!data.contains("a:\"\"")) bad.add("the expression's variable a was not registered: " + data);
        close(c);
    }

    /** 1.7 focuses the search field on open: text typed straight away lands in it. */
    private void recipeSelector(Client c, List<String> bad) {
        int x = -10, z = -8;
        int[] core = place(c, "hbm:machine_assembly_machine", x, z, "TileEntityMachineAssemblyMachine");
        if (core == null) {
            bad.add("the assembly machine formed no core");
            return;
        }
        open(c, x, z, "GUIMachineAssemblyMachine");
        JsonObject s = c.screen();
        c.click(s.get("left").getAsInt() + 16, s.get("top").getAsInt() + 134);
        c.waitScreen("GUIScreenRecipeSelector", 5_000L);
        c.waitTicks(3);
        JsonObject box = editBox(c);
        if (box == null || !box.get("focused").getAsBoolean()) bad.add("the search field is not focused on open: " + box);
        c.type("plate");
        c.waitTicks(4);
        box = editBox(c);
        String value = box == null ? "" : box.get("value").getAsString();
        if (!value.equals("plate")) bad.add("typing on open did not reach the search field: \"" + value + "\"");
        c.screenshot("04-selector-search-typed");
        close(c);
    }

    /** The priority button explains itself on hover (1.7 drawScreen); the tooltip is only visible in the shot. */
    private void redd(Client c, List<String> bad) {
        JsonObject keys = new JsonObject();
        JsonArray list = new JsonArray();
        for (String k : new String[] {"battery.priority.normal", "battery.priority.recommended", "battery.priority.normal.desc"}) list.add(k);
        keys.addProperty("mode", "translate");
        keys.add("keys", list);
        JsonObject translated = c.query("hbm_release", keys).getAsJsonObject("translated");
        for (String k : translated.keySet()) {
            if (translated.get(k).getAsString().equals(k)) bad.add("no translation for " + k);
        }

        int x = 20, z = -14;
        int[] core = place(c, "hbm:machine_battery_redd", x, z, "TileEntityBatteryREDD");
        if (core == null) {
            bad.add("the FEnSU formed no core");
            return;
        }
        open(c, x, z, "GUIBatteryREDD");
        JsonObject s = c.screen();
        c.mouseMove(s.get("left").getAsInt() + 160, s.get("top").getAsInt() + 43);
        c.waitTicks(5);
        c.screenshot("05-fensu-priority-tooltip");
        close(c);
    }

    /** Shift-click asks each slot (1.7 ContainerBase): identifiers, containers and upgrades land where they belong. */
    private void shiftClicks(Client c, List<String> bad) {
        c.cmd("clear");
        Fixtures.setBlock(c, -8, G, 8, "hbm:barrel_steel");
        c.waitTicks(5);
        c.cmd("give @s hbm:fluid_identifier_multi 1");
        c.cmd("give @s hbm:canister_empty 1");
        c.waitTicks(3);
        open(c, -8, 8, "GUIBarrel");
        quickMove(c, "hbm:fluid_identifier_multi");
        quickMove(c, "hbm:canister_empty");
        c.waitTicks(5);
        check(c, bad, "barrel", 0, "hbm:fluid_identifier_multi");
        check(c, bad, "barrel", 2, "hbm:canister_empty");
        for (int i : new int[] {1, 3, 5}) if (!slotEmpty(c, i)) bad.add("barrel: shift-click filled output slot " + i);
        c.mouseMove(4, 4);
        c.waitTicks(2);
        c.screenshot("06-barrel-shift-click");
        close(c);

        machineShiftClick(c, bad, "hbm:machine_mixer", 0, 8, "TileEntityMachineMixer", "GUIMixer", 2, 3, "07-mixer-shift-click");
        machineShiftClick(c, bad, "hbm:machine_solidifier", 8, 8, "TileEntityMachineSolidifier", "GUISolidifier", 4, 2, "08-solidifier-shift-click");
    }

    private void machineShiftClick(Client c, List<String> bad, String item, int x, int z, String be, String screen,
                                   int identifierSlot, int upgradeSlot, String shot) {
        int[] core = place(c, item, x, z, be);
        if (core == null) {
            bad.add(item + " formed no core");
            return;
        }
        c.cmd("clear");
        c.cmd("give @s hbm:fluid_identifier_multi 1");
        c.cmd("give @s hbm:upgrade_speed_1 1");
        c.waitTicks(3);
        open(c, x, z, screen);
        quickMove(c, "hbm:fluid_identifier_multi");
        quickMove(c, "hbm:upgrade_speed_1");
        c.waitTicks(5);
        check(c, bad, item, identifierSlot, "hbm:fluid_identifier_multi");
        check(c, bad, item, upgradeSlot, "hbm:upgrade_speed_1");
        c.mouseMove(4, 4);
        c.waitTicks(2);
        c.screenshot(shot);
        close(c);
    }

    /** Fluid storage capacity lines, and the separator and pump descriptions behind Shift. */
    private void tooltips(Client c, List<String> bad) {
        String[] ids = {"hbm:machine_fluidtank", "hbm:machine_bigasstank", "hbm:machine_orbus", "hbm:network_separator",
                "hbm:flow_control_pump"};
        String[] lines = {"Capacity: 256,000mB", "Capacity: 16,000,000mB", "Capacity: 512,000mB", "Hold <LSHIFT>",
                "Hold <LSHIFT>"};
        c.cmd("gamemode survival");
        c.cmd("clear");
        for (String id : ids) c.cmd("give @s " + id + " 1");
        c.waitTicks(10);
        for (int i = 0; i < ids.length; i++) {
            String all = String.join(" / ", tooltip(c, i));
            System.out.println("[X5894Screens] " + c.node() + " " + ids[i] + ": " + all);
            if (!all.contains(lines[i])) bad.add(ids[i] + " tooltip lacks \"" + lines[i] + "\": " + all);
        }
        c.keyDown("lshift");
        c.waitTicks(2);
        String separator = String.join(" / ", tooltip(c, 3));
        String pump = String.join(" / ", tooltip(c, 4));
        c.keyUp("lshift");
        if (!separator.contains("Unidirectional power conductor.")) bad.add("separator Shift lines: " + separator);
        if (!pump.contains("Unidirectional fluid conductor.")) bad.add("pump Shift lines: " + pump);

        c.key("e");
        c.waitTicks(10);
        for (int i = 0; i < ids.length; i++) {
            hover(c, ids[i]);
            c.screenshot(String.format("%02d-tooltip-%s", 10 + i, ids[i].substring(4)));
        }
        hover(c, ids[3]);
        c.keyDown("lshift");
        c.waitTicks(3);
        c.screenshot("15-tooltip-network_separator-shift");
        c.keyUp("lshift");
        c.key("escape");
        c.waitTicks(3);
    }

    private static String[] tooltip(Client c, int slot) {
        JsonObject p = new JsonObject();
        p.addProperty("mode", "tooltip");
        p.addProperty("slot", slot);
        JsonArray lines = c.query("hbm_release", p).getAsJsonArray("lines");
        String[] out = new String[lines.size()];
        for (int i = 0; i < out.length; i++) out[i] = lines.get(i).getAsString();
        return out;
    }

    /** Places a multiblock by hand from the south onto the platform cell and finds its core nearby. */
    private static int[] place(Client c, String item, int x, int z, String beClass) {
        Fixtures.giveOnly(c, item, 1);
        c.teleport(x + 0.5, G, z + 3.5);
        c.waitTicks(4);
        c.lookAt(x + 0.5, Y + 0.98, z + 0.5);
        Fixtures.waitForTarget(c, x, Y, z);
        c.use(2);
        c.waitTicks(10);
        return findCore(c, x, z, beClass);
    }

    private static int[] findCore(Client c, int x, int z, String beClass) {
        for (int dz = 1; dz >= -6; dz--) for (int dx = -3; dx <= 3; dx++) for (int y = G; y <= G + 1; y++) {
            JsonObject b = c.block(x + dx, y, z + dz);
            if (b.get("block").getAsString().equals("minecraft:air")) continue;
            JsonElement be = b.get("block_entity");
            if (be != null && !be.isJsonNull() && be.getAsString().endsWith("." + beClass)) return new int[] {x + dx, y, z + dz};
        }
        return null;
    }

    /** Right-clicks the placed cell empty-handed from three blocks south. */
    private static void open(Client c, int x, int z, String screen) {
        c.teleport(x + 0.5, G, z + 3.5);
        c.waitTicks(3);
        Fixtures.interact(c, x, G, z);
        c.waitScreen(screen, 5_000L);
        c.waitTicks(3);
    }

    /** Escapes until no screen is open, so a screen that returns to its parent is closed too. */
    private static void close(Client c) {
        for (int i = 0; i < 3 && c.screenClass() != null; i++) {
            c.key("escape");
            c.waitTicks(5);
        }
        c.waitScreen("none", 5_000L);
        c.waitTicks(2);
    }

    /** A real menu QUICK_MOVE on the player slot holding the item; the harness cannot hold Shift for a screen before 26.1. */
    private static void quickMove(Client c, String itemId) {
        for (JsonElement e : c.screen().getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            if (s.get("player_inventory").getAsBoolean() && !s.get("empty").getAsBoolean() && s.get("id").getAsString().equals(itemId)) {
                c.slotClick(s.get("index").getAsInt(), 0, "QUICK_MOVE");
                c.waitTicks(3);
                return;
            }
        }
        throw new AssertionError("no player slot holding " + itemId);
    }

    private static void check(Client c, List<String> bad, String machine, int slot, String itemId) {
        JsonObject s = c.slot(slot);
        String held = s == null ? "no such slot" : s.get("empty").getAsBoolean() ? "empty" : s.get("id").getAsString();
        if (!held.equals(itemId)) bad.add(machine + ": " + itemId + " went elsewhere, slot " + slot + " holds " + held);
    }

    private static boolean slotEmpty(Client c, int slot) {
        return c.slot(slot).get("empty").getAsBoolean();
    }

    private static JsonObject editBox(Client c) {
        for (JsonElement e : c.screen().getAsJsonArray("widgets")) {
            JsonObject w = e.getAsJsonObject();
            if (w.has("value")) return w;
        }
        return null;
    }

    private static List<String> editValues(Client c) {
        List<String> out = new ArrayList<>();
        for (JsonElement e : c.screen().getAsJsonArray("widgets")) {
            JsonObject w = e.getAsJsonObject();
            if (w.has("value")) out.add(w.get("value").getAsString());
        }
        return out;
    }

    private static void hover(Client c, String id) {
        for (JsonElement e : c.screen().getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            if (!s.get("empty").getAsBoolean() && s.get("id").getAsString().equals(id)) {
                c.mouseMove(s.get("center_x").getAsDouble(), s.get("center_y").getAsDouble());
                c.waitTicks(5);
                return;
            }
        }
        throw new AssertionError(id + " is not in the inventory screen");
    }

    private static String nbt(Client c, int[] at) {
        JsonObject be = c.blockEntity(at[0], at[1], at[2]);
        return be.has("nbt") && !be.get("nbt").isJsonNull() ? be.get("nbt").getAsString().replaceAll("\\s+", "") : "";
    }
}
