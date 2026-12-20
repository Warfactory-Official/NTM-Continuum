package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.blocks.ModConveyorBlocks;
import com.hbm.blocks.ModDroneBlocks;
import com.hbm.blocks.ModFluidNetBlocks;
import com.hbm.blocks.ModPneumaticBlocks;
import com.hbm.blocks.ModProductionBlocks;
import com.hbm.blocks.machine.ModMachineBlocks;
import com.hbm.entity.cart.EntityMinecartDestroyer;
import com.hbm.inventory.container.MenuCartDestroyer;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.tileentity.machine.TileEntityMachineBattery;
import com.hbm.tileentity.machine.oil.TileEntityMachineFrackingTower;
import com.hbm.tileentity.machine.storage.TileEntityBarrel;
import com.hbm.tileentity.network.TileEntityFluidDuctNT;
import com.hbm.tileentity.network.pneumatic.TileEntityPneumoTube;
import dev.golem.core.gametest.GameTestHelpers;
import dev.golem.core.gametest.GameTests;
import dev.golem.core.gui.CompatContainerMenu.ClickAction;
import dev.golem.core.gui.Menus;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** GitHub issues 301 (filter slots hold one item) and 302 (the fracking tower works through its core's four sides). */
public final class Gh301To302GameTests {

    private Gh301To302GameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function PATTERN_SLOTS =
            TESTS.function("gh301_pattern_slots_hold_one_item", 20, 8, () -> Gh301To302GameTests::patternSlots);
    public static final GameTests.Function TOWER_NORTH =
            TESTS.function("gh302_fracking_tower_ports_north", 80, 12, () -> helper -> towerPorts(helper, Direction.NORTH));
    public static final GameTests.Function TOWER_EAST =
            TESTS.function("gh302_fracking_tower_ports_east", 80, 12, () -> helper -> towerPorts(helper, Direction.EAST));

    public static void init() {}

    private static final int HELD = 37;

    public static void patternSlots(GameTestHelper helper) {
        Map<Block, Integer> expected = new LinkedHashMap<>();
        expected.put(ModPneumaticBlocks.PNEUMATIC_TUBE.get(), 1);
        expected.put(ModPneumaticBlocks.PNEUMATIC_STORAGE_MONO.get(), 1);
        expected.put(ModConveyorBlocks.CRANE_ROUTER.get(), 1);
        expected.put(ModConveyorBlocks.CRANE_EXTRACTOR.get(), 1);
        expected.put(ModConveyorBlocks.CRANE_GRABBER.get(), 1);
        expected.put(ModDroneBlocks.DRONE_CRATE_REQUESTER.get(), 1);
        expected.put(ModProductionBlocks.MACHINE_AUTOCRAFTER.get(), 1);
        // the exporter's count is the amount it asks for
        expected.put(ModPneumaticBlocks.PNEUMATIC_STORAGE_EXPORTER.get(), HELD);

        Player player = GameTestHelpers.mockPlayer(helper, GameType.SURVIVAL);
        BlockPos at = new BlockPos(2, 1, 2);
        expected.forEach((block, count) -> {
            helper.setBlock(at, block.defaultBlockState());
            var entity = helper.getLevel().getBlockEntity(helper.absolutePos(at));
            AbstractContainerMenu menu = ((MenuProvider) entity).createMenu(1, player.getInventory(), player);
            expectCount(helper, menu, player, block.toString(), count);
            if (entity instanceof TileEntityPneumoTube tube) {
                helper.assertTrue(tube.matchesFilter(new ItemStack(Items.IRON_INGOT, 5)) && !tube.matchesFilter(new ItemStack(Items.DIRT)),
                        "a tube filter matches its item in any amount");
            }
            expectCleared(helper, menu, player, block.toString());
            helper.setBlock(at, Blocks.AIR);
        });
        expectCount(helper, new MenuCartDestroyer(1, player.getInventory(), new SimpleContainer(EntityMinecartDestroyer.FILTER_SLOTS)),
                player, "cart destroyer", 1);
        helper.succeed();
    }

    private static void expectCleared(GameTestHelper helper, AbstractContainerMenu menu, Player player, String what) {
        menu.setCarried(ItemStack.EMPTY);
        Menus.click(menu, 0, 0, ClickAction.PICKUP, player);
        helper.assertTrue(menu.getSlot(0).getItem().isEmpty(), what + " filter clears with an empty cursor");
    }

    private static void expectCount(GameTestHelper helper, AbstractContainerMenu menu, Player player, String what, int count) {
        menu.setCarried(new ItemStack(Items.IRON_INGOT, HELD));
        Menus.click(menu, 0, 0, ClickAction.PICKUP, player);
        ItemStack shown = menu.getSlot(0).getItem();
        helper.assertTrue(shown.is(Items.IRON_INGOT) && shown.getCount() == count, what + " filter shows " + shown + ", not " + count);
        helper.assertTrue(menu.getCarried().getCount() == HELD, what + " took from the carried stack");
    }

    /** Cable on the west, fracking solution from the north, oil to the south, gas to the east, whichever way it faces. */
    private static void towerPorts(GameTestHelper helper, Direction facing) {
        BlockPos core = new BlockPos(6, 2, 6);
        helper.setBlock(core.below(), Blocks.BEDROCK);
        FoldedTestSupport.assemble(helper, ModMachineBlocks.machine_fracking_tower.get(), core, facing);
        TileEntityMachineFrackingTower tower = GameTestHelpers.blockEntity(helper, core, TileEntityMachineFrackingTower.class);
        tower.tanks[0].setFill(8_000);
        tower.tanks[1].setFill(8_000);

        helper.setBlock(core.west(), ModMachineBlocks.red_cable.get());
        TileEntityMachineBattery battery = PortedBattery.place(helper.getLevel(), helper.absolutePos(core.west(2)));
        battery.redLow = battery.redHigh = (short) TileEntityMachineBattery.MODE_OUTPUT;
        battery.power = TileEntityMachineBattery.MAX_POWER;
        barrel(helper, core, Direction.NORTH, Fluids.FRACKSOL, TileEntityBarrel.MODE_SEND).tank.setFill(8_000);
        TileEntityBarrel oil = barrel(helper, core, Direction.SOUTH, Fluids.OIL, TileEntityBarrel.MODE_RECEIVE);
        TileEntityBarrel gas = barrel(helper, core, Direction.EAST, Fluids.GAS, TileEntityBarrel.MODE_RECEIVE);

        helper.runAfterDelay(60, () -> {
            helper.assertTrue(battery.power < TileEntityMachineBattery.MAX_POWER, "the cable on the west feeds the tower");
            helper.assertTrue(tower.tanks[2].getFill() > 0, "fracking solution enters from the north");
            helper.assertTrue(oil.tank.getFill() > 0, "oil leaves to the south");
            helper.assertTrue(gas.tank.getFill() > 0, "gas leaves to the east");
            helper.succeed();
        });
    }

    private static TileEntityBarrel barrel(GameTestHelper helper, BlockPos core, Direction side, FluidType fluid, int mode) {
        helper.setBlock(core.relative(side), ModFluidNetBlocks.fluid_duct_neo.get());
        GameTestHelpers.blockEntity(helper, core.relative(side), TileEntityFluidDuctNT.class).setFluidType(fluid);
        BlockPos at = core.relative(side, 2);
        helper.setBlock(at, ModFluidNetBlocks.barrel_steel.get());
        TileEntityBarrel barrel = GameTestHelpers.blockEntity(helper, at, TileEntityBarrel.class);
        barrel.tank.setTankType(fluid);
        barrel.setMode(mode);
        return barrel;
    }
}
