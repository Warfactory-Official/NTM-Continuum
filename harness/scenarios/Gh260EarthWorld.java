import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Runs;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 260: in Earth Platform's Earth world blocks live outside the chunk sections, at any height. A nuclear
 * charge bound with the detonator must fire and carve its crater there. Needs a client started with
 * {@code up --with earthplatform} (1.21.1 NeoForge).
 */
@Runs(on = "1.21.1-neoforge", with = "earthplatform")
public final class Gh260EarthWorld implements Scenario {

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(180_000L);
        Expect.that(!c.log(4000, "Earth Platform loaded").isEmpty(), "Earth Platform is loaded (--with earthplatform)");
        c.cmd("gamemode creative");
        c.cmd("earth visit everest");
        JsonObject player = null;
        for (int i = 0; i < 120; i++) {
            c.waitTicks(20);
            player = c.query("player", new JsonObject()).getAsJsonObject("player");
            if (player.get("y").getAsDouble() > 1000) break;
        }
        Expect.that(player.get("y").getAsDouble() > 1000, "arrived in the Earth world: " + player);
        c.waitTicks(200);
        int x = (int) Math.floor(player.get("x").getAsDouble());
        int y = (int) Math.floor(player.get("y").getAsDouble()) + 20;
        int z = (int) Math.floor(player.get("z").getAsDouble()) + 30;
        c.cmd("fill " + (x - 6) + " " + (y - 6) + " " + (z - 6) + " " + (x + 6) + " " + y + " " + (z + 6) + " minecraft:stone");
        c.cmd("setblock " + x + " " + (y + 1) + " " + z + " hbm:det_nuke");
        Expect.block(c, x, y, z, "minecraft:stone");
        Expect.block(c, x, y + 1, z, "hbm:det_nuke");

        c.markLog();
        c.cmd("clear");
        c.cmd("give @s hbm:detonator");
        c.hotbar(1);
        c.teleport(x + 0.5, y + 1, z - 2.5);
        c.lookAt(x, y + 1, z);
        c.waitTicks(10);
        c.keyDown("key.sneak");
        c.waitTicks(4);
        c.use();
        c.waitTicks(4);
        c.keyUp("key.sneak");
        c.teleport(x + 0.5, y + 30, z - 60.5);
        c.look(0, -90);
        c.waitTicks(20);
        c.use();
        c.waitTicks(400);
        String chat = String.join(" | ", c.logSinceMark("Detonator"));
        System.out.println("[Gh260] chat " + chat);
        Expect.that(chat.contains("Position set") && !chat.contains("incompatible"), "the detonator binds and fires: " + chat);

        c.teleport(x + 0.5, y + 30, z - 20.5);
        c.waitTicks(40);
        StringBuilder after = new StringBuilder();
        int cleared = 0;
        int[][] cells = {{0, 1, 0}, {0, 0, 0}, {3, 0, 0}, {0, -3, 0}, {-4, -1, 2}, {5, -2, -5}};
        for (int[] d : cells) {
            String block = c.block(x + d[0], y + d[1], z + d[2]).get("block").getAsString();
            after.append(block).append(' ');
            if (block.equals("minecraft:air")) cleared++;
        }
        System.out.println("[Gh260] after " + after);
        c.screenshot("crater");
        Expect.that(cleared == cells.length, "the charge and the stone round it are gone: " + after);
    }
}
