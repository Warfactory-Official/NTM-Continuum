import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Rcon;
import dev.golem.harness.api.Runs;
import dev.golem.harness.api.Scenario;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Neo Edition's every-block fixture ({@code neo_all_pristine}), imported by the node's dedicated server: every
 * multiblock whole in all four facings, and a sample of filled machines opening with the port's stacks in them. The
 * per-position check of the whole grid runs offline against the saved world (see the importer's notes). The server starts
 * with ticks frozen (run_real.py FREEZE=1): a ticking world clears part of the grid. 1.21.1 NeoForge only.
 */
@Runs(on = "1.21.1-neoforge", tags = "import", manual = "needs a dedicated server (README, Multiplayer)")
public class NeoAllBlocks implements Scenario {
    static int prop(Client c, String key) {
        try {
            for (String line : Files.readAllLines(Path.of("versions", c.node(), "runs", "server", "server.properties")))
                if (line.startsWith(key + "=")) return Integer.parseInt(line.substring(key.length() + 1).trim());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        throw new IllegalStateException(key + " missing");
    }

    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        try (Rcon rcon = new Rcon("127.0.0.1", prop(c, "rcon.port"), "rc")) {
            String status = rcon.command("hbm import status neo");
            Expect.that(status.contains("done"), "the server imported the Neo world: " + status);
            rcon.command("op " + c.status().getAsJsonObject("player").get("name").getAsString());
            c.waitTicks(20);
            c.cmd("gamemode creative");
            String[] facings = {"north", "east", "south", "west"};
            for (int f = 0; f < 4; f++) {
                int x = 200 + 32 * f;
                // the client sees only chunks near it
                c.teleport(x + 0.5, -58, 176.5);
                c.waitTicks(60);
                String press = c.block(x, -60, 224).toString();
                Expect.that(press.contains("hbm:machine_press") && press.contains(facings[f]), "the press facing " + facings[f] + ": " + press);
                String pressBe = rcon.command("data get block " + x + " -60 224");
                Expect.that(pressBe.contains("hbm:"), "the press keeps its stacks: " + pressBe);
                Expect.that(c.block(x, -60, 128).toString().contains("hbm:machine_battery_socket"), "the socket facing " + facings[f]);
            }
            c.teleport(0.5, -58, 240.5);
            c.waitTicks(60);
            String n2 = rcon.command("data get block 0 -60 261");
            Expect.that(n2.contains("inventory") && n2.contains("hbm:"), "the N2 mine keeps its charges: " + n2);
            String fstbmb = rcon.command("data get block 0 -60 249");
            Expect.that(fstbmb.contains("timer"), "the balefire bomb keeps its timer: " + fstbmb);
            String radar = rcon.command("data get block 0 -60 219");
            Expect.that(radar.contains("power") && radar.contains("map"), "the radar keeps its power and map: " + radar);
            String mine = rcon.command("data get block 0 -60 231");
            Expect.that(mine.contains("primed"), "a landmine keeps its state: " + mine);

            c.teleport(200.5, -60, 220.5);
            c.waitTicks(10);
            Fixtures.interact(c, 200, -60, 224);
            c.waitTicks(15);
            Expect.that(c.screen().get("open").getAsBoolean(), "the press opens: " + c.screen());
            c.screenshot("neo-all-press");
            c.key("escape");
            c.teleport(0.5, -60, 258.5);
            c.waitTicks(10);
            Fixtures.interact(c, 0, -60, 261);
            c.waitTicks(15);
            Expect.that(c.screen().get("open").getAsBoolean() && c.screen().toString().contains("hbm:"), "the N2 mine opens with its charges: " + c.screen());
            c.screenshot("neo-all-n2");
            c.key("escape");
            c.teleport(248.5, -40, 160.5);
            c.lookAt(248.5, -60, 200.5);
            c.screenshot("neo-all-multiblocks");
        }
    }
}
