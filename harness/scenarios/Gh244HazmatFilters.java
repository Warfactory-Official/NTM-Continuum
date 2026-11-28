import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

import java.util.ArrayList;
import java.util.List;

/**
 * GitHub issue 244: the hazmat helmet and the red and grey hoods are 1.7 {@code ArmorHazmatMask}s, so a filter is
 * screwed in by right-clicking it while one is worn, and a worn mask without a filter shows 1.7's red "Your mask has no
 * filter!" ({@code ModEventHandlerClient}, {@code ArmorUtil.isWearingEmptyMask}). Each helmet is worn, the message
 * checked, a filter right-clicked in by hand, and the message must stop. An iron helmet is the control.
 */
public final class Gh244HazmatFilters implements Scenario {

    private static final int X = 2100, Y = 100, Z = 2100;
    private static final String WARNING = "Your mask has no filter!";
    private static final String[] MASKS = {"hbm:hazmat_helmet", "hbm:hazmat_helmet_red", "hbm:hazmat_helmet_grey",
            "hbm:hazmat_paa_helmet", "hbm:gas_mask"};

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(180_000L);
        if (c.screenClass() != null) { c.key("escape"); c.waitScreen("none", 5000); }
        Fixtures.platform(c, X, Y, Z, 6);
        c.cmd("gamerule sendCommandFeedback false");
        c.cmd("gamemode survival");
        c.setOption("hide_gui", "false");
        c.setOption("camera", "first_person");
        c.look(0, -30);
        List<String> failures = new ArrayList<>();
        try {
            c.cmd("item replace entity @s armor.head with minecraft:iron_helmet");
            c.waitTicks(30);
            if (warned(c)) failures.add("an iron helmet shows the no-filter warning");

            for (String mask : MASKS) {
                String name = mask.substring(4);
                c.cmd("item replace entity @s armor.head with minecraft:air");
                c.waitTicks(30);
                Fixtures.giveOnly(c, "hbm:gas_mask_filter", 1);
                c.cmd("item replace entity @s armor.head with " + mask);
                c.waitTicks(10);
                boolean before = warned(c);
                c.screenshot("gh244-" + name + "-empty");
                c.use(2);
                c.waitTicks(10);
                boolean used = c.player().getAsJsonObject("main_hand").get("empty").getAsBoolean();
                c.waitTicks(40);
                boolean after = warned(c);
                c.screenshot("gh244-" + name + "-filtered");
                System.out.println("[Gh244] " + c.node() + " " + mask + ": warned " + before + ", filter taken " + used
                        + ", warned after " + after);
                if (!before) failures.add(mask + " without a filter shows no warning");
                if (!used) failures.add(mask + " did not take the filter");
                if (after) failures.add(mask + " still warns with a filter in");
            }
        } finally {
            c.cmd("item replace entity @s armor.head with minecraft:air");
            c.cmd("clear");
            c.cmd("gamemode creative");
        }
        Expect.that(failures.isEmpty(), "hazmat filters: " + failures);
    }

    private static boolean warned(Client c) {
        JsonArray lines = c.query("hbm_info", new JsonObject()).getAsJsonArray("messages");
        for (int i = 0; i < lines.size(); i++) if (lines.get(i).getAsString().contains(WARNING)) return true;
        return false;
    }
}
