package com.hbm.gametest.computer;

import com.hbm.Constants;
import com.hbm.blocks.ModProductionBlocks;
import com.hbm.blocks.machine.ModMachineBlocks;
import com.hbm.blocks.machine.rbmk.ModRBMKBlocks;
import com.hbm.blocks.multiblock.BlockMultiblockCore;
import com.hbm.compat.computer.Peripherals;
import com.hbm.gametest.FoldedTestSupport;
import com.hbm.tileentity.machine.TileEntityMicrowave;
import com.hbm.tileentity.machine.TileEntityRadSensor;
import com.hbm.tileentity.machine.TileEntityReactorZirnox;
import com.hbm.tileentity.machine.rbmk.BlockEntityRBMKBoiler;
import com.hbm.tileentity.machine.rbmk.RBMKDials;
import dev.golem.core.computer.Computers;
import dev.golem.core.dejson.BlockStates;
import dev.golem.core.gametest.GameTestHelpers;
import dev.golem.core.gametest.GameTests;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;

/**
 * HBM's components on OpenComputers: Rebooted, reached the way OC reaches them: an OC cable or Adapter placed next to
 * the machine joins it to OC's network, and calls go through OC's own callback path. Registered only with OC loaded.
 */
public final class OpenComputersGameTests {

    private OpenComputersGameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);

    private static final int ZIRNOX_PADDING = 10;

    public static final GameTests.Function CABLE_GEIGER = TESTS.function(
            "oc_cable_geiger", 60, () -> OpenComputersGameTests::cableGeiger);
    public static final GameTests.Function CABLE_MICROWAVE = TESTS.function(
            "oc_cable_microwave", 60, () -> OpenComputersGameTests::cableMicrowave);
    public static final GameTests.Function CABLE_RAD_SENSOR = TESTS.function(
            "oc_cable_rad_sensor", 60, () -> OpenComputersGameTests::cableRadSensor);
    public static final GameTests.Function ADAPTER_GEIGER = TESTS.function(
            "oc_adapter_geiger", 60, () -> OpenComputersGameTests::adapterGeiger);
    public static final GameTests.Function CABLE_ZIRNOX = TESTS.function(
            "oc_cable_zirnox", 60, ZIRNOX_PADDING, () -> OpenComputersGameTests::cableZirnox);
    public static final GameTests.Function CABLE_RBMK_BOILER = TESTS.function(
            "oc_cable_rbmk_boiler", 60, 5, () -> OpenComputersGameTests::cableRbmkBoiler);
    public static final GameTests.Function CABLE_ADDON = TESTS.function(
            "oc_cable_addon_component", 60, 5, () -> OpenComputersGameTests::cableAddon);

    static {
        AddonComponent.register();
    }

    private static final BlockPos MACHINE = new BlockPos(1, 1, 1);
    private static final BlockPos NEXT = new BlockPos(2, 1, 1);

    private static void cableGeiger(GameTestHelper helper) {
        helper.setBlock(MACHINE, ModMachineBlocks.geiger.get().defaultBlockState());
        helper.setBlock(NEXT, oc("cable").defaultBlockState());
        helper.runAfterDelay(10, () -> {
            expectReached(helper, "ntm_geiger");
            Object[] rads = call(helper, "ntm_geiger", "getRads");
            helper.assertTrue(PeripheralTestSupport.number(helper, rads, 0) >= 0.0D, "getRads " + Arrays.toString(rads));
            helper.succeed();
        });
    }

    private static void cableMicrowave(GameTestHelper helper) {
        helper.setBlock(MACHINE, ModProductionBlocks.MACHINE_MICROWAVE.get().defaultBlockState());
        helper.setBlock(NEXT, oc("cable").defaultBlockState());
        helper.runAfterDelay(10, () -> {
            helper.assertTrue("This is a testing device for everything OC.".equals(call(helper, "microwave", "test")[0]),
                    "test()");
            call(helper, "microwave", "variableset", 3.7D);
            TileEntityMicrowave be = GameTestHelpers.blockEntity(helper, MACHINE, TileEntityMicrowave.class);
            helper.assertTrue(be.speed == 3, "variableset(3.7) left speed " + be.speed);
            try {
                call(helper, "microwave", "variableset", "fast");
                helper.fail("variableset(\"fast\") was accepted");
            } catch (IllegalArgumentException e) {
                helper.assertTrue("bad argument #1 (number expected, got string)".equals(e.getMessage()),
                        "bad argument message " + e.getMessage());
            }
            helper.succeed();
        });
    }

    private static void cableRadSensor(GameTestHelper helper) {
        helper.setBlock(MACHINE, ModMachineBlocks.radsensor.get().defaultBlockState());
        helper.setBlock(NEXT, oc("cable").defaultBlockState());
        TileEntityRadSensor be = GameTestHelpers.blockEntity(helper, MACHINE, TileEntityRadSensor.class);
        be.recievedDose = 100;
        helper.runAfterDelay(10, () -> {
            expectReached(helper, "radsensor");
            double dose = PeripheralTestSupport.number(helper, call(helper, "radsensor", "getDose"), 0);
            helper.assertTrue(dose >= 100, "getDose " + dose + ", expected at least 100");
            Object[] rads = call(helper, "radsensor", "getRads");
            helper.assertTrue(PeripheralTestSupport.number(helper, rads, 0) >= 0.0D, "getRads " + Arrays.toString(rads));
            call(helper, "radsensor", "resetDose");
            helper.assertTrue(be.recievedDose == 0, "resetDose left " + be.recievedDose);
            helper.succeed();
        });
    }

    private static void adapterGeiger(GameTestHelper helper) {
        helper.setBlock(MACHINE, ModMachineBlocks.geiger.get().defaultBlockState());
        helper.setBlock(NEXT, oc("adapter").defaultBlockState());
        helper.runAfterDelay(10, () -> {
            expectReached(helper, "ntm_geiger");
            helper.assertTrue(call(helper, "ntm_geiger", "getRads")[0] instanceof Number, "getRads through the adapter");
            helper.succeed();
        });
    }

    /** 1.7 proxies a ZIRNOX's flank ports to OC; a plain cell of the same machine stays dark. */
    private static void cableZirnox(GameTestHelper helper) {
        BlockPos core = GameTests.paddedCentre(ZIRNOX_PADDING, 1);
        Block block = ModMachineBlocks.machine_zirnox.get();
        helper.setBlock(core, block.defaultBlockState().setValue(BlockMultiblockCore.FACING, Direction.NORTH));
        ((BlockMultiblockCore) block).fillSpace(helper.getLevel(), helper.absolutePos(core), Direction.NORTH);
        int flank = Peripherals.isProxyCell(helper.getLevel(), helper.absolutePos(core.offset(2, 1, 0))) ? 1 : -1;
        helper.assertTrue(Peripherals.isProxyCell(helper.getLevel(), helper.absolutePos(core.offset(2 * flank, 1, 0))),
                "no ZIRNOX port on either flank at y+1");
        BlockPos port = core.offset(3 * flank, 1, 0);
        BlockPos plain = core.offset(0, 1, -3);
        helper.setBlock(port, oc("cable").defaultBlockState());
        helper.setBlock(plain, oc("cable").defaultBlockState());
        TileEntityReactorZirnox be = GameTestHelpers.blockEntity(helper, core, TileEntityReactorZirnox.class);
        be.water.setFill(1234);
        helper.runAfterDelay(10, () -> {
            expectReached(helper, port, "zirnox_reactor");
            List<String> dark = Computers.openComputersReach(helper.getLevel(), helper.absolutePos(plain));
            helper.assertTrue(!dark.contains("zirnox_reactor"), "a plain ZIRNOX cell reached " + dark);
            Object[] water = call(helper, port, "zirnox_reactor", "getWater");
            helper.assertTrue(PeripheralTestSupport.number(helper, water, 0) == 1234, "getWater " + Arrays.toString(water));
            call(helper, port, "zirnox_reactor", "setActive", true);
            helper.assertTrue(be.isOn, "setActive(true) through the cable");
            helper.succeed();
        });
    }

    /** 1.7 promotes an RBMK column's top block alone to an OC proxy. */
    private static void cableRbmkBoiler(GameTestHelper helper) {
        Block block = ModRBMKBlocks.rbmk_boiler.get();
        helper.setBlock(MACHINE, block.defaultBlockState());
        block.setPlacedBy(helper.getLevel(), helper.absolutePos(MACHINE), block.defaultBlockState(),
                GameTestHelpers.mockPlayer(helper, GameType.SURVIVAL), new ItemStack(block));
        BlockPos above = MACHINE.above(RBMKDials.getColumnHeight(helper.getLevel()) + 1);
        helper.setBlock(above, oc("cable").defaultBlockState());
        BlockEntityRBMKBoiler be = GameTestHelpers.blockEntity(helper, MACHINE, BlockEntityRBMKBoiler.class);
        be.feed.setFill(1234);
        helper.runAfterDelay(10, () -> {
            expectReached(helper, above, "rbmk_boiler");
            Object[] water = call(helper, above, "rbmk_boiler", "getWater");
            helper.assertTrue(PeripheralTestSupport.number(helper, water, 0) == 1234, "getWater " + Arrays.toString(water));
            helper.succeed();
        });
    }

    /** Another mod's component on a multiblock, through a cable at a port cell and one at a plain cell. */
    private static void cableAddon(GameTestHelper helper) {
        BlockPos core = GameTests.paddedCentre(5, 1);
        FoldedTestSupport.assemble(helper, ModMachineBlocks.machine_chemical_plant.get(), core);
        BlockPos port = core.offset(2, 0, 0);
        BlockPos plain = core.offset(-2, 2, 0);
        helper.setBlock(port, oc("cable").defaultBlockState());
        helper.setBlock(plain, oc("cable").defaultBlockState());
        helper.runAfterDelay(10, () -> {
            expectReached(helper, port, AddonComponent.NAME);
            Object[] echoed = call(helper, port, AddonComponent.NAME, "echo", "a");
            helper.assertTrue(Arrays.equals(echoed, new Object[]{"a"}), "echo " + Arrays.toString(echoed));
            List<String> dark = Computers.openComputersReach(helper.getLevel(), helper.absolutePos(plain));
            helper.assertTrue(!dark.contains(AddonComponent.NAME), "a plain cell reached " + dark);
            helper.succeed();
        });
    }

    private static Block oc(String path) {
        Block block = BlockStates.block(Computers.OPENCOMPUTERS + ":" + path);
        if (block == null) throw new IllegalStateException("no block opencomputers:" + path);
        return block;
    }

    private static void expectReached(GameTestHelper helper, String name) {
        expectReached(helper, NEXT, name);
    }

    private static void expectReached(GameTestHelper helper, BlockPos from, String name) {
        List<String> reached = Computers.openComputersReach(helper.getLevel(), helper.absolutePos(from));
        helper.assertTrue(reached.contains(name), "OC reaches " + reached + ", expected " + name);
    }

    private static Object[] call(GameTestHelper helper, String component, String method, Object... arguments) {
        return call(helper, NEXT, component, method, arguments);
    }

    private static Object[] call(GameTestHelper helper, BlockPos from, String component, String method,
                                 Object... arguments) {
        try {
            Object[] result = Computers.openComputersCall(helper.getLevel(), helper.absolutePos(from), component,
                    method, arguments);
            return result == null ? new Object[0] : result;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException(component + "." + method + " threw " + e, e);
        }
    }
}
