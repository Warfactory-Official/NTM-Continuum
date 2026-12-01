import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 259: R and U on a fluid droplet ({@code hbm:fluid_icon}) in JEI found no recipes. Each lookup holds the
 * droplet and asks JEI for its recipes as the item, the way JEI's ingredient list does.
 */
public final class Gh259DropletLookup implements Scenario {

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(180_000L);
        c.cmd("gamemode creative");
        c.waitTicks(40);
        JsonObject acid = lookup(c, "hbm:sulfuric_acid", "output");
        JsonObject hotoil = lookup(c, "hbm:hotoil", "input");
        JsonObject sodium = lookup(c, "hbm:sodium_hot", "input");
        System.out.println("[Gh259] acid " + acid + " hotoil " + hotoil + " sodium " + sodium);
        Expect.that(acid.getAsJsonObject("counts").has("hbm:chemical_plant"), "R on sulfuric acid finds chemical plant rows: " + acid);
        Expect.that(hotoil.getAsJsonObject("counts").size() > 0, "U on hot crude oil finds its uses: " + hotoil);
        Expect.that(sodium.getAsJsonObject("counts").size() > 0, "U on hot liquid sodium finds its uses: " + sodium);
    }

    private static JsonObject lookup(Client c, String fluid, String focus) throws Exception {
        c.cmd("clear");
        c.cmd(c.node().startsWith("1.20.")
                ? "give @s hbm:fluid_icon{\"hbm:fluid\":\"" + fluid + "\",\"hbm:fluid_amount\":1000}"
                : "give @s hbm:fluid_icon[hbm:fluid=\"" + fluid + "\",hbm:fluid_amount=1000]");
        c.hotbar(1);
        c.waitTicks(5);
        JsonObject p = new JsonObject();
        p.addProperty("focus", focus);
        return c.query("jei", p);
    }
}
