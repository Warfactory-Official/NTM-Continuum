package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.blocks.ModDungeonBlocks;
import com.hbm.blocks.ModFluidNetBlocks;
import com.hbm.blocks.generic.BlockPedestal;
import com.hbm.blocks.machine.ModMachineBlocks;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.recipes.AssemblyMachineRecipes;
import com.hbm.inventory.recipes.ChemicalPlantRecipes;
import com.hbm.inventory.recipes.HeatRecipes;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.tileentity.machine.TileEntityHeatBoilerIndustrial;
import com.hbm.tileentity.machine.TileEntityMachineCombustionEngine;
import com.hbm.tileentity.machine.TileEntityMachineFluidTank;
import com.hbm.tileentity.network.TileEntityFluidDuctNT;
import com.hbm.world.gen.util.LogicBlockActions;
import dev.golem.core.gametest.GameTestHelpers;
import dev.golem.core.gametest.GameTests;
import dev.golem.core.world.ComponentIngredient;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

/** GitHub issues 288 (red key ritual), 293 (a fluid ingredient in viewers, the recipe selector's search), 296 (what a boiler heats) and 297 (an input-only tank between two pipes). */
public final class Gh288To297GameTests {

    private Gh288To297GameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function RED_KEY =
            TESTS.function("gh288_red_key_ritual", 40, 10, () -> Gh288To297GameTests::redKey);
    public static final GameTests.Function FLUID_SHOWN =
            TESTS.function("gh293_fluid_ingredient_shows_full_containers", 20, () -> Gh288To297GameTests::fluidShown);
    public static final GameTests.Function SEARCH =
            TESTS.function("gh293_selector_finds_outputs_and_locked_recipes", 20, () -> Gh288To297GameTests::search);
    public static final GameTests.Function BOILABLE =
            TESTS.function("gh296_boilers_heat_what_1_7_heats", 20, 8, () -> Gh288To297GameTests::boilable);
    public static final GameTests.Function INPUT_TANK =
            TESTS.function("gh297_input_tank_keeps_pipes_apart", 80, 16, () -> helper -> tanks(helper, 0));
    public static final GameTests.Function BUFFER_TANK =
            TESTS.function("gh297_buffer_tank_joins_both_pipes", 80, 16, () -> helper -> tanks(helper, 1));
    public static final GameTests.Function OFF_TANK =
            TESTS.function("gh297_off_tank_keeps_pipes_apart", 80, 16, () -> helper -> tanks(helper, 3));

    public static void init() {}

    /** 1.7 {@code PedestalRecipes}: cracked key in the middle, selenium steel north, west and east, alexandrite south. */
    private static void redKey(GameTestHelper helper) {
        BlockPos center = new BlockPos(4, 1, 4);
        int[][] cells = {{0, 0}, {0, -3}, {-3, 0}, {3, 0}, {0, 3}};
        for (int[] c : cells) helper.setBlock(center.offset(c[0], 0, c[1]), ModDungeonBlocks.pedestal.get().defaultBlockState());
        String[] items = {"hbm:key_red_cracked", "hbm:item_secret_selenium_steel", "hbm:item_secret_selenium_steel",
                "hbm:item_secret_selenium_steel", "hbm:gem_alexandrite"};
        for (int i = 0; i < cells.length; i++) pedestal(helper, center.offset(cells[i][0], 0, cells[i][1])).setItem(LogicBlockActions.stack(items[i], 1));

        helper.setBlock(center.above(), Blocks.REDSTONE_BLOCK);
        helper.runAfterDelay(2, () -> {
            ItemStack out = pedestal(helper, center).getItem();
            helper.assertTrue(ItemStack.isSameItem(out, LogicBlockActions.stack("hbm:key_red", 1)) && out.getCount() == 1,
                    "the ritual made " + out);
            for (int i = 1; i < cells.length; i++) {
                helper.assertTrue(pedestal(helper, center.offset(cells[i][0], 0, cells[i][1])).getItem().isEmpty(), items[i] + " was not consumed");
            }
            helper.succeed();
        });
    }

    private static BlockPedestal.TileEntityPedestal pedestal(GameTestHelper helper, BlockPos pos) {
        return GameTestHelpers.blockEntity(helper, pos, BlockPedestal.TileEntityPedestal.class);
    }

    /** The infinite water tank's water: a viewer shows every container full, not its bare item. */
    private static void fluidShown(GameTestHelper helper) {
        ComponentIngredient water = ComponentIngredient.fluid("WATER", 1_000);
        List<ItemStack> shown = water.displayStacks();
        helper.assertTrue(water.hasDisplayComponents(), "viewers would be given the bare items");
        helper.assertTrue(shown.size() > 1 && shown.stream().allMatch(water::test), "not every shown stack is accepted: " + shown);
        helper.succeed();
    }

