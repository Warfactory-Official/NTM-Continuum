import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 247: the fire over a destroyed ZIRNOX cut a rectangle out of the water, clouds and smoke behind it. 1.7
 * {@code TileEntityZirnoxDestroyed} sends an {@code rbmkflame} effect every 50 ticks (maxAge 90) at y + 1.75, and
 * {@code ParticleRBMKFlame} draws it additively with the depth mask off, so nothing behind it can be hidden. The wreck
 * stands before a pool and a column of white smoke under the clouds; look at the shots for a cut-out rectangle. The live
 * flames are counted through {@code hbm_effects}. A burning combination furnace stands beside it: 1.7
 * {@code RenderFurnaceCombination} draws its flame with the same blend and depth mask.
 */
public final class Gh247ZirnoxFire implements Scenario {

    private static final int X = 2000, Y = 100, Z = 2000, G = Y + 1;

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(180_000L);
        if (c.screenClass() != null) { c.key("escape"); c.waitScreen("none", 5000); }
        Fixtures.platform(c, X, Y, Z, 40);
        c.cmd("gamerule sendCommandFeedback false");
        c.cmd("time set 6000");
        c.cmd("weather clear");
        String hideGui = c.setOption("hide_gui", "true");
        try {
            c.cmd("fill " + (X - 30) + " " + Y + " " + (Z + 6) + " " + (X + 30) + " " + Y + " " + (Z + 30) + " minecraft:water");
            c.cmd("setblock " + X + " " + G + " " + Z + " hbm:zirnox_destroyed[facing=north]");
            c.cmd("setblock " + (X - 5) + " " + G + " " + Z + " hbm:machine_furnace_combination[facing=north]");
            c.waitTicks(10);
            int[] furnace = find(c, X - 5, "TileEntityFurnaceCombination");
            c.cmd("data merge block " + furnace[0] + " " + furnace[1] + " " + furnace[2]
                    + " {heat:100000,inventory:{Items:[{Slot:0b,id:\"minecraft:coal\",count:64,Count:64b}]}}");
            c.cmd("gamemode spectator");
            c.teleport(X - 1.5, G + 2, Z - 8.5);
            c.waitTicks(4);
            c.lookAt(X - 1.5, G + 5, Z + 12);
            c.send("clear_chat");
            int flames = 0;
            for (int i = 1; i <= 8; i++) {
                c.cmd("particle minecraft:campfire_signal_smoke " + (X + 1) + " " + (G + 3) + " " + (Z + 8) + " 1.5 2 1.5 0.01 60 force");
                c.waitTicks(15);
                flames = Math.max(flames, c.query("hbm_effects", new JsonObject()).get("flames").getAsInt());
                c.screenshot("gh247-" + String.format("%02d", i));
            }
            System.out.println("[Gh247] " + c.node() + " live rbmk flames, most at once: " + flames);
            Expect.that(flames >= 1, "the burning wreck sends 1.7's rbmkflame effect: " + flames);
        } finally {
            c.cmd("gamemode creative");
            if (hideGui != null) c.setOption("hide_gui", hideGui);
            c.cmd("fill " + (X - 30) + " " + Y + " " + (Z + 6) + " " + (X + 30) + " " + Y + " " + (Z + 30) + " minecraft:stone");
            c.cmd("fill " + (X - 9) + " " + G + " " + (Z - 6) + " " + (X + 6) + " " + (G + 8) + " " + (Z + 6) + " minecraft:air");
        }
    }

    private static int[] find(Client c, int x, String cls) {
        for (int dy = 0; dy <= 2; dy++) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            JsonObject be = c.blockEntity(x + dx, G + dy, Z + dz);
            if (be.has("block_entity") && !be.get("block_entity").isJsonNull()
                    && be.get("block_entity").getAsString().endsWith(cls)) {
                return new int[]{x + dx, G + dy, Z + dz};
            }
        }
        throw new AssertionError("no " + cls + " near " + x + " " + G + " " + Z);
    }
}
