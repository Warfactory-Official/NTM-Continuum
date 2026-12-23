import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Runs;
import dev.golem.harness.api.Scenario;

/**
 * Issue 262: with Iris or Oculus installed but no pack on, machines behind the camera must be frustum-culled.
 * Run with {@code up --with shaders --without gemrender} and {@code enableShaders=false} in the run's
 * iris/oculus.properties. Counts the renderer's shouldRender answers from real frames (the gem trace). The machines
 * draw nothing undeclared: a {@code submitUndeclared} machine is never culled.
 */
@Runs(with = {"shaders", "!gemrender"})
public final class Gh262OculusCull implements Scenario {

    private static final int X = 700;
    private static final int Y = 100;
    private static final int Z = 700;
    private static final int L = Y + 1;
    private static final String[][] MACHINES = {
            {"machine_chungus", "" + (X - 24), "" + Z},
            {"machine_turbine_gas", "" + X, "" + Z},
            {"machine_industrial_turbine", "" + (X + 16), "" + Z},
            {"machine_chemical_plant", "" + (X + 4), "" + (Z + 16)}};

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        String forceload = (X - 48) + " " + (Z - 40) + " " + (X + 48) + " " + (Z + 60);
        try {
            c.cmd("forceload add " + forceload);
            Fixtures.platform(c, X, Y, Z + 8, 60);
            JsonArray positions = new JsonArray();
            for (String[] m : MACHINES) {
                int x = Integer.parseInt(m[1]);
                int z = Integer.parseInt(m[2]);
                Fixtures.setBlock(c, x, L, z, "hbm:" + m[0] + "[facing=north]");
                JsonArray p = new JsonArray();
                p.add(x);
                p.add(L);
                p.add(z);
                positions.add(p);
            }
            c.cmd("gamemode spectator");
            c.waitTicks(60);
            JsonObject facing = sample(c, positions, 180);
            JsonObject away = sample(c, positions, 0);
            System.out.println("[gh262] " + c.node() + " shaderPack " + away.get("shaderPack")
                    + " facing " + facing.get("summary") + " away " + away.get("summary"));
            Expect.that(!away.get("shaderPack").getAsBoolean(), "no shader pack in use");
            Expect.that(facing.get("accepted").getAsInt() > 0, "machines in view are drawn");
            // a culled machine is still drawn on one check in 32 to re-measure its box
            Expect.that(away.get("accepted").getAsInt() * 8 < away.get("asked").getAsInt(),
                    "machines behind the camera are culled");
        } finally {
            c.cmd("gamemode creative");
            c.cmd("forceload remove " + forceload);
        }
    }

    private static JsonObject sample(Client c, JsonArray positions, double yaw) {
        c.teleport(X + 0.5, L + 14, Z + 44.5);
        c.look(yaw, 15);
        c.waitTicks(40);
        JsonObject on = new JsonObject();
        on.addProperty("trace", true);
        c.query("gem", on);
        c.waitTicks(40);
        JsonObject req = new JsonObject();
        req.add("positions", positions);
        JsonObject out = c.query("gem", req);
        JsonObject off = new JsonObject();
        off.addProperty("trace", false);
        c.query("gem", off);
        int asked = 0;
        int accepted = 0;
        for (JsonElement e : out.getAsJsonArray("positions")) {
            JsonObject o = e.getAsJsonObject();
            asked += o.get("asked").getAsInt();
            accepted += o.get("accepted").getAsInt();
        }
        JsonObject result = new JsonObject();
        result.addProperty("shaderPack", out.get("shaderPack").getAsBoolean());
        result.addProperty("asked", asked);
        result.addProperty("accepted", accepted);
        result.addProperty("summary", "asked " + asked + " accepted " + accepted);
        return result;
    }
}
