import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * GitHub issue 252: a Redstone-over-Radio controller goes on top of a Chicago pile control rod with a plain click, as in
 * 1.7, and its setrods/extendrods commands set the rod's extraction. The pile is built and drilled by hand.
 */
public final class Gh252PileControlRor implements Scenario {

    private static final int X = 1700, Y = 100, Z = 1700;
    private static final int TOP = Y + 5;

    private static void check(List<String> fails, boolean ok, String message) {
        if (!ok) fails.add(message);
    }

    @Override
    public void run(Client c) throws Exception {
        c.waitInWorld(120_000L);
        List<String> fails = new ArrayList<>();
        Fixtures.platform(c, X + 2, Y, Z + 2, 12);
        c.cmd("time set 6000");
        c.markLog();
        Fixtures.fill(c, X, Y + 1, Z, X + 4, TOP, Z + 4, "hbm:pile_brick");

        // the core is drilled into the centre of the north face, the control channel down from the top
        Fixtures.giveOnly(c, "hbm:hand_drill", 1);
        c.teleport(X + 2.5, Y + 1, Z - 2.5);
        c.waitTicks(2);
        c.lookAt(X + 2.5, Y + 3.5, Z + 0.01);
        Fixtures.waitForTarget(c, X + 2, Y + 3, Z);
        c.use(2);
        c.waitTicks(4);
        c.teleport(X + 4.5, TOP + 1, Z + 4.5);
        c.waitTicks(2);
        c.lookAt(X + 2.5, TOP + 0.99, Z + 2.5);
        Fixtures.waitForTarget(c, X + 2, TOP, Z + 2);
        c.use(2);
        c.waitTicks(4);
        String mouth = c.block(X + 2, TOP, Z + 2).toString();
        check(fails, mouth.contains("meta=7") || mouth.contains("\"meta\":\"7\""), "the control channel was drilled: " + mouth);

        JsonObject rod = Fixtures.placeOnTop(c, "hbm:pile_control", X + 2, TOP, Z + 2);
        check(fails, rod.toString().contains("pile_device"), "the control rod was placed: " + rod);

        // a plain click, no sneak, as the reporter and 1.7 do
        Fixtures.giveOnly(c, "hbm:radio_torch_controller", 1);
        c.teleport(X + 4.5, TOP + 1, Z + 2.5);
        c.waitTicks(2);
        c.lookAt(X + 2.5, TOP + 1.98, Z + 2.5);
        Fixtures.waitForTarget(c, X + 2, TOP + 1, Z + 2);
        c.use(2);
        c.waitTicks(4);
        JsonObject placed = c.block(X + 2, TOP + 2, Z + 2);
        System.out.println("[Gh252] on the control rod: " + placed);
        boolean onRod = placed.toString().contains("radio_torch_controller");
        check(fails, onRod, "the controller was not placed on the control rod: " + placed);
        Fixtures.setBlock(c, X + 7, TOP, Z - 2, "minecraft:glass");
        c.teleport(X + 7.5, TOP + 1, Z - 1.5);
        c.waitTicks(2);
        c.lookAt(X + 2.5, TOP + 1.5, Z + 2.5);
        c.waitTicks(5);
        c.screenshot("controller-on-rod");

        if (onRod) {
            c.cmd("data merge block " + (X + 2) + " " + (TOP + 2) + " " + (Z + 2) + " {channel:\"pile\"}");
            c.waitTicks(4);
            send(c, "pile", "setrods!50");
            c.waitTicks(50);
            String control = nbt(c, X + 2, TOP + 1, Z + 2);
            System.out.println("[Gh252] rod after setrods 50: " + control);
            check(fails, control.contains("targetLevel:0.5d"), "setrods 50 set the target: " + control);
            check(fails, control.contains("level:0.5d"), "the rod travelled to 50%: " + control);
            String core = nbt(c, X + 2, Y + 3, Z);
            check(fails, core.contains("control:0.5d"), "the pile's control channel took the rod's level: " + core);

            send(c, "pile", "extendrods!-20");
            c.waitTicks(30);
            control = nbt(c, X + 2, TOP + 1, Z + 2);
            System.out.println("[Gh252] rod after extendrods -20: " + control);
            check(fails, control.contains("targetLevel:0.3"), "extendrods -20 moved the target to 30%: " + control);
            c.screenshot("rod-at-30");
        }

        c.cmd("fill " + X + " " + (Y + 1) + " " + Z + " " + (X + 4) + " " + (TOP + 2) + " " + (Z + 4) + " minecraft:air");
        check(fails, c.logSinceMark("/(ERROR|FATAL)[]]").isEmpty(), "log clean since the mark");
        Expect.that(fails.isEmpty(), "issue 252: " + fails);
    }

    private static void send(Client c, String channel, String message) {
        JsonObject q = new JsonObject();
        JsonArray a = new JsonArray();
        a.add(channel);
        a.add(message);
        q.add("rtty", a);
        c.query("hbm_gapsc", q);
        c.waitTicks(6);
    }

    private static String nbt(Client c, int x, int y, int z) {
        return c.blockEntity(x, y, z).toString().replaceAll("\\s", "");
    }
}
