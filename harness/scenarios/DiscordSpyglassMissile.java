import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.HarnessException;
import dev.golem.harness.api.Scenario;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Discord report: watching a launched missile through a spyglass froze the client. Fires a tier 3 HE missile
 * (four trails) from a hand-loaded launch pad at a target far away, then follows it from beside the pad for its
 * whole flight, three times: bare eyes, the range designator held and used, and a held spyglass. Each sample times
 * the status RPC and records fps; a stuck client gets thread dumps (DUMP_DIR, default the system temp folder).
 * SPYGLASS_WORLD=seeded runs it in the seeded world, SPYGLASS_TARGET sets the distance (default 1200).
 * SPYGLASS_MODES picks the passes, comma separated.
 */
public final class DiscordSpyglassMissile implements Scenario {

    private static final String MISSILE = "hbm:missile_burst";
    private static final String ENTITY = "hbm:entity_missile_burst";
    private static final int FLIGHT_SECONDS = 70;

    private Path dumps;

    @Override
    public void run(Client c) throws Exception {
        String dir = System.getenv("DUMP_DIR");
        dumps = Path.of(dir != null ? dir : System.getProperty("java.io.tmpdir"));
        int distance = Integer.parseInt(System.getenv().getOrDefault("SPYGLASS_TARGET", "1200"));
        boolean seeded = "seeded".equals(System.getenv("SPYGLASS_WORLD"));

        c.waitInWorld(120_000L);
        for (int i = 0; i < 3 && c.screenClass() != null; i++) { c.key("escape"); c.waitTicks(5); }
        if (seeded) c.useSeededWorld(); else c.useFlatWorld();
        int y = seeded ? 160 : 100;
        Fixtures.platform(c, 0, y, 0, 12);
        c.cmd("gamemode survival");
        c.markLog();

        Fixtures.placeOnTop(c, "hbm:launch_pad", 0, y, 5);
        c.waitTicks(10);
        JsonObject pad = server(c, "mode", "pad", "x", 0, "y", y + 1, "z", 5);
        Expect.that(pad.has("found") && pad.get("found").getAsBoolean(), "the launch pad was placed: " + pad);
        String[] core = pad.get("core").getAsString().split(" ");
        int px = Integer.parseInt(core[0]), py = Integer.parseInt(core[1]), pz = Integer.parseInt(core[2]);

        // uncapped frames so a slow frame shows in fps; SPYGLASS_RD sets the render distance (default 16)
        String rd = c.setOption("render_distance", System.getenv().getOrDefault("SPYGLASS_RD", "16"));
        String maxFps = c.setOption("max_fps", "260");
        String vsync = c.setOption("vsync", "false");
        String afk = c.setOption("inactivity_fps", "minimized");
        c.waitTicks(100);
        StringBuilder summary = new StringBuilder();
        try {
            for (String mode : System.getenv().getOrDefault("SPYGLASS_MODES", "eyes,designator_range,spyglass").split(",")) {
                summary.append(flight(c, px, py, pz, px + distance, pz + distance / 3, mode)).append('\n');
            }
        } finally {
            System.out.println(c.node() + " spyglass missile:\n" + summary);
            Files.writeString(dumps.resolve("spyglass-" + c.node() + "-summary.txt"), summary.toString());
            if (!summary.toString().contains("FROZEN")) {
                c.setOption("render_distance", rd);
                c.setOption("max_fps", maxFps);
                c.setOption("vsync", vsync);
                if (!afk.equals("none")) c.setOption("inactivity_fps", afk);
            }
        }
        Expect.that(!summary.toString().contains("FROZEN"), "no client froze:\n" + summary);
        Expect.logCleanSinceMark(c, "(?i)(exception|unregistered hbm:|is not registered|can't keep up).*");
    }

