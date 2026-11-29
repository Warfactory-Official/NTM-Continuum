package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.blocks.ModDecoContent;
import com.hbm.blocks.machine.BlockSpinnyLight;
import com.hbm.items.ModItems;
import dev.golem.core.Ids;
import com.hbm.tileentity.deco.TileEntitySpinnyLight;
import dev.golem.core.data.Tags;
import dev.golem.core.gametest.GameTestHelpers;
import dev.golem.core.gametest.GameTests;
import dev.golem.core.registry.BlockEntities;
import dev.golem.core.world.Recipes;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** GitHub issue 255: 1.12.2's spinny light mounts on a face, turns on with redstone and takes a dye colour. */
public final class Gh255GameTests {

    private Gh255GameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function PLACE =
            TESTS.function("gh255_spinny_light_mounts_on_the_clicked_face", 20, () -> Gh255GameTests::place);
    public static final GameTests.Function POWER =
            TESTS.function("gh255_spinny_light_powers_and_falls_off", 20, () -> Gh255GameTests::power);
    public static final GameTests.Function DYE =
            TESTS.function("gh255_spinny_light_takes_dye_saved_by_name", 20, () -> Gh255GameTests::dye);

    public static final GameTests.Function RECIPE =
            TESTS.function("gh255_spinny_light_recipe", 20, () -> Gh255GameTests::recipe);

    public static void init() {}

    /** Glass pane over tungsten wire, redstone, tungsten wire, over a steel plate: four lights. */
    private static void recipe(GameTestHelper helper) {
        ItemStack pane = new ItemStack(Items.GLASS_PANE), wire = new ItemStack(BuiltInRegistries.ITEM.getValue(Ids.of(Constants.MOD_ID, "wire_fine_tungsten")));
        List<ItemStack> grid = List.of(ItemStack.EMPTY, pane, ItemStack.EMPTY,
                wire, new ItemStack(Items.REDSTONE), wire.copy(),
                ItemStack.EMPTY, new ItemStack(ModItems.plate_steel.get()), ItemStack.EMPTY);
        ItemStack result = Recipes.craftingResult(helper.getLevel(), 3, 3, grid).orElse(ItemStack.EMPTY);
        helper.assertTrue(result.is(ModDecoContent.spinny_light.get().asItem()) && result.getCount() == 4,
                "expected 4 spinny lights, got " + result);
        helper.succeed();
    }

    private static void place(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos wall = helper.absolutePos(new BlockPos(1, 2, 1));
        level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        ServerPlayer player = GameTestHelpers.mockServerPlayerInLevel(helper);
        ItemStack held = new ItemStack(ModDecoContent.spinny_light.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(wall).add(0, 0, -0.5), Direction.NORTH, wall, false);
        player.gameMode.useItemOn(player, level, held, InteractionHand.MAIN_HAND, hit);
        BlockState placed = level.getBlockState(wall.north());
        helper.assertTrue(placed.is(ModDecoContent.spinny_light.get()), "the light must be placed on the wall, got " + placed);
        helper.assertTrue(placed.getValue(BlockSpinnyLight.FACING) == Direction.NORTH, "the light must face away from the wall");
        helper.assertTrue(level.getBlockEntity(wall.north()) instanceof TileEntitySpinnyLight, "the light needs its block entity");
        helper.succeed();
    }

    private static void power(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos floor = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos light = floor.above();
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(light, ModDecoContent.spinny_light.get().defaultBlockState());
        helper.assertTrue(level.getBlockState(light).getLightEmission() == 0, "an unpowered light gives no light");
        level.setBlockAndUpdate(light.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        BlockState on = level.getBlockState(light);
        helper.assertTrue(on.getValue(BlockSpinnyLight.POWERED), "redstone must turn the light on");
        helper.assertTrue(on.getLightEmission() == 5, "a powered light gives light 5, got " + on.getLightEmission());
        level.setBlockAndUpdate(light.east(), Blocks.AIR.defaultBlockState());
        helper.assertTrue(!level.getBlockState(light).getValue(BlockSpinnyLight.POWERED), "losing power turns it off");
        level.setBlockAndUpdate(floor, Blocks.AIR.defaultBlockState());
        helper.assertTrue(level.getBlockState(light).isAir(), "the light must fall off without its support");
        helper.succeed();
    }

    private static void dye(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos floor = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos pos = floor.above();
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, ModDecoContent.spinny_light.get().defaultBlockState());
        ServerPlayer player = GameTestHelpers.mockServerPlayerInLevel(helper);
        ItemStack held = new ItemStack(Items.ORANGE_DYE, 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        player.gameMode.useItemOn(player, level, held, InteractionHand.MAIN_HAND, hit);
        TileEntitySpinnyLight light = (TileEntitySpinnyLight) level.getBlockEntity(pos);
        helper.assertTrue(light.color == DyeColor.ORANGE, "orange dye must colour the light, got " + light.color);
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "a survival player's dye must be used up");
        CompoundTag saved = BlockEntities.saveWithoutMetadata(light, level.registryAccess());
        helper.assertTrue("orange".equals(Tags.getStringOr(saved, "color", "")), "the colour is saved by name, got " + saved);
        TileEntitySpinnyLight copy = new TileEntitySpinnyLight(pos, light.getBlockState());
        GameTestHelpers.copyPersistentData(light, copy);
        helper.assertTrue(copy.color == DyeColor.ORANGE, "the colour must survive a save, got " + copy.color);
        helper.succeed();
    }
}
