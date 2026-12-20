import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 291: with an empty main hand the Large Mining Drill's toggles and the klystron's number field take
 * effect and the menu stays the one that was opened. Fails before the fix with TerraFirmaCraft in the client
 * ({@code ORG_GRADLE_PROJECT_terrafirmacraft.run=true}, 1.21.1 NeoForge); passes without it either way.
 */
public final class Gh291ControlsEmptyHand implements Scenario {

    private static final int Y = 100;

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(180_000L);
        c.cmd("gamemode creative");
        boolean tfc = !c.log(8000, "terrafirmacraft|TerraFirmaCraft|\\btfc\\b").isEmpty();
        System.out.println("[Gh291] TerraFirmaCraft in the log: " + tfc);

        c.cmd("fill -12 " + Y + " -12 24 " + (Y + 12) + " 12 minecraft:air");
        Fixtures.platform(c, 0, Y, 0, 8);
        Fixtures.platform(c, 16, Y, 0, 7);
        c.cmd("setblock 0 " + (Y + 1) + " 0 hbm:machine_excavator");
        c.cmd("setblock 16 " + (Y + 1) + " 0 hbm:fusion_klystron");
        c.waitTicks(10);
        c.cmd("clear");

        JsonObject gui = open(c, 0, "GUIMachineExcavator");
        int menu = gui.get("container_id").getAsInt();
        String[] keys = {"d", "c", "w", "v", "s"};
        StringBuilder states = new StringBuilder();
        int on = 0;
        for (int i = 0; i < keys.length; i++) {
            c.click(gui.get("left").getAsInt() + 16 + i * 24, gui.get("top").getAsInt() + 62);
            c.waitTicks(10);
            boolean set = nbt(c, 0).matches(".*[{,]" + keys[i] + ":1b.*");
            states.append(keys[i]).append('=').append(set).append(' ');
            if (set) on++;
        }
        c.screenshot("drill_toggles");
        int after = c.screen().get("container_id").getAsInt();
        System.out.println("[Gh291] toggles " + states + "menu " + menu + " -> " + after);
        c.key("escape");
        c.waitTicks(10);

        gui = open(c, 16, "GUIFusionKlystron");
        int klystron = gui.get("container_id").getAsInt();
        c.click(gui.get("left").getAsInt() + 100, gui.get("top").getAsInt() + 26);
        c.waitTicks(5);
        c.type("1234");
        c.waitTicks(20);
        String target = nbt(c, 16).replaceAll(".*outputTarget:(\\d+)L.*", "$1");
        c.screenshot("klystron");
        int klystronAfter = c.screen().get("container_id").getAsInt();
        System.out.println("[Gh291] klystron target " + target + " menu " + klystron + " -> " + klystronAfter);
        c.key("escape");

        Expect.that(on == keys.length && after == menu, "all five toggles are on in the menu first opened: " + states + menu + " -> " + after);
        Expect.that(target.contains("1234") && klystronAfter == klystron, "the klystron takes 1234: " + target + ", menu " + klystron + " -> " + klystronAfter);
    }

    private static JsonObject open(Client c, int x, String screen) {
        c.teleport(x + 0.5, Y + 1, -2.5);
        c.waitTicks(5);
        Fixtures.interact(c, x, Y + 1, 0);
        return c.waitScreen(screen, 10_000L);
    }

    private static String nbt(Client c, int x) {
        return c.blockEntity(x, Y + 1, 0).get("nbt").getAsString().replaceAll("\\s", "");
    }
}
