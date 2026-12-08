import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Scenario;

import java.util.ArrayList;
import java.util.List;

/** GitHub issue 275: the lens arrays and the boiler carry 1.7's names and lore, so a search for them finds them. */
public final class Gh275LensNames implements Scenario {

    private static final String[] IDS = {"hbm:gadget_explosive8", "hbm:man_explosive8", "hbm:heat_boiler"};
    private static final String[] LINES = {"Array of First-Generation High-Explosive Lenses",
            "Array of High-Explosive Lenses", "Boiler"};
    private static final String[] LORE = {"Assembly of 8 high-explosive lenses", "Assembly of 8 PBX lenses", ""};

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        c.cmd("gamemode survival");
        c.cmd("clear");
        for (String id : IDS) c.cmd("give @s " + id + " 1");
        c.waitTicks(10);
        List<String> bad = new ArrayList<>();
        for (int i = 0; i < IDS.length; i++) {
            List<String> lines = tooltip(c, i);
            System.out.println("[Gh275LensNames] " + c.node() + " " + IDS[i] + ": " + String.join(" / ", lines));
            if (lines.isEmpty() || !lines.get(0).equals(LINES[i])) bad.add(IDS[i] + " is named " + lines);
            if (!String.join(" ", lines).contains(LORE[i])) bad.add(IDS[i] + " lacks 1.7's lore: " + lines);
        }
        c.cmd("clear");
        c.cmd("gamemode creative");
        Expect.that(bad.isEmpty(), String.join("; ", bad));
    }

    private static List<String> tooltip(Client c, int slot) {
        JsonObject p = new JsonObject();
        p.addProperty("mode", "tooltip");
        p.addProperty("slot", slot);
        JsonArray lines = c.query("hbm_release", p).getAsJsonArray("lines");
        List<String> out = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) out.add(lines.get(i).getAsString());
        return out;
    }
}
