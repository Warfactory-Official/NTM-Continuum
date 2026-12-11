import dev.golem.harness.api.*;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

/**
 * Worlds saved by Reinhardt's HBM NeoforgePort's own server ({@code .port-import/fixtures}, env {@code REINHARDT_FIXTURES}),
 * joined after the import: R26112201's factory (its RBMK on the old shared block-entity type), the items world, the
 * all-blocks world and the player world. Checks machines, their menus, multiblocks whole, the RBMK rod, chests and
 * shulker boxes of port stacks, a player's inventory and radiation, and that a second start does no import work.
 * 1.21.1 NeoForge only; these worlds hold no space content, so NTM: Space is not needed.
 */
public class ReinhardtRealWorld implements Scenario {
    public void run(Client c) throws Exception {
        if (!c.node().startsWith("1.21.1-neoforge")) return;
        Path saves = Path.of("versions/1.21.1-neoforge/runs/harness/saves");
        Path fixtures = fixtures();
        older(c, saves, fixtures);
        items(c, saves, fixtures);
        all(c, saves, fixtures);
        player(c, saves, fixtures);
        c.leaveWorld(60000);
        c.joinWorld("harness", 180000);
        c.waitInWorld(180000);
    }

    private void older(Client c, Path saves, Path fixtures) throws Exception {
        String done = join(c, saves, fixtures, "older");
        Expect.that(done.contains("multiblock cells blocked 0"), "every multiblock rebuilt whole: " + done);
        Expect.that(c.block(13, -60, 0).toString().contains("hbm:machine_centrifuge"), "centrifuge");
        Expect.that(!c.block(13, -59, 0).toString().contains("minecraft:air"), "the centrifuge's cells are placed");
        Expect.that(c.blockEntity(13, -60, 0).toString().contains("hbm:ore_uranium"), "the centrifuge keeps its uranium ore");
        String furnace = c.blockEntity(8, -60, 0).toString();
        Expect.that(furnace.contains("minecraft:iron") , "the electric furnace keeps its iron: " + furnace);
        String tank = c.blockEntity(16, -60, 11).toString();
        Expect.that(tank.contains("hbm:hotoil"), "the receiving tank holds hot oil: " + tank);
        String rod = c.blockEntity(31, -60, 26).toString();
        Expect.that(rod.contains("hbm:rbmk_fuel_ueu") && rod.contains("hbm:rbmk_fuel"), "the RBMK fuel channel keeps its used rod: " + rod);
        c.teleport(8.5, -59, 2.5);
        c.waitTicks(10);
        Fixtures.interact(c, 8, -60, 0);
        c.waitTicks(10);
        String screen = c.screen().toString();
        Expect.that(c.screen().get("open").getAsBoolean() && screen.contains("iron"), "the electric furnace's menu shows its stacks: " + screen);
        c.screenshot("reinhardt-older-furnace");
        c.key("escape");
        c.teleport(31.5, -55, 21.5);
        c.lookAt(31, -60, 26);
        c.waitTicks(20);
        c.screenshot("reinhardt-older-rbmk");

        c.leaveWorld(60000);
        int before = c.log(20000, "Reinhardt import done").size();
        c.joinWorld("reinhardt_older", 240000);
        c.waitInWorld(240000);
        c.waitTicks(40);
        Expect.that(c.log(20000, "Reinhardt import done").size() == before, "a second start does no import work");
    }

    private void items(Client c, Path saves, Path fixtures) throws Exception {
        join(c, saves, fixtures, "items");
        String first = c.blockEntity(0, -60, 0).toString();
        Expect.that(first.contains("hbm:") && !first.contains("reinhardtshbm:"), "the first chest holds Continuum's stacks: " + first);
        String shulker = c.blockEntity(24, -60, 16).toString();
        Expect.that(!shulker.contains("reinhardtshbm:"), "the shulker box's contents converted: " + shulker);
        Path leftovers = saves.resolve("reinhardt_items/data/hbm_reinhardt_leftovers.dat");
        Expect.that(Files.isRegularFile(leftovers), "the leftovers file is written");
        Path player = saves.resolve("reinhardt_items");
        Expect.that(Files.isRegularFile(player.resolve("hbm_reinhardt_import_report.txt")), "the report is written");
    }

    /** Every block id and block-entity type: single blocks, a machine with stacks, a multiblock rebuilt from its core. */
    private void all(Client c, Path saves, Path fixtures) throws Exception {
        String done = join(c, saves, fixtures, "all");
        Expect.that(c.block(83, -60, 216).toString().contains("hbm:machine_centrifuge"), "the centrifuge: " + c.block(83, -60, 216));
        Expect.that(!c.block(83, -58, 216).toString().contains("minecraft:air"), "the centrifuge's cells are placed");
        String crate = c.blockEntity(101, -60, 23).toString();
        Expect.that(crate.contains("hbm:") && !crate.contains("reinhardtshbm:"), "the steel crate holds Continuum's stacks: " + crate);
        Expect.that(c.block(1, -60, 1).toString().contains("minecraft:air") || !c.block(1, -60, 1).toString().contains("reinhardtshbm"),
                "no port block is left");
        c.teleport(83.5, -55, 210.5);
        c.lookAt(83, -60, 216);
        c.waitTicks(20);
        c.screenshot("reinhardt-all-machines");
        Path world = saves.resolve("reinhardt_all");
        Expect.that(Files.isRegularFile(world.resolve("data/hbm_reinhardt_leftovers.dat")), "the leftovers file is written");
        System.out.println("all: " + done);
    }

