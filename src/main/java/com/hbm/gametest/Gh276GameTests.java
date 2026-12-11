package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.world.chunk.PendingDetonations;
import dev.golem.core.gametest.GameTests;
import dev.golem.core.world.Chunks;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;

/**
 * GitHub issue 276: a queued detonation fires from the server tick, never inside its chunk's load, and a stalled
 * crater's chunk work keeps to its tick budget while a far virgin claim still arrives.
 */
public final class Gh276GameTests {

    private Gh276GameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function NOT_IN_LOAD =
            TESTS.function("gh276_queued_detonation_waits_for_the_tick", 40, 8, () -> Gh276GameTests::notInLoad);
    public static final GameTests.Function PUMP =
            TESTS.function("gh276_run_pending_answers_claims_within_budget", 2400, 8, () -> Gh276GameTests::pump);

    private static final int CHUNK = 106_000;
    private static final long BUDGET_NS = 5_000_000L;
    private static final long SLACK_NS = 250_000_000L;

    public static void init() {}

    private static void notInLoad(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos target = new BlockPos(1_650_008, 64, 1_650_008);
        int chunkX = target.getX() >> 4;
        int chunkZ = target.getZ() >> 4;
        helper.assertTrue(level.getChunkSource().getChunkNow(chunkX, chunkZ) == null, "the target chunk started loaded");
        PendingDetonations.queue(level, target, UUID.randomUUID());
        level.getChunk(chunkX, chunkZ);
        helper.assertTrue(PendingDetonations.isPending(level, target), "the request fired inside the chunk's load");
        helper.runAfterDelay(2, () -> {
            helper.assertFalse(PendingDetonations.isPending(level, target), "the tick did not take the request");
            helper.succeed();
        });
    }

    private static void pump(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        helper.assertTrue(level.getChunkSource().getChunkNow(CHUNK, CHUNK) == null, "the target chunk started loaded");
        Chunks.claimForLoading(level, CHUNK, CHUNK);
        step(helper, level, 2390);
    }

    private static void step(GameTestHelper helper, ServerLevel level, int triesLeft) {
        long start = System.nanoTime();
        Chunks.runPending(level, start + BUDGET_NS);
        long took = System.nanoTime() - start;
        if (took > BUDGET_NS + SLACK_NS) {
            Chunks.releaseForLoading(level, CHUNK, CHUNK);
            helper.fail("runPending ran " + took / 1_000_000 + " ms past a 5 ms budget");
            return;
        }
        if (level.getChunkSource().getChunkNow(CHUNK, CHUNK) != null) {
            Chunks.releaseForLoading(level, CHUNK, CHUNK);
            helper.succeed();
            return;
        }
        if (triesLeft <= 0) {
            Chunks.releaseForLoading(level, CHUNK, CHUNK);
            helper.fail("the claimed chunk never arrived");
            return;
        }
        helper.runAfterDelay(1, () -> step(helper, level, triesLeft - 1));
    }
}
