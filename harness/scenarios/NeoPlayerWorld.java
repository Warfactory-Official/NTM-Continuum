import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Rcon;
import dev.golem.harness.api.Runs;
import dev.golem.harness.api.Scenario;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Neo Edition's player fixture ({@code neo_player_pristine}), imported by the node's dedicated server, joined as the
 * fixture's own player (harness up --server ... --username NeoFixturePlayer): the inventory, ender chest, armor and
 * off hand hold Continuum's stacks, the port's attachments are Continuum's living props, the effects are Continuum's.
 * 1.21.1 NeoForge only.
 */
@Runs(on = "1.21.1-neoforge", tags = "import", manual = "needs a dedicated server (README, Multiplayer)")
public class NeoPlayerWorld implements Scenario {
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
            String name = c.status().getAsJsonObject("player").get("name").getAsString();
            Expect.that("NeoFixturePlayer".equals(name), "joined as the fixture's player: " + name);
            String inventory = c.inventory().toString();
            System.out.println(inventory);
            Expect.that(inventory.contains("hbm:") && !inventory.contains("hbmsntm"), "the inventory holds Continuum's stacks: " + inventory);
            String player = c.player().toString();
            Expect.that(player.contains("hbm:") && player.contains("off_hand"), "armor and off hand are Continuum's: " + player);
            Expect.that(player.contains("mutation") || player.contains("stability") || player.contains("lead"), "the port's effects are Continuum's: " + player);
            String props = rcon.command("data get entity " + name + " neoforge:attachments.\"hbm:living_props\"");
            System.out.println(props);
            Expect.that(props.contains("rads:") && props.contains("maxShield: 50.0f") && props.contains("reputation: 7"),
                    "the living and player attachments are Continuum's living props: " + props);
            String ender = rcon.command("data get entity " + name + " EnderItems");
            Expect.that(ender.contains("hbm:") && !ender.contains("hbmsntm"), "the ender chest holds Continuum's stacks: " + ender);
            c.key("e");
            c.waitTicks(10);
            c.screenshot("neo-player-inventory");
            c.key("escape");
        }
    }
}
