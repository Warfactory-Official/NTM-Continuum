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
 * The 1.7 X5894 weapons in a real client: the three CORRUPTED guns stay invisible and inert until unlocked (ten
 * globs grant one), an unlocked Henry's rebar opens the shaft behind a marked red brick, the anthrax shell poisons
 * what it hits, the modular jetpack takes its parts while worn, and a held flamer. The world is reset before and
 * after: glob pickups are saved on the player and the shaft is carved into the platform.
 */
public final class X5894Weapons implements Scenario {

    private static final int Y = 100, G = 101;
    private static final String[][] CORRUPTED = {
            {"hbm:gun_henry_counter", "hbm:bolt_steel", "14"},
            {"hbm:gun_minigun_hell", "hbm:nugget_lead", "64"},
            {"hbm:gun_missile_launcher_laser", "minecraft:redstone", "20"}};

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        c.resetWorld();
        c.waitInWorld(120_000L);
        c.markLog();
        Fixtures.platform(c, 0, Y, 0, 24);
        for (int y = G; y <= Y + 10; y++) c.cmd("fill -24 " + y + " -24 24 " + y + " 24 minecraft:air");
        c.cmd("kill @e[type=!player]");
        c.cmd("gamemode survival");
        List<String> bad = new ArrayList<>();

        for (String[] gun : CORRUPTED) corrupted(c, bad, gun, false);
        globs(c, bad);
        for (String[] gun : CORRUPTED) corrupted(c, bad, gun, true);
        shaft(c, bad);
        anthrax(c, bad);
        jetpack(c, bad);
        flamer(c);

