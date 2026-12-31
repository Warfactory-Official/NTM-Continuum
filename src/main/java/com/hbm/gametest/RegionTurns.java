package com.hbm.gametest;

import dev.golem.core.world.Regions;
import net.minecraft.gametest.framework.GameTestHelper;

import java.util.function.BooleanSupplier;

/** For tests that count a machine's own ticks, which a region-parallel host may give out late. */
final class RegionTurns {

    private static final int LATE = 30;

    private RegionTurns() {}

    /** {@code done} only ends the wait early; the caller still asserts the outcome. */
    static void after(GameTestHelper helper, int ticks, BooleanSupplier done, Runnable then) {
        helper.runAfterDelay(ticks, () -> await(helper, Regions.hosted() ? LATE : 0, done, then));
    }

    private static void await(GameTestHelper helper, int left, BooleanSupplier done, Runnable then) {
        if (left == 0 || done.getAsBoolean()) then.run();
        else helper.runAfterDelay(1, () -> await(helper, left - 1, done, then));
    }

    /** Machine ticks since the last sample, from what they spent; a region-parallel host may fit several in between. */
    static int elapsed(GameTestHelper helper, long spent, long perTick) {
        int ticks = Regions.hosted() ? (int) (spent / perTick) : 1;
        helper.assertTrue(spent == ticks * perTick, "power per tick " + spent);
        return ticks;
    }

    /** Steps a test's model of a machine by one tick, or under a region-parallel host by up to four until it caught up. */
    static void replay(Runnable tick, BooleanSupplier behind) {
        int left = Regions.hosted() ? 4 : 1;
        do tick.run();
        while (--left > 0 && behind.getAsBoolean());
    }
}
