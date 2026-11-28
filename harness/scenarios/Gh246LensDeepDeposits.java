import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 246: the neutrino lens marks bedrock oil and australium below y 0. 1.7 marks a seen bedrock oil block
 * one time in 300 and australium one time in 1000, so each gets a wide floor layer here, under a wearer whose sweep
 * covers 64 layers from the world floor.
 */
public final class Gh246LensDeepDeposits implements Scenario {

    private static final int X = 2300, Z = 2300, COVER = -61, R = 15;

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        Fixtures.platform(c, X, COVER, Z, R);
        c.cmd("time set 6000");
        Fixtures.fill(c, X - R, COVER - 1, Z - R, X + R, COVER - 1, Z + R, "hbm:ore_australium");
        Fixtures.fill(c, X - R, COVER - 2, Z - R, X + R, COVER - 2, Z + R, "hbm:ore_bedrock_oil");
        c.teleport(X + 0.5, COVER + 1, Z + 0.5);
        JsonObject applied = c.query("hbm_gapsc", lens());
        Expect.that(applied.get("lens_applied").getAsBoolean(), "lens applied to the helmet: " + applied);
        boolean oil = false, australium = false;
        String labels = "";
        // 64 layers a sweep: about 3 bedrock oil and 1 australium marks per pass over 961 blocks each
        for (int t = 0; t < 200 && !(oil && australium); t++) {
            c.waitTicks(5);
            labels = c.query("hbm_gapsc", new JsonObject()).getAsJsonArray("marker_labels").toString();
            oil |= labels.contains("Bedrock Oil");
            australium |= labels.contains("Australium");
        }
        c.lookAt(X + 3.5, COVER - 1.5, Z + 3.5);
        c.waitTicks(5);
        c.screenshot("deep-markers");
        System.out.println("[Gh246] bedrock oil " + oil + ", australium " + australium);
        c.cmd("item replace entity @s armor.head with minecraft:air");
        Fixtures.fill(c, X - R, COVER - 2, Z - R, X + R, COVER - 1, Z + R, "minecraft:dirt");
        Expect.that(oil && australium, "lens marked bedrock oil and australium below y 0: " + labels);
    }

    private static JsonObject lens() {
        JsonObject p = new JsonObject();
        p.add("lens", new JsonPrimitive(4816));
        return p;
    }
}
