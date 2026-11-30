package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.blocks.ModDroneBlocks;
import com.hbm.blocks.ModFluidNetBlocks;
import com.hbm.blocks.machine.ModMachineBlocks;
import com.hbm.inventory.container.ContainerBarrel;
import com.hbm.inventory.container.ContainerMixer;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ModBatteryItems;
import com.hbm.items.ModUpgradeItems;
import com.hbm.items.ModUtilityToolItems;
import com.hbm.items.machine.ItemBatteryPack.EnumBatteryPack;
import com.hbm.tileentity.machine.TileEntityMachineMixer;
import com.hbm.tileentity.machine.storage.TileEntityBarrel;
import com.hbm.tileentity.network.TileEntityDroneCrate;
import dev.golem.core.gametest.GameTestHelpers;
import dev.golem.core.gametest.GameTests;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/** Shift-click into the barrel and mixer asks each slot, as 1.7's {@code ContainerBase}; drone crate fluids in item mode. */
public final class ShiftClickFluidMachineGameTests {

    private ShiftClickFluidMachineGameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function BARREL =
            TESTS.function("shift_click_barrel_routes_by_slot", 40, () -> ShiftClickFluidMachineGameTests::barrel);
    public static final GameTests.Function MIXER =
            TESTS.function("shift_click_mixer_routes_by_slot", 40, () -> ShiftClickFluidMachineGameTests::mixer);
    public static final GameTests.Function CRATE =
            TESTS.function("drone_crate_moves_fluid_in_item_mode", 80, () -> ShiftClickFluidMachineGameTests::crate);

    public static void init() {}

    private static void barrel(GameTestHelper helper) {
        helper.setBlock(new BlockPos(1, 2, 1), ModFluidNetBlocks.barrel_steel.get().defaultBlockState());
        TileEntityBarrel barrel = GameTestHelpers.blockEntity(helper, new BlockPos(1, 2, 1), TileEntityBarrel.class);
        Player player = GameTestHelpers.mockPlayer(helper, GameType.SURVIVAL);
        ContainerBarrel menu = new ContainerBarrel(0, player.getInventory(), barrel);
        int inv = ContainerBarrel.MACHINE_SLOTS;
        player.getInventory().setItem(9, new ItemStack(ModUtilityToolItems.fluid_identifier_multi.get()));
        player.getInventory().setItem(10, new ItemStack(Items.COBBLESTONE, 3));
        menu.quickMoveStack(player, inv);
        menu.quickMoveStack(player, inv + 1);
        helper.assertTrue(barrel.getItem(0).is(ModUtilityToolItems.fluid_identifier_multi.get()), "the identifier did not reach slot 0");
        helper.assertTrue(barrel.getItem(2).is(Items.COBBLESTONE), "the first bay did not take a plain item: " + barrel.getItem(2));
        helper.assertTrue(barrel.getItem(1).isEmpty() && barrel.getItem(3).isEmpty() && barrel.getItem(5).isEmpty(),
                "shift-click filled an output slot");
        helper.assertFalse(barrel.canInsertItem(2, new ItemStack(Items.COBBLESTONE)), "automation may put a plain item in the bay");
        helper.succeed();
    }

    private static void mixer(GameTestHelper helper) {
        helper.setBlock(new BlockPos(2, 1, 2), ModMachineBlocks.machine_mixer.get().defaultBlockState());
        TileEntityMachineMixer mixer = GameTestHelpers.blockEntity(helper, new BlockPos(2, 1, 2), TileEntityMachineMixer.class);
        Player player = GameTestHelpers.mockPlayer(helper, GameType.SURVIVAL);
        ContainerMixer menu = new ContainerMixer(0, player.getInventory(), mixer);
        int inv = ContainerMixer.MACHINE_SLOTS;
        player.getInventory().setItem(9, new ItemStack(ModUpgradeItems.upgrade_speed_1.get()));
        player.getInventory().setItem(10, new ItemStack(ModBatteryItems.PACKS.get(EnumBatteryPack.BATTERY_REDSTONE).get()));
        player.getInventory().setItem(11, new ItemStack(Items.STICK));
        menu.quickMoveStack(player, inv);
        menu.quickMoveStack(player, inv + 1);
        menu.quickMoveStack(player, inv + 2);
        helper.assertTrue(mixer.getItem(3).is(ModUpgradeItems.upgrade_speed_1.get()), "the upgrade did not reach slot 3");
        helper.assertTrue(!mixer.getItem(0).isEmpty(), "the battery did not reach slot 0");
        helper.assertTrue(player.getInventory().getItem(11).is(Items.STICK), "the mixer took an item no slot accepts");
        helper.succeed();
    }

    private static void crate(GameTestHelper helper) {
        helper.setBlock(new BlockPos(1, 2, 1), ModDroneBlocks.DRONE_CRATE.get().defaultBlockState());
        TileEntityDroneCrate crate = GameTestHelpers.blockEntity(helper, new BlockPos(1, 2, 1), TileEntityDroneCrate.class);
        crate.itemType = true;
        crate.sendingMode = false;
        crate.tank.setTankTypeByIdentifier(Fluids.SULFURIC_ACID);
        crate.tank.setFill(4_000);
        helper.setBlock(new BlockPos(2, 2, 1), ModFluidNetBlocks.barrel_steel.get().defaultBlockState());
        TileEntityBarrel barrel = GameTestHelpers.blockEntity(helper, new BlockPos(2, 2, 1), TileEntityBarrel.class);
        barrel.tank.setTankType(Fluids.SULFURIC_ACID);
        barrel.mode = TileEntityBarrel.MODE_RECEIVE;
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(barrel.tank.getFill() > 0, "an item-mode receiving crate kept its fluid: " + crate.tank.getFill() + " mB");
            helper.succeed();
        });
    }
}
