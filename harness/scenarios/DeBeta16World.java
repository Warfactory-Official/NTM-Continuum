import com.google.gson.JsonObject;
import dev.golem.harness.api.*;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

/**
 * A superflat world DE beta.16's own server wrote, copied in as {@code de_beta16} from {@code DE_WORLD_16}: lone cores of
 * the Lambda pad (0, -60, 0), tracking radar (20), flow pump (40) and separator (50), relays (60, 61), a baited pedestal
 * (62), the old pump (64), red bricks (68-70), a crate and a chest of beta.16 and X5894 items (80, 82), an anthrax zombie,
 * two satellites and a joined player. With {@code DE_WORLD_15} set, the same content from beta.15 imports as
 * {@code de_beta15}, for comparing parked records. 1.21.1 NeoForge only.
 */
@Runs(on = "1.21.1-neoforge", env = "DE_WORLD_16", tags = "import")
public class DeBeta16World implements Scenario {
    public void run(Client c) throws Exception {
        String parity = System.getenv("DE_WORLD_15");
        if (parity != null) importWorld(c, Path.of(parity), "de_beta15");
        Path world = importWorld(c, Path.of(System.getenv("DE_WORLD_16")), "de_beta16");

        c.cmd("gamemode creative");
        c.cmd("tp @s 40 -58 6");
        c.waitTicks(60);
        Expect.that(c.block(0, -60, 0).toString().contains("hbm:launchpad_lambda"), "the Lambda pad core: " + c.block(0, -60, 0));
        String lambda = nbt(c, 0, -60, 0);
        Expect.that(lambda.contains("1200") && lambda.contains("hbm:kerosene") && lambda.contains("p2: 3.0f"),
                "the pad's tanks and struts: " + lambda);
        Expect.that(nbt(c, 20, -60, 0).contains("satCount: 1"), "the radar's known satellite: " + nbt(c, 20, -60, 0));
        Expect.that(nbt(c, 40, -60, 0).contains("p: \"high\""), "the flow pump's priority: " + nbt(c, 40, -60, 0));
        Expect.that(nbt(c, 50, -60, 0).contains("p: \"lowest\""), "the separator's priority: " + nbt(c, 50, -60, 0));
        Expect.that(nbt(c, 60, -60, 0).contains("42.5"), "the relay's last number: " + nbt(c, 60, -60, 0));
        Expect.that(nbt(c, 62, -60, 0).contains("trapped: 1b"), "the baited pedestal is trapped: " + nbt(c, 62, -60, 0));
        Expect.that(nbt(c, 64, -60, 0).contains("buffer: 100"), "the old pump keeps a buffer: " + nbt(c, 64, -60, 0));
        Expect.that(c.block(68, -60, 0).toString().contains("facing=south"), "a south brick: " + c.block(68, -60, 0));
        Expect.that(c.block(69, -60, 0).toString().contains("plain=true"), "the plain brick: " + c.block(69, -60, 0));
        Expect.that(c.block(70, -60, 0).toString().contains("shaft=true"), "the shaft brick: " + c.block(70, -60, 0));

        String crate = nbt(c, 80, -60, 0);
        Expect.that(crate.contains("hbm:nugget_raw_titanium") && crate.contains("hbm:nugget_raw_strontium") && !crate.contains("\"hbm:nugget_titanium\""),
                "DE nuggets are raw nuggets: " + crate);
        String chest = nbt(c, 82, -60, 0);
        Expect.that(chest.contains("hbm:singularity_standard") && chest.contains("hbm:singularity_bhole") && !chest.contains("plate_fuel"),
                "singularities convert, plate fuels leave: " + chest);

        String leftovers = gunzipped(world.resolve("data/hbm_de_leftovers.dat"));
        // the zombie burns once the day ticks, so its anthrax is checked as not parked
        Expect.that(!leftovers.contains("anthraxLast") && !leftovers.contains("globsCollected"), "anthrax and globs carry over");
        for (String parked : List.of("hbm:plate_fuel_u235", "hbm:waste_plate_mox", "hbm:singularity_counter_resonant"))
            Expect.that(leftovers.contains(parked), parked + " is parked, not deleted");
        Expect.that(!leftovers.contains("satellite_state"), "satellite positions are not parked");
        String sats = gunzipped(world.resolve("data/hbm_satellites.dat"));
        Expect.that(sats.contains("posX") && sats.contains("asat"), "the ASAT keeps its position");
        String player = gunzipped(world.resolve("playerdata/7456bbaa-788b-37dc-a324-faa6d7f25bf1.dat"));
        Expect.that(player.contains("globsCollected") && player.contains("hbm:singularity_bhole") && player.contains("hbm:nugget_raw_titanium"),
                "the DE player's globs and stacks convert");
        c.leaveWorld(60000);
        c.joinWorld("harness", 180000);
        c.waitInWorld(180000);
    }

    private static Path importWorld(Client c, Path from, String name) throws Exception {
        c.leaveWorld(60000);
        Path world = Path.of("versions/1.21.1-neoforge/runs/harness/saves").resolve(name);
        if (Files.exists(world)) delete(world);
        copy(from, world);
        int before = c.log(20000, "DE import done").size();
        c.markLog();
        c.joinWorld(name, 600000);
        c.waitInWorld(600000);
        c.waitTicks(100);
        // the live phase finishes over a few server ticks after the join
        for (int i = 0; i < 120 && c.log(20000, "DE import done").size() == before; i++) c.waitTicks(10);
        List<String> done = c.log(20000, "DE import done");
        Expect.that(done.size() == before + 1, name + ": this join imported the world once");
        System.out.println(done.get(done.size() - 1));
        Expect.logCleanSinceMark(c, "/(ERROR|WARN)[]].*(Failed to load|Skipping BlockEntity|Unknown structure|invalid item|Tried to load)");
        return world;
    }

    private static String nbt(Client c, int x, int y, int z) {
        JsonObject be = c.blockEntity(x, y, z);
        return be.has("nbt") ? be.get("nbt").getAsString() : "";
    }

    private static String gunzipped(Path file) throws IOException {
        try (InputStream in = new GZIPInputStream(Files.newInputStream(file))) {
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
        }
    }

    private static void copy(Path from, Path to) throws IOException {
        try (Stream<Path> files = Files.walk(from)) {
            for (Path p : files.toList()) {
                if (p.getFileName().toString().equals("session.lock")) continue;
                Path target = to.resolve(from.relativize(p).toString());
                if (Files.isDirectory(p)) Files.createDirectories(target);
                else Files.copy(p, target);
            }
        }
    }

    private static void delete(Path root) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            for (Path p : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
        }
    }
}