    /** A selector finds a recipe by what it makes, lists one missing its blueprint last, and never a secret one. */
    private static void search(GameTestHelper helper) {
        ChemicalPlantRecipes chemistry = ChemicalPlantRecipes.INSTANCE;
        AssemblyMachineRecipes assembly = AssemblyMachineRecipes.INSTANCE;
        chemistry.registerRecipes();
        assembly.registerRecipes();
        GenericRecipe oxygen = chemistry.getRecipe("chem.oxygen"), chip = assembly.getRecipe("ass.factorioChip");
        helper.assertTrue(chemistry.search(Fluids.OXYGEN.getDisplayNameString(), null).contains(oxygen), "the fluid's name does not find its recipe");

        String made = chip.outputItem[0].getHoverName().getString(), pool = chip.blueprintPools[0];
        List<GenericRecipe> without = assembly.search(made, null), with = assembly.search(made, pool);
        helper.assertTrue(without.contains(chip) && !chip.isUnlocked(null) && chip.isUnlocked(pool), "the blueprint recipe is not shown locked");
        helper.assertTrue(with.contains(chip), "the blueprint recipe is not found with its blueprint");
        boolean locked = false;
        for (GenericRecipe recipe : assembly.search("", null)) {
            helper.assertTrue(!recipe.isSecret(), recipe.name + " is secret");
            helper.assertTrue(!locked || !recipe.isUnlocked(null), recipe.name + " comes after a locked recipe");
            locked |= !recipe.isUnlocked(null);
        }
        helper.succeed();
    }

    /** 1.7 {@code Fluids} gives a BOILER efficiency to these six; a boiler typed to any steam resets to NONE. */
    private static void boilable(GameTestHelper helper) {
        Set<FluidType> heated = new HashSet<>(HeatRecipes.getAll().keySet());
        Set<FluidType> expected = Set.of(Fluids.AIR, Fluids.WATER, Fluids.OIL, Fluids.OIL_DS, Fluids.CRACKOIL, Fluids.CRACKOIL_DS);
        helper.assertTrue(heated.equals(expected), "the boilers heat " + heated);

        BlockPos core = GameTests.paddedCentre(8, 1);
        FoldedTestSupport.assemble(helper, ModMachineBlocks.machine_industrial_boiler.get(), core);
        TileEntityHeatBoilerIndustrial boiler = GameTestHelpers.blockEntity(helper, core, TileEntityHeatBoilerIndustrial.class);
        boiler.tanks[0].setTankType(Fluids.STEAM);
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(boiler.tanks[0].getTankType() == Fluids.NONE && boiler.tanks[1].getTankType() == Fluids.NONE,
                    "a boiler typed to steam became " + boiler.tanks[0].getTankType() + " -> " + boiler.tanks[1].getTankType());
            helper.succeed();
        });
    }

    /** Send-only tank, pipe, middle tank, pipe, combustion engine: only a buffer in the middle passes fluid on to the engine. */
    private static void tanks(GameTestHelper helper, int mode) {
        BlockPos sourceCore = new BlockPos(8, 1, 13), middleCore = new BlockPos(8, 1, 9), engineCore = new BlockPos(8, 1, 5);
        FoldedTestSupport.assemble(helper, ModMachineBlocks.machine_fluidtank.get(), sourceCore);
        FoldedTestSupport.assemble(helper, ModMachineBlocks.machine_fluidtank.get(), middleCore);
        FoldedTestSupport.assemble(helper, ModMachineBlocks.machine_combustion_engine.get(), engineCore);
        TileEntityMachineFluidTank source = tank(helper, sourceCore, 2, 100_000);
        TileEntityMachineFluidTank middle = tank(helper, middleCore, mode, 0);
        TileEntityMachineCombustionEngine engine = GameTestHelpers.blockEntity(helper, engineCore, TileEntityMachineCombustionEngine.class);
        engine.tank.setTankType(Fluids.HEATINGOIL);
        duct(helper, middleCore.offset(1, 0, 2));
        duct(helper, middleCore.offset(1, 0, -2));

        helper.runAfterDelay(40, () -> {
            boolean joins = mode == 1;
            int sent = source.tank.getFill(), kept = middle.tank.getFill(), fed = engine.tank.getFill();
            String now = "source " + sent + ", middle " + kept + ", engine " + fed;
            helper.assertTrue(sent + kept + fed == 100_000, "fluid was lost or made: " + now);
            helper.assertTrue(mode == 3 ? kept == 0 : kept > 0, "the middle tank in mode " + mode + ": " + now);
            helper.assertTrue(joins == fed > 0, "the engine behind a tank in mode " + mode + ": " + now);
            helper.assertTrue(joins == (source.fluidOutPorts[0].getNetwork() == engine.fluidInPorts[0].getNetwork()),
                    "only a buffer puts the source and the engine on one net");
            helper.succeed();
        });
    }

    private static TileEntityMachineFluidTank tank(GameTestHelper helper, BlockPos core, int mode, int fill) {
        TileEntityMachineFluidTank tank = GameTestHelpers.blockEntity(helper, core, TileEntityMachineFluidTank.class);
        tank.tank.setTankType(Fluids.HEATINGOIL);
        tank.tank.setFill(fill);
        tank.mode = (short) mode;
        return tank;
    }

    private static void duct(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, ModFluidNetBlocks.fluid_duct_neo.get().defaultBlockState());
        GameTestHelpers.blockEntity(helper, pos, TileEntityFluidDuctNT.class).setFluidType(Fluids.HEATINGOIL);
    }
}
