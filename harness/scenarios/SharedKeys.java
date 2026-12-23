import dev.golem.harness.api.Client;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * Vanilla binds that share a key with one of HBM's: Sneak (the dash) and Sprint (the copy tool's Ctrl). On 1.20.1 and
 * 1.21.1 Fabric vanilla gives a key to one bind only, and with JEI in the game, which binds left Shift too, Sneak lost it.
 * With "Sneak: Toggle" one press must arrive exactly once, or it undoes itself.
 */
public final class SharedKeys implements Scenario {

    @Override
    public void run(Client c) throws Exception {
        Fixtures.platform(c, 0, 100, 0, 30);
        c.cmd("gamemode survival");

        c.keyDown("key.sneak");
        c.waitUntil("holding Sneak sneaks", 3_000L, () -> state(c, "sneaking"));
        c.keyUp("key.sneak");
        c.waitUntil("letting go of Sneak stops it", 3_000L, () -> !state(c, "sneaking"));

        c.keyDown("key.sprint");
        c.keyDown("key.forward");
        c.waitUntil("Sprint and Forward sprint", 3_000L, () -> state(c, "sprinting"));
        c.releaseAll();
        c.waitUntil("letting go stops the sprint", 3_000L, () -> !state(c, "sprinting"));

        c.setOption("toggle_sneak", "true");
        c.key("key.sneak", 2);
        c.waitUntil("one press of a toggled Sneak sneaks", 3_000L, () -> state(c, "sneaking"));
        c.waitTicks(10);
        c.waitUntil("and it stays on", 0L, () -> state(c, "sneaking"));
        c.key("key.sneak", 2);
        c.waitUntil("a second press stops it", 3_000L, () -> !state(c, "sneaking"));
    }

    private static boolean state(Client c, String key) {
        return c.player().get(key).getAsBoolean();
    }
}
