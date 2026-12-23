import dev.golem.harness.api.*;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * The working factory Modernized 0.2.1's own server built ({@code hbm_m_factory_pristine} under {@code MODERNIZED_FIXTURES},
 * copied to {@code mod_factory}): after the import the machines stand whole, keep their stacks, fluids and charge, a
 * machine's screen opens, the satellites are in orbit, the chunk radiation is set, and the Fixture player's file holds
 * its radiation and converted stacks. 1.20.1 Forge only.
 */
@Runs(on = "1.20.1-forge", env = "MODERNIZED_FIXTURES", tags = "import")
public class ModernizedFactory implements Scenario {
    public void run(Client c) throws Exception {
        c.leaveWorld(60000);
        Path saves = Path.of("versions/1.20.1-forge/runs/harness/saves");
        Path world = saves.resolve("mod_factory");
        if (Files.exists(world)) delete(world);
        copy(Path.of(System.getenv("MODERNIZED_FIXTURES"), "hbm_m_factory_pristine"), world);
        allowCommands(world);
        c.markLog();
        c.joinWorld("mod_factory", 240000);
        c.waitInWorld(240000);
        c.cmd("gamemode creative");
        for (int i = 0; i < 120 && c.logSinceMark("Modernized import done").isEmpty(); i++) c.waitTicks(10);
        List<String> done = c.logSinceMark("Modernized import done");
        Expect.that(done.size() == 1, "this join imported the world once");
        String summary = done.get(done.size() - 1);
        System.out.println(summary);
        // Known gap: 1.7's Soyuz launcher, excavator and catalytic reformer reach cells the port's own machine leaves to
        // the ground or a neighbour (484 + 66 + 3); every other multiblock stands whole.
        Expect.that(summary.contains("multiblock cells blocked 553") && summary.contains("multiblocks rebuilt 71"),
                "every other multiblock rebuilt whole: " + summary);
        String report = Files.readString(world.resolve("hbm_modernized_import_report.txt"));
        Expect.that(report.split("blocked by other blocks", -1).length - 1 == 3, "only the three known machines are blocked: " + report);
        Expect.that(summary.contains("satellites converted 2") && summary.contains("chunk radiation set 57"), "satellites and radiation: " + summary);

        c.teleport(20.5, -60, 100.5);
        c.waitTicks(40);
        Expect.that(c.block(20, -60, 110).toString().contains("hbm:machine_fluidtank"), "fluid tank core: " + c.block(20, -60, 110));
        String tank = c.blockEntity(20, -60, 110).toString();
        Expect.that(tank.contains("hbm:oil") && tank.contains("128000"), "the tank keeps its crude oil: " + tank);
        Expect.that(!c.block(20, -59, 110).toString().contains("minecraft:air"), "the tank's cells stand: " + c.block(20, -59, 110));
        c.teleport(20.5, -55, 110.5);
        c.waitTicks(20);
        Fixtures.interact(c, 20, -60, 110);
        c.waitTicks(10);
        Expect.that(c.screen().get("open").getAsBoolean(), "the fluid tank's screen opens: " + c.screen());
        c.screenshot("fluid-tank");
        c.key("escape");

        c.teleport(170.5, -60, 12.5);
        c.waitTicks(40);
        Expect.that(c.block(170, -60, 20).toString().contains("hbm:machine_press"), "press core");
        String press = c.blockEntity(170, -60, 20).toString();
        Expect.that(press.contains("minecraft:coal") && press.contains("burnTime"), "the press keeps its coal and fuel: " + press);
        c.teleport(170.5, -54, 20.5);
        c.waitTicks(20);
        Fixtures.interact(c, 170, -60, 20);
        c.waitTicks(10);
        Expect.that(c.screen().get("open").getAsBoolean(), "the press screen opens: " + c.screen());
        c.screenshot("press");
        c.key("escape");

        Expect.that(c.blockEntity(80, -60, 20).toString().contains("power"), "battery charge: " + c.blockEntity(80, -60, 20));
        c.teleport(50.5, -60, 165.5);
        c.waitTicks(40);
        String crate = c.blockEntity(50, -60, 170).toString();
        Expect.that(crate.contains("hbm:ingot_uranium") && crate.contains("hbm:rbmk_fuel_ueu"), "crate stacks: " + crate);
        String crucible = c.blockEntity(20, -60, 170).toString();
        // the molten list is 1.7's waste stack, which pours out the back as soon as the crucible ticks (steel first)
        Expect.that(crucible.contains("was:") && crucible.contains("iron"), "crucible molten metal: " + crucible);
        c.teleport(400.5, -58, 15.5);
        c.waitTicks(40);
        Expect.that(c.blockEntity(400, -60, 20).toString().contains("rbmk_fuel"), "RBMK rod: " + c.blockEntity(400, -60, 20));
        c.lookAt(420, -60, 40);
        c.screenshot("annex");

        Path player = world.resolve("playerdata/142aea9b-51c2-3214-8c3f-427d4cb709d1.dat");
        Expect.that(Files.exists(player), "the Fixture player's file is kept");
        Expect.that(Files.readString(world.resolve("hbm_modernized_import_report.txt")).contains("player radiation converted 1"), "player radiation");
        Expect.that(hasDouble(player, "rads", 321.5), "the Fixture player's converted radiation is 321.5");
        Expect.that(Files.exists(world.resolve("data/hbm_modernized_leftovers.dat")), "the leftovers are written");

        c.markLog();
        c.leaveWorld(60000);
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]].*(hbm|portimport|Skipping|invalid item)");
        // a second start does no import work
        c.markLog();
        c.joinWorld("mod_factory", 180000);
        c.waitInWorld(180000);
        c.waitTicks(40);
        Expect.that(c.logSinceMark("Modernized import").isEmpty(), "a done world is left alone");
        c.leaveWorld(60000);
        c.joinWorld("harness", 180000);
        c.waitInWorld(180000);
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

    /** Whether a compressed NBT file holds a double tag {@code name} with {@code value}. */
    private static boolean hasDouble(Path file, String name, double value) throws IOException {
        byte[] raw;
        try (InputStream in = new GZIPInputStream(Files.newInputStream(file))) {
            raw = in.readAllBytes();
        }
        byte[] key = name.getBytes(StandardCharsets.UTF_8);
        long bits = Double.doubleToLongBits(value);
        for (int i = 0; i + 3 + key.length + 8 <= raw.length; i++) {
            if (raw[i] != 6 || raw[i + 1] != 0 || raw[i + 2] != key.length) continue;
            if (!Arrays.equals(Arrays.copyOfRange(raw, i + 3, i + 3 + key.length), key)) continue;
            long read = 0;
            for (int b = 0; b < 8; b++) read = (read << 8) | (raw[i + 3 + key.length + b] & 0xFF);
            if (read == bits) return true;
        }
        return false;
    }

    /** Turns on cheats in a copied server save, which has none: the byte tag {@code allowCommands} in level.dat. */
    private static void allowCommands(Path world) throws IOException {
        Path file = world.resolve("level.dat");
        byte[] raw;
        try (InputStream in = new GZIPInputStream(Files.newInputStream(file))) {
            raw = in.readAllBytes();
        }
        byte[] key = "allowCommands".getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i + 3 + key.length < raw.length; i++) {
            if (raw[i] != 1 || raw[i + 1] != 0 || raw[i + 2] != key.length) continue;
            if (!Arrays.equals(Arrays.copyOfRange(raw, i + 3, i + 3 + key.length), key)) continue;
            raw[i + 3 + key.length] = 1;
            try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(file))) {
                out.write(raw);
            }
            return;
        }
        throw new IOException("no allowCommands in " + file);
    }
}
