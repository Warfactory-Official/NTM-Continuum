package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.api.energymk2.EnergyConversion;
import com.hbm.api.energymk2.IBatteryItem;
import com.hbm.blocks.machine.storage.ModBatteryBlocks;
import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.tileentity.machine.storage.TileEntityBatterySocket;
import dev.golem.core.Ids;
import dev.golem.core.gametest.GameTestHelpers;
import dev.golem.core.gametest.GameTests;
import dev.golem.core.info.BlockInfo;
import dev.golem.core.world.EnergyCompat;
import dev.golem.core.world.EnergyView;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

/**
 * GitHub issue 266: Energy Control's cards ask a block for its energy without naming a face. An HBM machine answers
 * with its buffer in FE, read only, at its core and at its cells. Overlays (Jade) keep showing only HBM's own readout.
 */
public final class Gh266GameTests {

    private Gh266GameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function SIDELESS =
            TESTS.function("gh266_sideless_energy_reads_the_buffer", 20, 8, () -> Gh266GameTests::sideless);

    public static void init() {}

    private static void sideless(GameTestHelper helper) {
        if (!EnergyCompat.supported()) {
            helper.succeed();
            return;
        }
        BlockPos core = GameTests.paddedCentre(8, 1);
        FoldedTestSupport.assemble(helper, ModBatteryBlocks.machine_battery_socket.get(), core);
        TileEntityBatterySocket socket = GameTestHelpers.blockEntity(helper, core, TileEntityBatterySocket.class);
        Item niobium = BuiltInRegistries.ITEM.getValue(Ids.of(Constants.MOD_ID, "capacitor_niobium"));
        ItemStack stack = new ItemStack(niobium);
        ((IBatteryItem) niobium).setCharge(stack, ((IBatteryItem) niobium).getMaxCharge(stack) / 2);
        socket.inventory.setStackInSlot(0, stack);
        socket.setChanged();
        helper.setBlock(core.above(4), Blocks.STONE);
        helper.setBlock(core.above(5), Blocks.FURNACE);

        helper.runAfterDelay(2, () -> {
            long power = socket.getPower();
            helper.assertTrue(power > 0L, "the socket holds no charge to read");
            BlockPos at = helper.absolutePos(core);
            EnergyView view = EnergyCompat.find(helper.getLevel(), at, null);
            helper.assertTrue(view != null, "a side-less query finds no energy at the socket");
            helper.assertTrue(view.amount() == EnergyConversion.feFromHe(power)
                            && view.capacity() == EnergyConversion.feFromHe(socket.getMaxPower()),
                    "side-less view reads " + view.amount() + "/" + view.capacity() + " FE for " + power + "/"
                            + socket.getMaxPower() + " HE");
            helper.assertTrue(view.insertable() == 0L && view.extractable() == 0L
                    && view.insert(1_000L) == 0L && view.extract(1_000L) == 0L, "the side-less view moves energy");
            helper.assertTrue(socket.getPower() == power, "a side-less insert or extract changed the buffer");

            BlockPos cell = null;
            for (Direction dir : Direction.values()) {
                BlockPos next = at.relative(dir);
                if (MultiblockSurface.isFoldedCell(helper.getLevel().getBlockState(next))) cell = next;
            }
            helper.assertTrue(cell != null, "the socket has no cell next to its core");
            EnergyView fromCell = EnergyCompat.find(helper.getLevel(), cell, null);
            helper.assertTrue(fromCell != null && fromCell.amount() == view.amount(),
                    "a side-less query at a cell does not read the socket's buffer");
            helper.assertTrue(EnergyCompat.find(helper.getLevel(), helper.absolutePos(core.above(4)), null) == null,
                    "a plain block answers a side-less energy query");
            helper.assertTrue(BlockInfo.ownsEnergy(socket), "overlays would draw a generic FE bar on the socket");
            helper.assertTrue(!BlockInfo.ownsEnergy(helper.getLevel().getBlockEntity(helper.absolutePos(core.above(5)))),
                    "a vanilla furnace claims an HBM energy readout");
            helper.succeed();
        });
    }
}
