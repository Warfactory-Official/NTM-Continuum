import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 245: a working coker puffed a thin column of pale round smoke. 1.7 {@code TileEntityMachineCoker} spawns a
 * {@code tower} effect every other tick while on: lift 10, base 0.75, max 3, life 200..249, colour 0x404040, 22 blocks
 * above the core. The coker is filled with heavy oil and 100,000 TU, then the cooling-tower puffs above it are counted
 * through {@code hbm_effects} and the plume is shot against the sky.
 */
public final class Gh245CokerSmoke implements Scenario {

    private static final int X = 1900, Y = 100, Z = 1900, G = Y + 1;

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(180_000L);
        if (c.screenClass() != null) { c.key("escape"); c.waitScreen("none", 5000); }
        Fixtures.platform(c, X, Y, Z, 16);
        c.cmd("gamerule sendCommandFeedback false");
        c.cmd("time set 6000");
        c.cmd("weather clear");
        c.cmd("fill " + (X - 8) + " " + G + " " + (Z - 8) + " " + (X + 8) + " " + (G + 30) + " " + (Z + 8) + " minecraft:air");
        String hideGui = c.setOption("hide_gui", "true");
        try {
            c.cmd("setblock " + X + " " + G + " " + Z + " hbm:machine_coker[facing=north]");
            c.waitTicks(8);
            int[] core = find(c);
            String at = core[0] + " " + core[1] + " " + core[2];
            c.cmd("gamemode spectator");
            c.teleport(X + 0.5, G + 14, Z - 21.5);
            c.waitTicks(4);
            c.lookAt(X + 0.5, core[1] + 26, Z + 0.5);
            c.send("clear_chat");
            c.waitTicks(10);
            c.screenshot("gh245-00-idle");

            c.cmd("data merge block " + at + " {t0:16000,heat:100000}");
            int puffs = 0;
            int above = 0;
            for (int i = 1; i <= 6; i++) {
                // one heavy oil batch takes most of the tank, so keep it full and hot
                c.cmd("data merge block " + at + " {t0:16000,heat:100000}");
                c.waitTicks(20);
                c.screenshot("gh245-" + String.format("%02d", i));
                JsonArray towers = c.query("hbm_effects", new JsonObject()).getAsJsonArray("towers");
                int count = 0, high = 0;
                for (JsonElement e : towers) {
                    JsonObject p = e.getAsJsonObject();
                    if (Math.abs(p.get("x").getAsDouble() - (core[0] + 0.5)) > 30 || Math.abs(p.get("z").getAsDouble() - (core[2] + 0.5)) > 30) continue;
                    count++;
                    if (p.get("y").getAsDouble() >= core[1] + 22) high++;
                }
                puffs = Math.max(puffs, count);
                above = Math.max(above, high);
            }
            String nbt = c.blockEntity(core[0], core[1], core[2]).get("nbt").getAsString().replaceAll("\\s", "");
            System.out.println("[Gh245] " + c.node() + " coker at " + at + ", tower puffs " + puffs + " (" + above
                    + " at or above y+22), nbt " + nbt);
            // a puff every other tick while a batch burns, about 20 ticks of each 20 the tank stays full
            Expect.that(puffs >= 10, "the coker plume is 1.7's tower smoke: " + puffs + " puffs");
            Expect.that(above >= 10, "the puffs start 22 blocks above the core: " + above);
        } finally {
            c.cmd("gamemode creative");
            if (hideGui != null) c.setOption("hide_gui", hideGui);
            c.cmd("fill " + (X - 8) + " " + G + " " + (Z - 8) + " " + (X + 8) + " " + (G + 30) + " " + (Z + 8) + " minecraft:air");
        }
    }

    private static int[] find(Client c) {
        for (int dy = 0; dy <= 2; dy++) for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            JsonObject be = c.blockEntity(X + dx, G + dy, Z + dz);
            if (be.has("block_entity") && !be.get("block_entity").isJsonNull()
                    && be.get("block_entity").getAsString().endsWith("TileEntityMachineCoker")) {
                return new int[]{X + dx, G + dy, Z + dz};
            }
        }
        throw new AssertionError("no coker block entity near " + X + " " + G + " " + Z);
    }
}