        c.cmd("gamemode creative");
        c.cmd("kill @e[type=!player]");
        Expect.logCleanSinceMark(c, "(?i)exception.*(gun|bullet|rebar|corrupt|anthrax|jetpack|flamer|pedestal|brick)");
        c.resetWorld();
        Expect.that(bad.isEmpty(), String.join("; ", bad));
    }

    /** Locked: reload and fire use no ammo and the gun draws nothing in hand. Unlocked: both spend ammo. */
    private void corrupted(Client c, List<String> bad, String[] gun, boolean unlocked) {
        String name = gun[0].substring(4) + (unlocked ? "-unlocked" : "-locked");
        int ammo = Integer.parseInt(gun[2]);
        c.cmd("clear");
        c.waitTicks(2);
        c.cmd("give @s " + (unlocked ? unlockedGun(c, gun[0]) : gun[0]) + " 1");
        c.cmd("give @s " + gun[1] + " " + ammo);
        c.hotbar(1);
        c.teleport(0.5, G, -10.5);
        c.look(-90, -10);
        c.waitTicks(40);
        c.screenshot(name + "-in-hand");

        c.key("r");
        // the Henry loads one round at a time, and a trigger pull during that reload cancels it instead of firing
        c.waitTicks(300);
        int loaded = count(c, gun[1]) + Math.max(0, num(selected(c), "magcount0"));
        c.keyDown("mouse.left");
        c.waitTicks(30);
        c.keyUp("mouse.left");
        c.waitTicks(20);
        int left = count(c, gun[1]);
        int after = left + Math.max(0, num(selected(c), "magcount0"));
        System.out.println("[X5894Weapons] " + c.node() + " " + name + " ammo " + ammo + " -> " + left
                + ", rounds before fire " + loaded + ", after " + after);
        if (!unlocked && left != ammo) bad.add(name + " spent " + (ammo - left) + " ammo while locked");
        if (unlocked && after >= loaded) bad.add(name + " fired nothing once unlocked (" + loaded + " -> " + after + ")");
        c.screenshot(name + "-after-fire");
    }

    /** The give argument for a corrupted gun already granted: the persistent gun data's {@code corrupted} flag. */
    private static String unlockedGun(Client c, String id) {
        return c.node().startsWith("1.20") ? id + "{\"hbm:gun_data\":{corrupted:1b}}" : id + "[hbm:gun_data={corrupted:1b}]";
    }

    /** 1.7 ModEventHandler: the tenth glob picked up is consumed and grants one of the three corrupted guns. */
    private void globs(Client c, List<String> bad) {
        c.cmd("clear");
        c.waitTicks(2);
        c.cmd("give @s hbm:item_secret_glob 10");
        c.waitTicks(20);
        JsonArray slots = c.inventory().getAsJsonArray("slots");
        String granted = null;
        for (JsonElement e : slots) {
            String id = e.getAsJsonObject().get("id").getAsString();
            if (id.equals("hbm:item_secret_glob")) bad.add("the globs were not consumed");
            for (String[] gun : CORRUPTED) if (id.equals(gun[0])) granted = id;
        }
        System.out.println("[X5894Weapons] " + c.node() + " ten globs granted " + granted);
        if (granted == null) {
            bad.add("ten globs granted no corrupted gun: " + slots);
            return;
        }
        String data = selectedOf(c, granted);
        if (!data.contains("corrupted:1b")) bad.add("the granted " + granted + " is not unlocked: " + data);
    }

    /** A corrupted round on a shaft brick hit from the south opens a 9x15x9 room four blocks north, twelve down. */
    private void shaft(Client c, List<String> bad) {
        int bx = 0, by = G, bz = 8;
        Fixtures.setBlock(c, bx, by, bz, "hbm:brick_red[shaft=true]");
        c.cmd("clear");
        c.waitTicks(2);
        c.cmd("give @s " + unlockedGun(c, "hbm:gun_henry_counter") + " 1");
        c.cmd("give @s hbm:bolt_steel 14");
        c.hotbar(1);
        // inside block reach, or the crosshair never lands on the brick
        c.teleport(bx + 0.5, G, bz - 2.5);
        c.lookAt(bx + 0.5, by + 0.5, bz - 0.01);
        c.waitTicks(40);
        c.key("r");
        c.waitTicks(300);
        Fixtures.waitForTarget(c, bx, by, bz);
        c.screenshot("shaft-brick-aimed");
        c.keyDown("mouse.left");
        c.waitTicks(3);
        c.keyUp("mouse.left");
        c.waitTicks(40);

        int px = bx, py = by - 11, pz = bz + 4;
        JsonObject pedestal = c.block(px, py, pz);
        System.out.println("[X5894Weapons] " + c.node() + " shaft pedestal " + pedestal.get("state") + " brick "
                + c.block(bx, by, bz).get("block"));
        if (!c.block(bx, by, bz).get("block").getAsString().equals("minecraft:air")) bad.add("the shaft brick is still standing");
        if (!pedestal.get("block").getAsString().equals("hbm:pedestal")) {
            bad.add("no pedestal at the shaft's floor: " + pedestal.get("state"));
        } else if (!nbt(c, px, py, pz).contains("trapped:1b")) {
            bad.add("the shaft pedestal is not trapped: " + nbt(c, px, py, pz));
        }
        // the wall facing the brick is open in its top four rows, so the floor is seen from the platform's edge
        c.teleport(bx + 0.5, G, bz - 0.5);
        c.lookAt(px + 0.5, py + 0.5, pz + 0.5);
        c.waitTicks(30);
        c.screenshot("shaft-room");
    }

    /** Eight pellets that poison (and infect) what they hit; the golem has health to spare for them. */
    private void anthrax(Client c, List<String> bad) {
        int x = -12;
        c.cmd("clear");
        c.waitTicks(2);
        c.cmd("give @s hbm:gun_maresleg 1");
        c.cmd("give @s hbm:ammo_standard_g12_anthrax 6");
        c.hotbar(1);
        c.cmd("summon minecraft:iron_golem " + (x + 0.5) + " " + G + " 5.5 {NoAI:1b,PersistenceRequired:1b}");
        c.teleport(x + 0.5, G, 0.5);
        c.lookAt(x + 0.5, G + 1.3, 5.5);
        c.waitTicks(40);
        c.key("r");
        c.waitTicks(160);
        int loaded = num(selected(c), "magcount0");
        if (loaded <= 0) bad.add("the Mare's Leg loaded no anthrax shells: " + loaded);
        double before = golem(c).get("health").getAsDouble();
        c.keyDown("mouse.left");
        c.waitTicks(2);
        c.keyUp("mouse.left");
        c.waitTicks(10);
        JsonObject golem = golem(c);
        System.out.println("[X5894Weapons] " + c.node() + " anthrax loaded " + loaded + ", golem " + before + " -> "
                + golem.get("health") + " " + golem.get("effects"));
        if (golem.get("health").getAsDouble() >= before) bad.add("the anthrax shell did no damage");
        if (!golem.get("effects").toString().contains("poison")) bad.add("the anthrax shell did not poison: " + golem.get("effects"));
        c.screenshot("anthrax-hit");
        c.cmd("kill @e[type=minecraft:iron_golem]");
    }

    /** Parts used from the hand go into the worn jetpack and are spent (survival: creative keeps the stack). */
    private void jetpack(Client c, List<String> bad) {
        c.cmd("clear");
        c.waitTicks(2);
        c.cmd("item replace entity @s armor.chest with hbm:jetpack_modular");
        c.teleport(6.5, G, -6.5);
        c.waitTicks(5);
        for (String part : new String[] {"tank_kerosene", "thrusters", "stabilizer"}) {
            c.cmd("give @s hbm:jetpack_part_" + part + " 1");
            c.hotbar(1);
            c.look(0, -60);
            c.waitTicks(5);
            c.use(2);
            c.waitTicks(10);
            if (count(c, "hbm:jetpack_part_" + part) != 0) bad.add("the " + part + " part was not spent");
        }
        String data = entityData(c, "");
        for (String part : new String[] {"tank_kerosene", "thrusters", "stabilizer"}) {
            if (!data.contains("jetpack_part_" + part + ":1b")) bad.add("the worn jetpack lacks " + part);
        }
        c.look(0, 10);
        c.key("key.togglePerspective");
        c.waitTicks(20);
        c.screenshot("jetpack-third-person-back");
        c.key("key.togglePerspective");
        c.waitTicks(20);
        c.screenshot("jetpack-third-person-front");
        c.key("key.togglePerspective");
        c.waitTicks(5);
        c.cmd("item replace entity @s armor.chest with minecraft:air");
    }

    private void flamer(Client c) {
        c.cmd("clear");
        c.waitTicks(2);
        c.cmd("give @s hbm:gun_flamer 1");
        c.hotbar(1);
        c.look(0, 10);
        c.waitTicks(40);
        c.screenshot("flamer-first-person");
        c.key("key.togglePerspective");
        c.key("key.togglePerspective");
        c.waitTicks(20);
        c.screenshot("flamer-third-person-front");
        c.key("key.togglePerspective");
        c.waitTicks(5);
    }

    private static int count(Client c, String itemId) {
        int n = 0;
        for (JsonElement e : c.inventory().getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            if (s.get("id").getAsString().equals(itemId)) n += s.get("count").getAsInt();
        }
        return n;
    }

    private static String selected(Client c) {
        return entityData(c, " SelectedItem");
    }

    /** The data of the inventory stack holding {@code itemId}, read after selecting its hotbar slot. */
    private static String selectedOf(Client c, String itemId) {
        for (JsonElement e : c.inventory().getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            int slot = s.get("slot").getAsInt();
            if (s.get("id").getAsString().equals(itemId) && slot < 9) {
                c.hotbar(slot + 1);
                c.waitTicks(3);
                return selected(c);
            }
        }
        return "";
    }

    private static String entityData(Client c, String path) {
        c.markLog();
        c.cmd("data get entity @s" + path);
        c.waitTicks(4);
        List<String> l = c.logSinceMark("entity data");
        return l.isEmpty() ? "" : l.get(0).replaceAll("\\s+", "");
    }

    private static int num(String s, String key) {
        int i = s.indexOf(key + ":");
        if (i < 0) return -1;
        i += key.length() + 1;
        int j = i;
        while (j < s.length() && (Character.isDigit(s.charAt(j)) || s.charAt(j) == '-')) j++;
        return j == i ? -1 : Integer.parseInt(s.substring(i, j));
    }

    private static JsonObject golem(Client c) {
        JsonObject p = new JsonObject();
        p.addProperty("radius", 32);
        p.addProperty("type", "minecraft:iron_golem");
        p.addProperty("server", true);
        JsonObject r = c.query("entities", p);
        JsonObject side = r.has("entities") ? r : r.getAsJsonObject("server");
        JsonArray list = side.getAsJsonArray("entities");
        if (list.size() == 0) {
            JsonObject none = new JsonObject();
            none.addProperty("health", 0);
            none.add("effects", new JsonArray());
            return none;
        }
        return list.get(0).getAsJsonObject();
    }

    private static String nbt(Client c, int x, int y, int z) {
        JsonObject be = c.blockEntity(x, y, z);
        return be.has("nbt") && !be.get("nbt").isJsonNull() ? be.get("nbt").getAsString().replaceAll("\\s+", "") : "";
    }
}