    /**
     * FixturePlayer's file, given to this client's player before the import: its inventory and living data are
     * Continuum's when the client joins, and the saved file names nothing of the port's.
     */
    private void player(Client c, Path saves, Path fixtures) throws Exception {
        String uuid = clientUuid(saves);
        Path data = fixtures.resolve("reinhardt_player_pristine/playerdata/92d74dda-76fe-332c-b669-d0daddfb7952.dat");
        String done = join(c, saves, fixtures, "player", world -> {
            Files.createDirectories(world.resolve("playerdata"));
            Files.copy(data, world.resolve("playerdata/" + uuid + ".dat"), StandardCopyOption.REPLACE_EXISTING);
        });
        String inventory = c.inventory().toString();
        Expect.that(inventory.contains("hbm:") && !inventory.contains("reinhardtshbm:"), "the player's inventory is Continuum's: " + inventory);
        c.key("e");
        c.waitTicks(10);
        c.screenshot("reinhardt-player-inventory");
        c.key("escape");
        c.leaveWorld(60000);
        String saved = text(saves.resolve("reinhardt_player/playerdata/" + uuid + ".dat"));
        Expect.that(saved.contains("hbm:living_props") && saved.contains("rads"), "the player keeps its radiation in Continuum's living data");
        Expect.that(!saved.contains("reinhardtshbm"), "the saved player names nothing of the port's");
        System.out.println("player: " + done);
    }

    /** This client's player id: the newest player file in the saves the harness joined before. */
    private static String clientUuid(Path saves) throws IOException {
        try (Stream<Path> files = Files.walk(saves, 3)) {
            Path newest = files.filter(p -> p.getParent().getFileName().toString().equals("playerdata") && p.toString().endsWith(".dat"))
                    .filter(p -> !p.getFileName().toString().startsWith("92d74dda"))
                    .max(Comparator.comparing(p -> p.toFile().lastModified())).orElseThrow();
            String name = newest.getFileName().toString();
            return name.substring(0, name.length() - ".dat".length());
        }
    }

    /** A compressed NBT file's bytes as text, enough to look for the names in it. */
    private static String text(Path file) throws IOException {
        try (InputStream in = new GZIPInputStream(Files.newInputStream(file))) {
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
        }
    }

    interface Prepare {
        void accept(Path world) throws IOException;
    }

    private static String join(Client c, Path saves, Path fixtures, String kind) throws Exception {
        return join(c, saves, fixtures, kind, world -> {});
    }

    /** Copies a fixture world into the saves, joins it and waits for the import's last line. */
    private static String join(Client c, Path saves, Path fixtures, String kind, Prepare prepare) throws Exception {
        c.leaveWorld(60000);
        String name = "reinhardt_" + kind;
        try (Stream<Path> old = Files.list(saves)) {
            for (Path p : old.filter(p -> p.getFileName().toString().startsWith(name)).toList()) delete(p);
        }
        copy(fixtures.resolve(name + "_pristine"), saves.resolve(name));
        prepare.accept(saves.resolve(name));
        int before = c.log(20000, "Reinhardt import done").size();
        c.joinWorld(name, 240000);
        c.waitInWorld(240000);
        c.waitTicks(60);
        for (int i = 0; i < 120 && c.log(20000, "Reinhardt import done").size() == before; i++) c.waitTicks(10);
        List<String> done = c.log(20000, "Reinhardt import done");
        Expect.that(done.size() == before + 1, name + " was imported once on this join");
        System.out.println(done.get(done.size() - 1));
        return done.get(done.size() - 1);
    }

    /** {@code REINHARDT_FIXTURES}, else the project's {@code .port-import/fixtures} from the main checkout or a lane. */
    private static Path fixtures() {
        String env = System.getenv("REINHARDT_FIXTURES");
        if (env != null && !env.isEmpty()) return Path.of(env);
        for (String up : List.of("../.port-import/fixtures", "../../../.port-import/fixtures")) {
            Path p = Path.of(up);
            if (Files.isDirectory(p)) return p;
        }
        throw new IllegalStateException("set REINHARDT_FIXTURES to the fixture worlds");
    }

    static void copy(Path from, Path to) throws IOException {
        try (Stream<Path> files = Files.walk(from)) {
            for (Path p : files.toList()) {
                if (p.getFileName().toString().equals("session.lock")) continue;
                Path target = to.resolve(from.relativize(p).toString());
                if (Files.isDirectory(p)) Files.createDirectories(target);
                else Files.copy(p, target);
            }
        }
    }

    static void delete(Path root) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            for (Path p : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
        }
    }
}
