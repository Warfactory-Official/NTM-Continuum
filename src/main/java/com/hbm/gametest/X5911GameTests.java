package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.blocks.ModConveyorBlocks;
import com.hbm.blocks.ModFluidNetBlocks;
import com.hbm.handler.ArmorModHandler;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ModArmorItems;
import com.hbm.items.ModUtilityToolItems;
import com.hbm.items.armor.jetpack.JetpackModular;
import com.hbm.items.armor.jetpack.JetpackPart.EnumJetpackPart;
import com.hbm.tileentity.IControlReceiverFilter;
import com.hbm.tileentity.network.TileEntityCraneRouter;
import com.hbm.tileentity.network.TileEntityFluidDuctNT;
import dev.golem.core.gametest.GameTestHelpers;
import dev.golem.core.gametest.GameTests;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Crafted item data from a creative client must not crash a paste or pay out jetpack parts. */
public final class X5911GameTests {

    private X5911GameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function JETPACK_IN_CHESTPLATE =
            TESTS.function("x5911_jetpack_part_on_fitted_jetpack_pays_nothing", 20,
                    () -> X5911GameTests::jetpackInChestplate);
    public static final GameTests.Function ROUTER_NEGATIVE_INDEX =
            TESTS.function("x5911_copy_tool_negative_index_router", 20, () -> X5911GameTests::routerNegativeIndex);
    public static final GameTests.Function DUCT_NEGATIVE_INDEX =
            TESTS.function("x5911_copy_tool_negative_index_duct", 20, () -> X5911GameTests::ductNegativeIndex);

    public static void init() {}

    public static void jetpackInChestplate(GameTestHelper helper) {
        ServerPlayer player = GameTestHelpers.mockServerPlayerInLevel(helper);
        ItemStack jetpack = new ItemStack(ModArmorItems.jetpack_modular.get());
        JetpackModular.togglePart(jetpack, EnumJetpackPart.WINGS_BOMB, true);
        ItemStack chest = new ItemStack(Items.IRON_CHESTPLATE);
        ArmorModHandler.applyMod(chest, jetpack);
        player.setItemSlot(EquipmentSlot.CHEST, chest);

        JetpackModular.onCycleKeybind(player);
        ItemStack installed = ArmorModHandler.pryMod(player.getItemBySlot(EquipmentSlot.CHEST), ArmorModHandler.plate_only);
        helper.assertTrue(JetpackModular.getMode(installed) == JetpackModular.JetpackMode.GLIDE,
                "cycling a fitted jetpack saves glide mode");

        ItemStack wings = new ItemStack(ModArmorItems.jetpack_part(EnumJetpackPart.WINGS));
        player.setItemInHand(InteractionHand.MAIN_HAND, wings);
        player.gameMode.useItem(player, helper.getLevel(), wings, InteractionHand.MAIN_HAND);

        ItemStack fitted = ArmorModHandler.pryMod(player.getItemBySlot(EquipmentSlot.CHEST), ArmorModHandler.plate_only);
        helper.assertTrue(JetpackModular.isPartInstalled(fitted, EnumJetpackPart.WINGS_BOMB),
                "the fitted jetpack must keep its bomb wings");
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "the plain wings must not be spent");
        helper.assertTrue(player.getInventory().countItem(ModArmorItems.jetpack_part(EnumJetpackPart.WINGS_BOMB)) == 0,
                "the fitted bomb wings must not be handed out");
        helper.succeed();
    }

    public static void routerNegativeIndex(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos router = new BlockPos(1, 2, 1);
        helper.setBlock(router, ModConveyorBlocks.CRANE_ROUTER.get().defaultBlockState());

        CompoundTag entry = new CompoundTag();
        entry.putByte("slot", (byte) -1);
        IControlReceiverFilter.writeStack(entry, new ItemStack(Items.STONE), level);
        ListTag items = new ListTag();
        items.add(entry);
        CompoundTag settings = new CompoundTag();
        settings.put("items", items);
        settings.putIntArray("modes", new int[6]);
        paste(helper, router, settings);

        TileEntityCraneRouter te = GameTestHelpers.blockEntity(helper, router, TileEntityCraneRouter.class);
        for (int i = 0; i < TileEntityCraneRouter.SLOT_COUNT; i++)
            helper.assertTrue(te.getItem(i).isEmpty(), "the paste wrote router slot " + i);
        helper.succeed();
    }

    public static void ductNegativeIndex(GameTestHelper helper) {
        BlockPos duct = new BlockPos(1, 2, 1);
        helper.setBlock(duct, ModFluidNetBlocks.fluid_duct_neo.get().defaultBlockState());
        TileEntityFluidDuctNT te = GameTestHelpers.blockEntity(helper, duct, TileEntityFluidDuctNT.class);
        te.setFluidType(Fluids.WATER);

        CompoundTag settings = new CompoundTag();
        Fluids.writeList(settings, "fluids", new FluidType[] {Fluids.OIL});
        paste(helper, duct, settings);

        helper.assertTrue(te.getFluidType() == Fluids.WATER, "the paste retyped the duct to " + te.getFluidType());
        helper.succeed();
    }

    /** Clicks {@code pos} with a copy tool whose data names entry -1, through the server's use path. */
    private static void paste(GameTestHelper helper, BlockPos pos, CompoundTag settings) {
        ServerPlayer player = GameTestHelpers.mockServerPlayerInLevel(helper);
        settings.putString("tileName", "crafted");
        settings.putInt("copyIndex", -1);
        ItemStack tool = new ItemStack(ModUtilityToolItems.settings_tool.get());
        ModUtilityToolItems.SETTINGS.set(tool, settings);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        BlockPos absolute = helper.absolutePos(pos);
        player.gameMode.useItemOn(player, helper.getLevel(), tool, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(absolute), Direction.UP, absolute, false));
    }
}
