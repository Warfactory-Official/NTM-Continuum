import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The 1.7 X5894 blocks, items and mobs in a real client: the new icons drawn on the audit page (measured, not
 * glanced at), the pedestal and the altar structure, the mass mob, the research reactor that opens nothing, and
 * the structure wands, which a survival player can neither edit nor break while a creative one still edits them.
 */
public final class X5894Content implements Scenario {

    private static final int Y = 100, G = 101;
    private static final String[] ICONS = {"dirt_swamp", "singularity_proto", "singularity_standard", "singularity_bhole",
            "singularity_spark", "bacteria_agar", "bacteria_anthrax_inert", "bacteria_anthrax_dead",
            "bacteria_anthrax_mutated", "briquette_peat", "bobblehead_wolf", "ammo_standard_g12_anthrax"};

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        c.markLog();
        Fixtures.platform(c, 0, Y, 0, 16);
        for (int y = G; y <= Y + 8; y++) c.cmd("fill -16 " + y + " -16 16 " + y + " 16 minecraft:air");
        c.cmd("gamemode creative");
        c.cmd("gamerule sendCommandFeedback false");
        c.cmd("kill @e[type=item]");
        List<String> bad = new ArrayList<>();

        icons(c, bad);
        blocks(c, bad);
        researchReactor(c, bad);
        wands(c, bad);
        altar(c, bad);
        mass(c, bad);

