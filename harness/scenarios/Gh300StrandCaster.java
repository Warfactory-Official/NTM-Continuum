import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * GitHub issue 300: the strand caster's billet comes out of the mold in the molten metal's colour and never sticks out
 * of the machine's back (1.7 clips it half a block behind the core and draws it unlit in the metal's colour).
 */
public final class Gh300StrandCaster implements Scenario {

    private static final int X = 1720, Y = 100, Z = 1600, B = Y + 1;
    private static final String[] FACINGS = {"north", "west", "south", "east"};
    private static final int COST = 72;

    private record Metal(String name, int color) {}

    private static final Metal[] METALS = {
            new Metal("iron", 0xFFA259), new Metal("schrabidium", 0x32FFFF), new Metal("redstone", 0xFF1000)};

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.waitInWorld(120_000L);
        c.markLog();
        Fixtures.platform(c, X, Y, Z, 14);
        c.cmd("time set 6000");
        c.cmd("weather clear");
        c.cmd("gamerule sendCommandFeedback false");
        c.cmd("gamerule send_command_feedback false");
        String gui = c.setOption("hide_gui", "true");
        c.cmd("gamemode spectator");
        List<String> failures = new ArrayList<>();
        try {
            for (int facing = 0; facing < 4; facing++) {
                clear(c);
                Fixtures.setBlock(c, X, B, Z, "hbm:machine_strand_caster[facing=" + FACINGS[facing] + "]");
                c.waitTicks(5);
                c.cmd("item replace block " + X + " " + B + " " + Z + " container.0 with hbm:mold_ingot");
                c.waitTicks(5);
                behind(c, facing, failures);
                front(c, facing, failures);
            }
        } finally {
            clear(c);
            c.setOption("hide_gui", gui);
            c.cmd("gamemode creative");
            c.cmd("gamerule sendCommandFeedback true");
            c.cmd("gamerule send_command_feedback true");
        }
        Expect.that(failures.isEmpty(), "strand caster billet: " + failures);
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]|NullPointer|ClassCast|IllegalState");
    }

    /** Looks at the back from below the melt: casting must not change the picture. */
    private static void behind(Client c, int facing, List<String> failures) throws Exception {
        pour(c, METALS[0], 0);
        camera(c, facing, -2.5, 1.0, -4.0, 0.5, 1.0, -0.5);
        BufferedImage empty = shot(c, FACINGS[facing] + "-back-empty");
        for (int molds : new int[] {1, 4}) {
            pour(c, METALS[0], molds);
            int changed = changed(empty, shot(c, FACINGS[facing] + "-back-" + molds), null);
            System.out.println("[Gh300] " + c.node() + " " + FACINGS[facing] + " back, " + molds + " molds: " + changed + " px");
            if (changed > 400) failures.add(FACINGS[facing] + " billet sticks out of the back: " + changed + " px");
        }
    }

    private static void front(Client c, int facing, List<String> failures) throws Exception {
        pour(c, METALS[0], 0);
        camera(c, facing, 4.0, 2.6, 8.0, 0.5, 1.0, 3.0);
        BufferedImage empty = shot(c, FACINGS[facing] + "-front-empty");
        for (Metal metal : METALS) {
            pour(c, metal, 9);
            double[] mean = new double[3];
            int changed = changed(empty, shot(c, FACINGS[facing] + "-front-" + metal.name), mean);
            System.out.printf("[Gh300] %s %s front, %s: %d px, mean %.0f %.0f %.0f, molten %06X%n", c.node(),
                    FACINGS[facing], metal.name, changed, mean[0], mean[1], mean[2], metal.color);
            if (changed < 2000) failures.add(FACINGS[facing] + " " + metal.name + " billet missing: " + changed + " px");
            else if (!hueOf(mean, metal.color)) failures.add(FACINGS[facing] + " " + metal.name + " billet has the wrong colour");
        }
        for (int molds : new int[] {1, 4}) {
            pour(c, METALS[0], molds);
            shot(c, FACINGS[facing] + "-front-molds-" + molds);
        }
    }

    /** The changed pixels are a grey texture times the metal, so their channel ratios are the metal's. */
    private static boolean hueOf(double[] mean, int color) {
        double top = Math.max(mean[0], Math.max(mean[1], mean[2]));
        int[] want = {color >> 16 & 255, color >> 8 & 255, color & 255};
        for (int i = 0; i < 3; i++) if (Math.abs(mean[i] / top - want[i] / 255D) > 0.15D) return false;
        return true;
    }

    private static void pour(Client c, Metal metal, int molds) {
        String data = molds == 0 ? "{amount:0}" : "{type:\"" + metal.name + "\",amount:" + molds * COST + "}";
        c.cmd("data merge block " + X + " " + B + " " + Z + " " + data);
        c.waitTicks(15);
        JsonObject be = c.blockEntity(X, B, Z);
        Expect.that(be.toString().contains("strand_caster") || be.toString().contains("StrandCaster"), "no caster: " + be);
    }

    /** A camera and its target as offsets from the core's centre, for a north-facing caster whose strand runs to +Z. */
    private static void camera(Client c, int facing, double x, double y, double z, double tx, double ty, double tz) {
        double[] eye = turn(facing, x, z), target = turn(facing, tx, tz);
        c.teleport(X + 0.5 + eye[0], B + y - 0.6, Z + 0.5 + eye[1]);
        c.waitTicks(3);
        c.lookAt(X + 0.5 + target[0], B + ty, Z + 0.5 + target[1]);
        c.waitTicks(8);
    }

    private static double[] turn(int quarters, double x, double z) {
        for (int i = 0; i < quarters; i++) {
            double old = x;
            x = z;
            z = -old;
        }
        return new double[] {x, z};
    }

    private static BufferedImage shot(Client c, String name) throws Exception {
        return ImageIO.read(c.screenshot(name).toFile());
    }

    private static void clear(Client c) {
        c.cmd("fill " + (X - 9) + " " + B + " " + (Z - 9) + " " + (X + 9) + " " + (B + 4) + " " + (Z + 9) + " minecraft:air");
        c.cmd("kill @e[type=item]");
        c.waitTicks(5);
    }

    private static int changed(BufferedImage a, BufferedImage b, double[] mean) {
        int count = 0;
        double[] sum = new double[3];
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                int p = a.getRGB(x, y), q = b.getRGB(x, y);
                int d = Math.abs((p >> 16 & 255) - (q >> 16 & 255)) + Math.abs((p >> 8 & 255) - (q >> 8 & 255))
                        + Math.abs((p & 255) - (q & 255));
                if (d <= 45) continue;
                count++;
                for (int i = 0; i < 3; i++) sum[i] += q >> 16 - 8 * i & 255;
            }
        }
        if (mean != null && count > 0) for (int i = 0; i < 3; i++) mean[i] = sum[i] / count;
        return count;
    }
}