    private String flight(Client c, int px, int py, int pz, int tx, int tz, String mode) throws Exception {
        load(c, px, py, pz, tx, tz);
        c.teleport(px + 0.5, py + 1, pz - 9.5);
        c.cmd("clear");
        if (mode.equals("spyglass")) c.cmd("give @s minecraft:spyglass 1");
        if (mode.equals("designator_range")) c.cmd("give @s hbm:designator_range 1");
        c.hotbar(1);
        c.lookAt(px + 0.5, py + 6.0, pz + 0.5);
        c.waitTicks(5);
        c.cmd("setblock " + (px + 2) + " " + py + " " + pz + " minecraft:redstone_block");

        List<String> lines = new ArrayList<>();
        long worstRpc = 0, sumFps = 0;
        int samples = 0, minFps = Integer.MAX_VALUE, seen = 0;
        boolean frozen = false, landed = false, holding = false;
        long landedAt = 0;
        long start = System.nanoTime();
        try {
            while (System.nanoTime() - start < TimeUnit.SECONDS.toNanos(FLIGHT_SECONDS)) {
                Thread.sleep(500);
                long t0 = System.nanoTime();
                JsonObject status;
                try {
                    status = c.status();
                } catch (HarnessException e) {
                    lines.add(String.format("%5.1fs status FAILED: %s", secs(start), e.getMessage()));
                    frozen = true;
                    dump(c, mode);
                    break;
                }
                long rpc = (System.nanoTime() - t0) / 1_000_000;
                int fps = status.get("fps").getAsInt();
                worstRpc = Math.max(worstRpc, rpc);
                minFps = Math.min(minFps, fps);
                sumFps += fps;
                samples++;

                JsonObject m = missile(c);
                if (m == null) {
                    // keep watching the impact point for a while: the blast lands in view on a near target
                    if (seen > 0 && !landed) { landed = true; landedAt = System.nanoTime(); }
                    if (landed) {
                        lines.add(String.format("%5.1fs fps %3d rpc %4d ms after impact", secs(start), fps, rpc));
                        if (samples % 6 == 0) c.screenshot(mode + "-impact-" + samples);
                        if (System.nanoTime() - landedAt > TimeUnit.SECONDS.toNanos(12)) break;
                    }
                    continue;
                }
                seen++;
                double mx = m.get("x").getAsDouble(), my = m.get("y").getAsDouble(), mz = m.get("z").getAsDouble();
                c.lookAt(mx, my, mz);
                if (!holding && mode.equals("spyglass")) { c.keyDown("mouse.right"); holding = true; }
                if (mode.equals("designator_range") && seen % 4 == 0) c.use();
                if (seen % 10 == 1) c.screenshot(mode + "-" + seen);
                lines.add(String.format("%5.1fs fps %3d rpc %4d ms mspt %5.1f missile %s %.0f %.0f %.0f dist %.0f",
                        secs(start), fps, rpc, status.has("mspt") ? status.get("mspt").getAsDouble() : -1,
                        m.get("side").getAsString(), mx, my, mz, m.get("distance").getAsDouble()));
            }
        } finally {
            if (holding && !frozen) c.keyUp("mouse.right");
        }
        if (!frozen) {
            c.cmd("kill @e[type=" + ENTITY + "]");
            c.waitTicks(5);
        }
        String head = String.format("%s: %s, samples %d, missile seen %d, landed %s, fps avg %d min %d, worst status rpc %d ms",
                mode, frozen ? "FROZEN" : "ok", samples, seen, landed, samples == 0 ? 0 : sumFps / samples,
                samples == 0 ? 0 : minFps, worstRpc);
        Files.writeString(dumps.resolve("spyglass-" + c.node() + "-" + mode + ".txt"), head + "\n" + String.join("\n", lines));
        return head;
    }

    /** Loads the pad by hand: missile, designator, creative battery and two infinite barrels for the fuel. */
    private static void load(Client c, int px, int py, int pz, int tx, int tz) {
        c.cmd("setblock " + (px + 2) + " " + py + " " + pz + " minecraft:air");
        c.cmd("clear");
        c.cmd("give @s " + MISSILE + " 1");
        c.cmd("give @s hbm:designator[hbm:designator_x=" + tx + ",hbm:designator_z=" + tz + "] 1");
        c.cmd("give @s hbm:battery_creative 1");
        c.cmd("give @s hbm:fluid_barrel_infinite 1");
        c.cmd("give @s hbm:fluid_barrel_infinite 1");
        c.waitTicks(5);
        c.teleport(px + 0.5, py, pz - 2.5);
        c.waitTicks(3);
        Fixtures.interact(c, px, py, pz);
        c.waitTicks(10);
        Expect.that(c.screenClass() != null, "the pad GUI opened");
        move(c, MISSILE, 0);
        move(c, "hbm:designator", 1);
        move(c, "hbm:battery_creative", 2);
        move(c, "hbm:fluid_barrel_infinite", 3);
        move(c, "hbm:fluid_barrel_infinite", 5);
        c.waitTicks(40);
        c.key("escape");
        c.waitTicks(5);
        JsonObject ready = null;
        for (int i = 0; i < 12; i++) {
            ready = server(c, "mode", "pad", "x", px, "y", py, "z", pz);
            if (ready.get("state").getAsInt() == 2) break;
            c.waitTicks(20);
        }
        Expect.that(ready.get("state").getAsInt() == 2, "the pad reports READY: " + ready);
    }

