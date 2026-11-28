package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.blocks.ModDroneBlocks;
import com.hbm.blocks.ModFluidNetBlocks;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.tileentity.machine.storage.TileEntityBarrel;
import com.hbm.tileentity.network.TileEntityDroneCrate;
import dev.golem.core.gametest.GameTestHelpers;
import dev.golem.core.gametest.GameTests;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;

/** GitHub issue 248: a fluid drone crate in receiving mode hands its tank to the network; a sending one takes from it. */
public final class Gh248GameTests {

    private Gh248GameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function UNLOADS =
            TESTS.function("gh248_receiving_fluid_crate_feeds_a_barrel", 80, () -> Gh248GameTests::unloads);
    public static final GameTests.Function LOADS =
            TESTS.function("gh248_sending_fluid_crate_takes_from_a_barrel", 80, () -> Gh248GameTests::loads);

    public static void init() {}

    private static void unloads(GameTestHelper helper) {
        TileEntityDroneCrate crate = crate(helper, false);
        crate.tank.setFill(4_000);
        TileEntityBarrel barrel = barrel(helper);
        barrel.mode = TileEntityBarrel.MODE_RECEIVE;
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(barrel.tank.getFill() > 0 && crate.tank.getFill() < 4_000,
                    "a receiving fluid crate kept its acid: crate " + crate.tank.getFill() + " mB, barrel "
                            + barrel.tank.getFill() + " mB");
            helper.succeed();
        });
    }

    private static void loads(GameTestHelper helper) {
        TileEntityDroneCrate crate = crate(helper, true);
        TileEntityBarrel barrel = barrel(helper);
        barrel.mode = TileEntityBarrel.MODE_SEND;
        barrel.tank.setFill(4_000);
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(crate.tank.getFill() > 0 && barrel.tank.getFill() < 4_000,
                    "a sending fluid crate took nothing: crate " + crate.tank.getFill() + " mB, barrel "
                            + barrel.tank.getFill() + " mB");
            helper.succeed();
        });
    }

    private static TileEntityDroneCrate crate(GameTestHelper helper, boolean sending) {
        BlockPos at = new BlockPos(1, 2, 1);
        helper.setBlock(at, ModDroneBlocks.DRONE_CRATE.get().defaultBlockState());
        TileEntityDroneCrate crate = GameTestHelpers.blockEntity(helper, at, TileEntityDroneCrate.class);
        crate.itemType = false;
        crate.sendingMode = sending;
        crate.tank.setTankTypeByIdentifier(Fluids.SULFURIC_ACID);
        return crate;
    }

    private static TileEntityBarrel barrel(GameTestHelper helper) {
        BlockPos at = new BlockPos(2, 2, 1);
        helper.setBlock(at, ModFluidNetBlocks.barrel_steel.get().defaultBlockState());
        TileEntityBarrel barrel = GameTestHelpers.blockEntity(helper, at, TileEntityBarrel.class);
        barrel.tank.setTankTypeByIdentifier(Fluids.SULFURIC_ACID);
        return barrel;
    }
}
