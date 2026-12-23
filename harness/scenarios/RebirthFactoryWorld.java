import dev.golem.harness.api.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * The working factory HBM-NTM: Rebirth 0.5.6beta's own server built ({@code REBIRTH_WORLD_FACTORY}: a copy of
 * {@code hbm_ntm_rebirth_factory_pristine} with commands allowed, made by {@code .port-import/audit/rebirth/prepare_worlds.py}).
 * After the import the machines keep their stacks, fluids and energy, the multiblocks stand whole, a machine's screen
 * opens, and the Fixture player (join with {@code --username Fixture}) keeps its inventory and radiation. 1.20.1 Forge.
 */
@Runs(on = "1.20.1-forge", env = "REBIRTH_WORLD_FACTORY", tags = "import")
public class RebirthFactoryWorld implements Scenario {
    public void run(Client c) throws Exception {
        c.leaveWorld(60000);
        Path saves = Path.of("versions/1.20.1-forge/runs/harness/saves");
        Path world = saves.resolve("rebirth_factory");
        if (Files.exists(world)) delete(world);
        copy(Path.of(System.getenv("REBIRTH_WORLD_FACTORY")), world);
        c.markLog();
        c.joinWorld("rebirth_factory", 300000);
        c.waitInWorld(300000);
        c.waitTicks(20);
        // the live phase finishes over a few server ticks after the join
        for (int i = 0; i < 120 && c.logSinceMark("Rebirth import done").isEmpty(); i++) c.waitTicks(10);
        List<String> done = c.logSinceMark("Rebirth import done");
        Expect.that(done.size() == 1, "this join imported the world once");
        String summary = done.get(done.size() - 1);
        System.out.println(summary);
        Expect.that(summary.contains("multiblock cells blocked 0"), "every multiblock rebuilt whole: " + summary);
        Expect.that(summary.contains("satellites converted 12"), "the twelve satellites converted: " + summary);

        expect(c, 20, -60, 20, "hbm:machine_wood_burner", "oak_log");
        expect(c, 170, -60, 19, "hbm:machine_assembly_machine", "hbm:blueprints");
        Expect.that(!c.block(170, -59, 19).toString().contains("minecraft:air"), "the assembly machine's cells stand");
        expect(c, 20, -60, 49, "hbm:machine_chemical_plant", "hbm:upgrade_afterburn_1");
        expect(c, 50, -60, 50, "hbm:machine_press", "hbm:stamp_357");
        expect(c, 80, -60, 50, "hbm:machine_shredder", "hbm:blades_desh");
        expect(c, 20, -60, 109, "hbm:machine_fluidtank", "hbm:oil");
        Expect.that(c.blockEntity(20, -60, 109).toString().contains("112000"), "the tank keeps 112,000 mB: " + c.blockEntity(20, -60, 109));
        expect(c, 40, -60, 110, "hbm:barrel_steel", "16000");
        expect(c, 22, -60, 111, "hbm:fluid_duct_neo", "hbm:oil");
        expect(c, 400, -60, 20, "hbm:rbmk_fuel_rod", "hbm:rbmk_fuel_balefire");
        expect(c, 480, -60, 18, "hbm:machine_zirnox", "hbm:rod_zirnox_les_fuel");
        expect(c, 20, -60, 199, "hbm:launch_pad", "hbm:missile_generic");
        expect(c, 2, -60, 230, "hbm:crate_iron", "minecraft:iron_ingot");
        expect(c, 4, -60, 230, "hbm:crate_steel", "4321");
        String extractor = c.block(121, -60, 245).toString();
        Expect.that(extractor.contains("input=down") && extractor.contains("output=up"), "the extractor keeps its sides: " + extractor);
        String inserter = c.block(128, -60, 245).toString();
        Expect.that(inserter.contains("input=north") && inserter.contains("output=south"), "the inserter keeps its sides: " + inserter);
        Expect.that(c.blockEntity(110, -60, 20).toString().contains("power"), "the battery: " + c.blockEntity(110, -60, 20));

        if (c.player().toString().contains("Fixture")) {
            String inventory = c.inventory().toString();
            Expect.that(inventory.contains("hbm:anchor_remote"), "the player's inventory converted: " + inventory);
            // radiation itself drops at once: the player also carries Rebirth's RadAway effect, converted
            Expect.that(stored(c, "maxShield") == 40 && stored(c, "asbestos") >= 1200, "the player keeps its shield and asbestos exposure");
        }

        c.cmd("gamemode creative");
        c.teleport(20.5, -60, 16.5);
        c.lookAt(20.5, -59.5, 20.5);
        c.waitTicks(10);
        Fixtures.interact(c, 20, -60, 20);
        c.waitTicks(20);
        String screen = c.screenClass();
        System.out.println("screen: " + screen);
        Expect.that(screen != null && !screen.isEmpty() && !screen.equals("null"), "the wood burner's screen opens");
        c.screenshot("rebirth-wood-burner-gui");
        c.key("escape");
        c.teleport(170.5, -55, 12.5);
        c.lookAt(170.5, -59, 19.5);
        c.waitTicks(20);
        c.screenshot("rebirth-factory-row");

        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]].*(hbm|portimport|Skipping BlockEntity|invalid item)");
        c.leaveWorld(60000);
        c.markLog();
        c.joinWorld("rebirth_factory", 240000);
        c.waitInWorld(240000);
        c.waitTicks(40);
        Expect.that(c.logSinceMark("Rebirth import done").isEmpty(), "a second start does no import work");
        c.leaveWorld(60000);
        c.joinWorld("harness", 180000);
        c.waitInWorld(180000);
    }

    private static void expect(Client c, int x, int y, int z, String block, String data) throws Exception {
        String state = c.block(x, y, z).toString();
        Expect.that(state.contains(block), x + "," + y + "," + z + " is " + block + ": " + state);
        String be = c.blockEntity(x, y, z).toString();
        Expect.that(be.contains(data), block + " keeps " + data + ": " + be);
    }

    /** One of the player's living props as a whole number, read through a command block's success count. */
    private static int stored(Client c, String key) throws Exception {
        c.cmd("setblock 0 -50 0 minecraft:command_block");
        c.cmd("execute store result block 0 -50 0 SuccessCount int 1 run data get entity @p ForgeCaps.\"golemcore:entity_data\".\"hbm:living_props\"." + key);
        c.waitTicks(2);
        String be = c.blockEntity(0, -50, 0).toString();
        return Integer.parseInt(be.replaceAll("(?s).*SuccessCount: (-?[0-9]+).*", "$1"));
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
