package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.blocks.ModFluidNetBlocks;
import com.hbm.gametest.ForeignFluidFixture.Tank;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.tileentity.machine.storage.TileEntityBarrel;
import com.hbm.tileentity.network.TileEntityFluidDuctNT;
import dev.golem.core.gametest.GameTests;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;

/** Another mod's fluid tank on HBM ducts: it feeds what takes, fills from what gives, and evens out with buffers. */
public final class ForeignTankGameTests {

    /** Long enough for every machine to build its ports and the levels to settle. */
    private static final int SETTLE = 40;
    private static final int Y = 2;
    private static final short RECEIVE = 0, BUFFER = 1, SEND = 2;

    private ForeignTankGameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function FEEDS =
            TESTS.function("foreign_tank_feeds_ducts", 200, 8, () -> ForeignTankGameTests::feeds);
    public static final GameTests.Function FILLS =
            TESTS.function("foreign_tank_fills_from_ducts", 200, 8, () -> ForeignTankGameTests::fills);
    public static final GameTests.Function LEVELS =
            TESTS.function("foreign_tank_levels_with_buffer", 200, 8, () -> ForeignTankGameTests::levels);
    public static final GameTests.Function PAIR =
            TESTS.function("foreign_tanks_level_through_ducts", 200, 8, () -> ForeignTankGameTests::pair);
    public static final GameTests.Function TWO_FACES =
            TESTS.function("foreign_tank_on_two_ducts_counts_once", 200, 8, () -> ForeignTankGameTests::twoFaces);
    public static final GameTests.Function ONE_WAY =
            TESTS.function("foreign_machine_tanks_keep_their_role", 200, 8, () -> ForeignTankGameTests::oneWay);
    public static final GameTests.Function TUNNEL =
            TESTS.function("foreign_view_of_a_barrel_on_its_own_net", 200, 8, () -> ForeignTankGameTests::tunnel);
    public static final GameTests.Function REFUSED =
            TESTS.function("foreign_tank_refused_fluid_is_kept", 200, 8, () -> ForeignTankGameTests::refused);

    public static void init() {}

    /** The reported case: a full tank, ducts, an HBM barrel that only takes. */
    private static void feeds(GameTestHelper helper) {
        Tank tank = tank(helper, 1, 3, 16_000, 5_000, true, true);
        ducts(helper, 2, 3, 3, 3);
        TileEntityBarrel barrel = barrel(helper, 4, 3, RECEIVE, 0);
        helper.runAfterDelay(SETTLE, () -> {
            expect(helper, tank, 0);
            expect(helper, barrel, 5_000);
            helper.succeed();
        });
    }

    private static void fills(GameTestHelper helper) {
        Tank tank = tank(helper, 1, 3, 16_000, 1_000, true, true);
        ducts(helper, 2, 3, 3, 3);
        TileEntityBarrel barrel = barrel(helper, 4, 3, SEND, 5_000);
        helper.runAfterDelay(SETTLE, () -> {
            expect(helper, tank, 6_000);
            expect(helper, barrel, 0);
            helper.succeed();
        });
    }

    /** Two buffers of one size share the water, then nothing moves any more. */
    private static void levels(GameTestHelper helper) {
        Tank tank = tank(helper, 1, 3, 16_000, 8_000, true, true);
        ducts(helper, 2, 3, 3, 3);
        TileEntityBarrel barrel = barrel(helper, 4, 3, BUFFER, 0);
        helper.runAfterDelay(SETTLE, () -> {
            expect(helper, tank, 4_000);
            expect(helper, barrel, 4_000);
            int moves = tank.moves;
            helper.runAfterDelay(10, () -> {
                helper.assertTrue(tank.moves == moves, "level tanks still trade: " + (tank.moves - moves) + " moves in 10 ticks");
                helper.succeed();
            });
        });
    }

    private static void pair(GameTestHelper helper) {
        Tank full = tank(helper, 1, 3, 16_000, 8_000, true, true);
        ducts(helper, 2, 3, 3, 3);
        Tank empty = tank(helper, 4, 3, 16_000, 0, true, true);
        helper.runAfterDelay(SETTLE, () -> {
            expect(helper, full, 4_000);
            expect(helper, empty, 4_000);
            int moves = full.moves + empty.moves;
            helper.runAfterDelay(10, () -> {
                helper.assertTrue(full.moves + empty.moves == moves, "level tanks still trade");
                helper.succeed();
            });
        });
    }