        c.cmd("gamemode creative");
        c.cmd("difficulty peaceful");
        c.cmd("gamerule sendCommandFeedback true");
        Expect.logCleanSinceMark(c, "(?i)exception.*(mass|pedestal|altar|wand|jigsaw|reactor|singularity|bobble|bacteria)"
                + "|NBTStructure\\] no structure|structure gen failed");
        Expect.that(bad.isEmpty(), String.join("; ", bad));
    }

    /** Each icon is drawn on two backdrops; the pixels that agree are the icon. A missing texture shows as magenta. */
    private void icons(Client c, List<String> bad) throws Exception {
        String filter = "^hbm:(" + String.join("|", ICONS) + "|jetpack_part_[a-z_]+|jetpack_modular)(@\\d+)?$";
        try {
            JsonObject page = page(c, false, filter);
            BufferedImage shot = ImageIO.read(c.screenshot("00-icons").toFile());
            page(c, true, filter);
            BufferedImage alt = ImageIO.read(c.screenshot("01-icons-alt").toFile());
            double scale = shot.getWidth() / page.get("gui_width").getAsDouble();
            int px = (int) Math.round(scale);
            Set<String> seen = new HashSet<>();
            for (JsonElement e : page.getAsJsonArray("slots")) {
                JsonObject slot = e.getAsJsonObject();
                String id = slot.get("id").getAsString().substring(4);
                seen.add(id);
                int x0 = (int) Math.round(slot.get("x").getAsInt() * scale), y0 = (int) Math.round(slot.get("y").getAsInt() * scale);
                int opaque = 0, magenta = 0;
                for (int y = 0; y < 16 * px; y++) for (int x = 0; x < 16 * px; x++) {
                    int gx = x0 + x, gy = y0 + y;
                    if (gx >= shot.getWidth() || gy >= shot.getHeight()) continue;
                    int a = shot.getRGB(gx, gy), b = alt.getRGB(gx, gy);
                    if (diff(a, b) > 24) continue;
                    opaque++;
                    if ((a >> 16 & 255) > 200 && (a >> 8 & 255) < 60 && (a & 255) > 200) magenta++;
                }
                System.out.println("[X5894Content] " + c.node() + " " + id + " opaque=" + opaque + " magenta=" + magenta);
                if (opaque < 20 * px * px) bad.add(id + " draws almost nothing (" + opaque + " px)");
                if (magenta > opaque / 4) bad.add(id + " shows the missing texture");
            }
            for (String id : ICONS) if (!seen.contains(id)) bad.add("hbm:" + id + " is not a registered item");
            if (!seen.contains("jetpack_modular")) bad.add("hbm:jetpack_modular is not a registered item");
        } finally {
            JsonObject close = new JsonObject();
            close.addProperty("close", true);
            c.query("hbm_icon_audit", close);
            c.waitTicks(3);
        }
    }

    private static JsonObject page(Client c, boolean alt, String filter) {
        JsonObject params = new JsonObject();
        params.addProperty("page", 0);
        params.addProperty("alt", alt);
        params.addProperty("filter", filter);
        JsonObject reply = c.query("hbm_icon_audit", params);
        c.waitScreen("IconAuditScreen", 10_000L);
        c.waitTicks(4);
        return reply;
    }

    /** Bog dirt, the pedestal (obtainable without red rooms) and the WOLF bobblehead placed by hand. */
    private void blocks(Client c, List<String> bad) {
        Fixtures.setBlock(c, -4, G, 4, "hbm:dirt_swamp");
        Fixtures.setBlock(c, -2, G, 4, "hbm:pedestal");
        JsonObject bobble = Fixtures.placeOnTop(c, "hbm:bobblehead_wolf", 0, Y, 4);
        c.waitTicks(10);
        if (!c.block(-4, G, 4).get("block").getAsString().equals("hbm:dirt_swamp")) bad.add("bog dirt was not placed");
        JsonElement pedestal = c.block(-2, G, 4).get("block_entity");
        if (pedestal == null || pedestal.isJsonNull()) bad.add("the pedestal has no block entity");
        if (!bobble.get("block").getAsString().equals("hbm:bobblehead")) bad.add("the WOLF bobblehead was not placed: " + bobble);
        String data = nbt(c, 0, G, 4);
        System.out.println("[X5894Content] " + c.node() + " bobblehead " + data);
        if (!data.toUpperCase().contains("WOLF")) bad.add("the placed bobblehead is not WOLF: " + data);
        c.cmd("clear");
        c.teleport(-1.5, G + 1, 0.5);
        c.lookAt(-2.0, G + 0.3, 4.5);
        c.waitTicks(20);
        c.screenshot("02-bogdirt-pedestal-wolf");
    }

    /** 1.7 X5894 removed the reactor's screen: a plain click is consumed and opens nothing. */
    private void researchReactor(Client c, List<String> bad) {
        int x = 8, z = 4;
        Fixtures.giveOnly(c, "hbm:machine_reactor_small", 1);
        c.teleport(x + 0.5, G, z + 3.5);
        c.waitTicks(4);
        c.lookAt(x + 0.5, Y + 0.98, z + 0.5);
        Fixtures.waitForTarget(c, x, Y, z);
        c.use(2);
        c.waitTicks(10);
        JsonElement be = c.block(x, G, z).get("block_entity");
        if (be == null || be.isJsonNull() || !be.getAsString().endsWith(".TileEntityReactorResearch")) {
            bad.add("the research reactor formed no core: " + c.block(x, G, z));
            return;
        }
        c.cmd("clear");
        Fixtures.interact(c, x, G, z);
        c.waitTicks(20);
        String screen = c.screenClass();
        if (screen != null) {
            bad.add("the research reactor opened " + screen);
            c.key("escape");
            c.waitTicks(5);
        }
        c.screenshot("03-research-reactor-clicked");
    }

    /** Survival: the jigsaw takes no edits and the wands do not break or drop. Creative: the jigsaw takes the pool. */
    private void wands(Client c, List<String> bad) {
        int x = 0, z = -6;
        Fixtures.setBlock(c, x, G, z, "hbm:wand_jigsaw");
        Fixtures.setBlock(c, x + 3, G, z, "hbm:wand_logic");
        c.waitTicks(5);
        c.cmd("clear");
        c.cmd("gamemode survival");
        c.waitTicks(5);

        c.teleport(x + 0.5, G, z + 2.5);
        c.waitTicks(3);
        Fixtures.interact(c, x, G, z);
        c.waitTicks(10);
        String screen = c.screenClass();
        System.out.println("[X5894Content] " + c.node() + " survival jigsaw click opened " + screen);
        if (screen != null && screen.contains("GUIWandJigsaw")) {
            editPool(c, "survivalpool");
            c.screenshot("04-jigsaw-survival-edit");
            close(c);
        } else if (screen != null) {
            close(c);
        }
        c.waitTicks(10);
        String data = nbt(c, x, G, z);
        if (data.contains("survivalpool")) bad.add("a survival player changed the jigsaw: " + data);

        for (int dx : new int[] {0, 3}) {
            c.teleport(x + dx + 0.5, G, z + 2.5);
            c.waitTicks(3);
            c.hotbar(9);
            c.lookAt(x + dx, G, z);
            c.waitTicks(2);
            c.attack(40);
            c.waitTicks(10);
        }
        if (!c.block(x, G, z).get("block").getAsString().equals("hbm:wand_jigsaw")) bad.add("a survival player broke the jigsaw wand");
        if (!c.block(x + 3, G, z).get("block").getAsString().equals("hbm:wand_logic")) bad.add("a survival player broke the logic wand");
        int drops = count(c, "minecraft:item", 8);
        if (drops > 0) bad.add(drops + " item(s) dropped near the wands");
        c.screenshot("05-wands-after-survival-mining");

        c.cmd("gamemode creative");
        c.waitTicks(5);
        c.teleport(x + 0.5, G, z + 2.5);
        c.waitTicks(3);
        Fixtures.interact(c, x, G, z);
        c.waitScreen("GUIWandJigsaw", 5_000L);
        c.waitTicks(5);
        editPool(c, "creativepool");
        c.screenshot("06-jigsaw-creative-edit");
        close(c);
        c.waitTicks(10);
        data = nbt(c, x, G, z);
        if (!data.contains("pool:\"creativepool\"")) bad.add("a creative player could not set the jigsaw pool: " + data);
    }

    /** The pool field sits at (width / 2 - 100, 60) in GUI coordinates. */
    private static void editPool(Client c, String pool) {
        int w = c.status().get("gui_width").getAsInt();
        c.click(w / 2.0 - 100, 60);
        c.waitTicks(2);
        for (int i = 0; i < 24; i++) c.key("backspace");
        c.type(pool);
        c.waitTicks(3);
    }

    /** The altar is placed with /place structure on the flat ground far off and scored block for block. */
    private void altar(Client c, List<String> bad) {
        int px = 3000;
        c.cmd("forceload add " + px + " 0 " + (px + 63) + " 63");
        c.waitTicks(20);
        c.markLog();
        c.cmd("place structure hbm:altar " + px + " -60 0");
        c.waitTicks(40);
        List<String> failed = c.logSinceMark("Failed to place|Unknown or incomplete|Incorrect argument|not loaded|Invalid");
        if (!failed.isEmpty()) {
            bad.add("/place structure hbm:altar: " + failed);
            return;
        }
        JsonObject start = null;
        long deadline = System.currentTimeMillis() + 120_000L;
        while (System.currentTimeMillis() < deadline) {
            JsonObject p = new JsonObject();
            p.addProperty("x", px);
            p.addProperty("z", 0);
            p.addProperty("rebuild", "altar");
            JsonObject r = c.query("hbm_structure", p);
            if (r.has("starts") && r.getAsJsonArray("starts").size() > 0) {
                start = r.getAsJsonArray("starts").get(0).getAsJsonObject();
                JsonObject piece = start.getAsJsonArray("pieces").get(0).getAsJsonObject();
                if (piece.get("unloaded").getAsInt() == 0 && piece.get("total").getAsInt() > 0
                        && piece.get("matched").getAsInt() >= 0.9 * piece.get("total").getAsInt()) break;
            }
            c.waitTicks(40);
        }
        if (start == null) {
            bad.add("no altar start at " + px + ",0");
            return;
        }
        JsonObject piece = start.getAsJsonArray("pieces").get(0).getAsJsonObject();
        int matched = piece.get("matched").getAsInt(), total = piece.get("total").getAsInt();
        System.out.println("[X5894Content] " + c.node() + " altar " + matched + "/" + total + " " + start.get("box"));
        if (total == 0 || matched < 0.9 * total) bad.add("altar blocks in place " + matched + "/" + total);
        JsonArray box = start.getAsJsonArray("box");
        int minX = box.get(0).getAsInt(), minY = box.get(1).getAsInt(), minZ = box.get(2).getAsInt();
        int maxX = box.get(3).getAsInt(), maxY = box.get(4).getAsInt(), maxZ = box.get(5).getAsInt();
        c.teleport(minX - 6.5, maxY + 6, minZ - 6.5);
        c.lookAt((minX + maxX) / 2.0 + 0.5, (minY + maxY) / 2.0, (minZ + maxZ) / 2.0 + 0.5);
        c.waitTicks(60);
        c.screenshot("07-altar");
        c.cmd("forceload remove " + px + " 0 " + (px + 63) + " 63");
        c.teleport(0.5, G, 0.5);
        c.waitTicks(20);
    }

    /** The mass is a monster, so it needs a difficulty above Peaceful; it is removed again after the shots. */
    private void mass(Client c, List<String> bad) {
        c.cmd("difficulty normal");
        c.cmd("summon hbm:entity_mass 0.5 " + (G + 3) + " 10.5");
        c.teleport(0.5, G + 2, -2.5);
        c.lookAt(0.5, G + 4.5, 10.5);
        c.waitTicks(20);
        int masses = count(c, "hbm:entity_mass", 48);
        System.out.println("[X5894Content] " + c.node() + " masses " + masses);
        if (masses != 1) bad.add("summoned one mass, found " + masses);
        c.screenshot("08-mass");
        c.waitTicks(20);
        c.screenshot("09-mass-later");
        c.cmd("kill @e[type=hbm:entity_mass]");
        c.cmd("difficulty peaceful");
        c.waitTicks(5);
    }

    private static int count(Client c, String type, double radius) {
        JsonObject p = new JsonObject();
        p.addProperty("radius", radius);
        p.addProperty("type", type);
        p.addProperty("server", true);
        JsonObject r = c.query("entities", p);
        JsonObject side = r.has("entities") ? r : r.getAsJsonObject("server");
        int n = 0;
        for (JsonElement e : side.getAsJsonArray("entities")) {
            if (e.getAsJsonObject().get("type").getAsString().equals(type)) n++;
        }
        return n;
    }

    private static void close(Client c) {
        for (int i = 0; i < 3 && c.screenClass() != null; i++) {
            c.key("escape");
            c.waitTicks(5);
        }
        c.waitTicks(2);
    }

    private static int diff(int a, int b) {
        return Math.abs((a >> 16 & 255) - (b >> 16 & 255)) + Math.abs((a >> 8 & 255) - (b >> 8 & 255))
                + Math.abs((a & 255) - (b & 255));
    }

    private static String nbt(Client c, int x, int y, int z) {
        JsonObject be = c.blockEntity(x, y, z);
        return be.has("nbt") && !be.get("nbt").isJsonNull() ? be.get("nbt").getAsString().replaceAll("\\s+", "") : "";
    }
}