    private static void move(Client c, String id, int target) {
        int from = findPlayerSlot(c, id);
        Expect.that(from >= 0, "player holds " + id);
        c.clickSlot(from);
        c.waitTicks(3);
        c.clickSlot(target);
        c.waitTicks(3);
    }

    /** Polls the server-side hbm_release query until it is no longer pending; a nonce defeats the answer cache. */
    private static JsonObject server(Client c, Object... kv) {
        JsonObject r = null;
        for (int i = 0; i < 20; i++) {
            JsonObject p = new JsonObject();
            for (int k = 0; k + 1 < kv.length; k += 2) {
                if (kv[k + 1] instanceof Number n) p.addProperty((String) kv[k], n);
                else p.addProperty((String) kv[k], String.valueOf(kv[k + 1]));
            }
            p.addProperty("nonce", System.nanoTime());
            r = c.query("hbm_release", p);
            if (!r.has("pending")) return r;
            c.waitTicks(5);
        }
        return r;
    }

    private static int findPlayerSlot(Client c, String id) {
        for (JsonElement e : c.screen().getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            if (s.get("player_inventory").getAsBoolean() && !s.get("empty").getAsBoolean()
                    && s.get("id").getAsString().equals(id)) return s.get("index").getAsInt();
        }
        return -1;
    }

    /** The client's copy of the missile, or the server's once it is out of tracking range. */
    private static JsonObject missile(Client c) {
        for (boolean server : new boolean[] {false, true}) {
            JsonObject p = new JsonObject();
            p.addProperty("radius", 5000);
            p.addProperty("type", "missile");
            p.addProperty("server", server);
            JsonObject r = c.query("entities", p);
            JsonArray list = r.has("entities") ? r.getAsJsonArray("entities") : new JsonArray();
            for (JsonElement e : list) {
                JsonObject o = e.getAsJsonObject();
                if (o.get("type").getAsString().equals(ENTITY)) {
                    o.addProperty("side", server ? "server" : "client");
                    return o;
                }
            }
        }
        return null;
    }

    /** Three jstack dumps of the client JVM, five seconds apart, found by its harness port. */
    private void dump(Client c, String mode) throws IOException, InterruptedException {
        String ps = "Get-CimInstance Win32_Process -Filter \"name='java.exe' or name='javaw.exe'\" | "
                + "Where-Object { $_.CommandLine -like '*golem.harness.port=" + c.port() + "*' } | "
                + "ForEach-Object { \"$($_.ProcessId)|$($_.ExecutablePath)\" }";
        Process find = new ProcessBuilder("powershell", "-NoProfile", "-Command", ps).redirectErrorStream(true).start();
        String found = new String(find.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        find.waitFor();
        if (!found.contains("|")) {
            System.out.println(c.node() + ": no client JVM found for a dump: " + found);
            return;
        }
        String pid = found.substring(0, found.indexOf('|'));
        Path jstack = Path.of(found.substring(found.indexOf('|') + 1).trim()).resolveSibling("jstack.exe");
        for (int i = 0; i < 3; i++) {
            Path out = dumps.resolve("jstack-" + c.node() + "-" + mode + "-" + i + ".txt");
            new ProcessBuilder(jstack.toString(), "-l", pid).redirectErrorStream(true).redirectOutput(out.toFile())
                    .start().waitFor(60, TimeUnit.SECONDS);
            System.out.println(c.node() + ": thread dump " + out);
            Thread.sleep(5000);
        }
    }

    private static double secs(long start) {
        return (System.nanoTime() - start) / 1e9;
    }
}