    /** The tank touches the run on two sides, and each side offers all of it. */
    private static void twoFaces(GameTestHelper helper) {
        Tank tank = tank(helper, 3, 3, 16_000, 5_000, true, true);
        ducts(helper, 2, 3, 2, 2, 3, 2);
        TileEntityBarrel barrel = barrel(helper, 1, 3, RECEIVE, 0);
        helper.runAfterDelay(SETTLE, () -> {
            expect(helper, tank, 0);
            expect(helper, barrel, 5_000);
            helper.succeed();
        });
    }

    /** A machine's input is never drained, and its output reaches a buffer without taking anything back. */
    private static void oneWay(GameTestHelper helper) {
        Tank input = tank(helper, 1, 1, 4_000, 2_000, true, false);
        ducts(helper, 2, 1, 3, 1);
        TileEntityBarrel dry = barrel(helper, 4, 1, RECEIVE, 0);
        Tank output = tank(helper, 1, 4, 3_000, 3_000, false, true);
        ducts(helper, 2, 4, 3, 4);
        TileEntityBarrel buffer = barrel(helper, 4, 4, BUFFER, 0);
        helper.runAfterDelay(SETTLE, () -> {
            expect(helper, input, 2_000);
            expect(helper, dry, 0);
            expect(helper, output, 0);
            expect(helper, buffer, 3_000);
            helper.succeed();
        });
    }

    /** A tunnel to the giving barrel stands on the barrel's own run, so one tank is on the net twice. */
    private static void tunnel(GameTestHelper helper) {
        TileEntityBarrel source = barrel(helper, 1, 3, SEND, 5_000);
        ducts(helper, 2, 3, 3, 3);
        ForeignFluidFixture.tunnel(helper.getLevel(), helper.absolutePos(new BlockPos(2, Y, 4)), source.getBlockPos(), Direction.UP);
        TileEntityBarrel sink = barrel(helper, 4, 3, RECEIVE, 0);
        helper.runAfterDelay(SETTLE, () -> {
            expect(helper, source, 0);
            expect(helper, sink, 5_000);
            helper.succeed();
        });
    }

    /**
     * A small input on two sides of the run asks for its room twice, and the source takes nothing back. What was drawn
     * for the second side waits and arrives once there is room.
     */
    private static void refused(GameTestHelper helper) {
        Tank source = tank(helper, 1, 3, 2_000, 2_000, false, true);
        ducts(helper, 2, 3, 2, 2, 3, 2);
        Tank sink = tank(helper, 3, 3, 500, 0, true, false);
        helper.runAfterDelay(SETTLE, () -> {
            expect(helper, sink, 500);
            sink.capacity = 16_000;
            helper.runAfterDelay(10, () -> {
                expect(helper, source, 0);
                expect(helper, sink, 2_000);
                helper.succeed();
            });
        });
    }

    private static Tank tank(GameTestHelper helper, int x, int z, long capacity, long amount, boolean takes, boolean gives) {
        return ForeignFluidFixture.place(helper.getLevel(), helper.absolutePos(new BlockPos(x, Y, z)), capacity, amount, takes, gives);
    }

    /** Water ducts at each {@code x, z} pair. */
    private static void ducts(GameTestHelper helper, int... at) {
        for (int i = 0; i < at.length; i += 2) {
            BlockPos pos = helper.absolutePos(new BlockPos(at[i], Y, at[i + 1]));
            helper.getLevel().setBlock(pos, ModFluidNetBlocks.fluid_duct_neo.get().defaultBlockState(), 3);
            ((TileEntityFluidDuctNT) helper.getLevel().getBlockEntity(pos)).setFluidType(Fluids.WATER);
        }
    }

    private static TileEntityBarrel barrel(GameTestHelper helper, int x, int z, short mode, int fill) {
        BlockPos pos = helper.absolutePos(new BlockPos(x, Y, z));
        helper.getLevel().setBlock(pos, ModFluidNetBlocks.barrel_steel.get().defaultBlockState(), 3);
        TileEntityBarrel barrel = (TileEntityBarrel) helper.getLevel().getBlockEntity(pos);
        barrel.tank.setTankType(Fluids.WATER);
        barrel.tank.setFill(fill);
        barrel.mode = mode;
        return barrel;
    }

    private static void expect(GameTestHelper helper, Tank tank, long amount) {
        helper.assertTrue(tank.amount == amount, "the other mod's tank holds " + tank.amount + " mB, expected " + amount);
    }

    private static void expect(GameTestHelper helper, TileEntityBarrel barrel, int amount) {
        helper.assertTrue(barrel.tank.getFill() == amount, "the barrel holds " + barrel.tank.getFill() + " mB, expected " + amount);
    }
}
