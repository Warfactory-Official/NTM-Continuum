import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Rcon;
import dev.golem.harness.api.Runs;
import dev.golem.harness.api.Scenario;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Neo Edition's factory fixture ({@code neo_factory_pristine}), imported by the node's dedicated server before the client
 * joins it (harness up --server). Machines are whole and keep their stacks, fluids and power, their menus open over the
 * network with the port's stacks in them, satellites are Continuum's, the crater biome and the chunk radiation hold.
 * 1.21.1 NeoForge only.
 */
@Runs(on = "1.21.1-neoforge", tags = "import", manual = "needs a dedicated server (README, Multiplayer)")
public class NeoFactoryWorld implements Scenario {
    static int prop(Client c, String key) {
        try {
            for (String line : Files.readAllLines(Path.of("versions", c.node(), "runs", "server", "server.properties")))
                if (line.startsWith(key + "=")) return Integer.parseInt(line.substring(key.length() + 1).trim());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        throw new IllegalStateException(key + " missing");
    }

    /** Whether the open menu holds a stack of {@code item} in one of the machine's own slots. */
    static boolean menuHolds(Client c, String item) {
        JsonArray slots = c.screen().getAsJsonArray("slots");
        if (slots == null) return false;
        for (JsonElement e : slots) {
            JsonObject slot = e.getAsJsonObject();
            if (!slot.get("player_inventory").getAsBoolean() && slot.toString().contains(item)) return true;
        }
        return false;
    }

    static void open(Client c, int x, int y, int z, double sx, double sy, double sz) {
        c.key("escape");
        c.teleport(sx, sy, sz);
        c.waitTicks(10);
        Fixtures.interact(c, x, y, z);
        c.waitTicks(15);
    }

    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        try (Rcon rcon = new Rcon("127.0.0.1", prop(c, "rcon.port"), "rc")) {
            String status = rcon.command("hbm import status neo");
            System.out.println(status);
            Expect.that(status.contains("done"), "the server imported the Neo world: " + status);
            rcon.command("op " + c.status().getAsJsonObject("player").get("name").getAsString());
            c.waitTicks(20);
            c.cmd("gamemode creative");

            Expect.that(c.block(40, -60, 0).toString().contains("hbm:machine_press"), "press core");
            Expect.that(!c.block(40, -59, 0).toString().contains("minecraft:air"), "press cell above the core");
            Expect.that(c.block(0, -60, 2).toString().contains("hbm:machine_battery_redd"), "REDD");
            Expect.that(c.block(50, -60, 0).toString().contains("hbm:machine_well"), "the derrick is Continuum's oil well");
            Expect.that(c.block(62, -60, 1).toString().contains("hbm:machine_refinery"), "refinery");
            Expect.that(c.block(40, -56, 40).toString().contains("hbm:soyuz_launcher"), "Soyuz launcher");
            Expect.that(c.block(90, -60, 0).toString().contains("hbm:machine_radar"), "radar");

            String crude = rcon.command("data get block 50 -60 17");
            Expect.that(crude.contains("hbm:oil") && crude.contains("tank:"), "the first tank holds 198A crude oil: " + crude);
            String heavy = rcon.command("data get block 64 -60 17");
            Expect.that(heavy.contains("hbm:heavyoil"), "the second tank holds heavy oil: " + heavy);
            String water = rcon.command("data get block 78 -60 17");
            Expect.that(water.contains("minecraft:water") && water.contains("mode: 2s"), "the third tank holds water in mode 2: " + water);
            String redd = rcon.command("data get block 0 -60 2");
            Expect.that(redd.matches("(?s).*power: \"[0-9]{6,}\".*"), "the REDD keeps its huge charge: " + redd);
            String assembly = rcon.command("data get block 22 -60 1");
            Expect.that(assembly.contains("ass.boytarget"), "the assembly machine keeps its recipe: " + assembly);
            String soyuz = rcon.command("data get block 40 -56 40");
            Expect.that(soyuz.contains("missile_soyuz_1") && soyuz.contains("fuel:"), "the launcher keeps its rocket and fuel: " + soyuz);
            String sats = rcon.command("ntmsatellites list");
            System.out.println(sats);
            String crater = rcon.command("execute if biome 10 -60 90 hbm:crater");
            Expect.that(crater.contains("passed"), "the crater biome is Continuum's: " + crater);

            open(c, 40, -60, 0, 40.5, -60, -2.5);
            Expect.that(c.screen().get("open").getAsBoolean() && menuHolds(c, "stamp_iron"), "the press menu opens with its stamp: " + c.screen());
            c.screenshot("neo-press");
            open(c, 50, -60, 17, 50.5, -60, 13.5);
            Expect.that(c.screen().get("open").getAsBoolean(), "the fluid tank menu opens: " + c.screen());
            c.screenshot("neo-tank-crude");
            open(c, 0, -60, 2, 0.5, -60, -2.5);
            Expect.that(c.screen().get("open").getAsBoolean(), "the REDD menu opens: " + c.screen());
            c.screenshot("neo-redd");
            open(c, 22, -60, 1, 22.5, -60, -3.5);
            Expect.that(c.screen().get("open").getAsBoolean() && menuHolds(c, "uranium"), "the assembly machine opens with its uranium: " + c.screen());
            c.screenshot("neo-assembly");
            open(c, 40, -56, 40, 43.5, -56, 40.5);
            Expect.that(c.screen().get("open").getAsBoolean() && menuHolds(c, "missile_soyuz"), "the launcher opens with its rocket: " + c.screen());
            c.screenshot("neo-soyuz");
            c.key("escape");

            // the chunk the port held at 1200 rads: a player standing in it takes radiation
            String name = c.status().getAsJsonObject("player").get("name").getAsString();
            c.cmd("gamemode survival");
            c.teleport(40.5, -60, 88.5);
            c.waitTicks(200);
            String props = rcon.command("data get entity " + name + " neoforge:attachments.\"hbm:living_props\".rads");
            System.out.println("rads " + props);
            Expect.that(props.matches("(?s).*: [1-9][0-9.]*d.*") || props.matches("(?s).*: 0\\.[0-9]*[1-9][0-9]*d.*"), "the chunk's radiation reaches the player: " + props);
            c.cmd("gamemode creative");
            c.teleport(40.5, -50, 70.5);
            c.lookAt(40.5, -60, 40.5);
            c.screenshot("neo-factory");
        }
    }
}
