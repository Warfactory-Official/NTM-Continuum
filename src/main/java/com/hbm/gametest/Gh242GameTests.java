package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.blocks.ModFluidNetBlocks;
import com.hbm.blocks.machine.ModMachineBlocks;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.recipes.ChemicalPlantRecipes;
import com.hbm.items.ModFluidNetItems;
import com.hbm.tileentity.machine.TileEntityMachineChemicalPlant;
import com.hbm.tileentity.machine.storage.TileEntityBarrel;
import dev.golem.core.fluid.FluidCompat;
import dev.golem.core.fluid.FluidView;
import dev.golem.core.gametest.GameTestHelpers;
import dev.golem.core.gametest.GameTests;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

/**
 * GitHub issue 242: to other mods a placeable fluid's bucket and an HBM tank of its network fluid hold one fluid, and
 * that fluid piped in from another mod fills HBM machines.
 */
public final class Gh242GameTests {

    private Gh242GameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function ONE_FLUID =
            TESTS.function("gh242_bucket_and_tank_are_one_fluid_to_other_mods", 20, () -> Gh242GameTests::oneFluid);
    public static final GameTests.Function PLANT_INPUT =
            TESTS.function("gh242_chemical_plant_takes_bucket_acid_from_other_mods", 40, 8, () -> Gh242GameTests::plantInput);

    public static void init() {}

    private static void oneFluid(GameTestHelper helper) {
        check(helper, new BlockPos(1, 2, 1), ModFluidNetItems.bucket_sulfuric_acid.get(), Fluids.SULFURIC_ACID);
        check(helper, new BlockPos(3, 2, 1), ModFluidNetItems.bucket_mud.get(), Fluids.WATZ);
        check(helper, new BlockPos(5, 2, 1), ModFluidNetItems.bucket_schrabidic_acid.get(), Fluids.SCHRABIDIC);
        helper.succeed();
    }

    private static void check(GameTestHelper helper, BlockPos at, Item bucket, FluidType kind) {
        FluidView bucketView = FluidCompat.findItem(new ItemStack(bucket));
        helper.assertTrue(bucketView != null && bucketView.amount(0) == 1_000, "no fluid handler on " + bucket);
        Fluid poured = bucketView.fluid(0);

        helper.setBlock(at, ModFluidNetBlocks.barrel_steel.get().defaultBlockState());
        TileEntityBarrel barrel = GameTestHelpers.blockEntity(helper, at, TileEntityBarrel.class);
        barrel.mode = TileEntityBarrel.MODE_SEND;
        barrel.tank.setTankTypeByIdentifier(kind);
        barrel.tank.setFill(4_000);
        FluidView barrelView = FluidCompat.find(helper.getLevel(), helper.absolutePos(at), Direction.UP);
        helper.assertTrue(barrelView != null && barrelView.fluid(0) == poured,
                kind.getName() + " in a barrel is " + (barrelView == null ? "hidden" : barrelView.fluid(0))
                        + " to other mods, its bucket holds " + poured);
        helper.assertTrue(barrelView.extract(poured, 1_000, false) == 1_000 && barrel.tank.getFill() == 3_000,
                "another mod could not take " + kind.getName() + " out of a barrel as the bucket's fluid");
    }

    private static void plantInput(GameTestHelper helper) {
        BlockPos at = new BlockPos(3, 1, 3);
        BlockPos core = FoldedTestSupport.assemble(helper, ModMachineBlocks.machine_chemical_plant.get(), at);
        TileEntityMachineChemicalPlant plant = GameTestHelpers.blockEntity(helper, at, TileEntityMachineChemicalPlant.class);
        ChemicalPlantRecipes.INSTANCE.registerRecipes();
        plant.chemplantModule.setRecipe("chem.nitricacid", false);
        plant.chemplantModule.setupTanks(plant.chemplantModule.getRecipe());
        Fluid poured = FluidCompat.findItem(new ItemStack(ModFluidNetItems.bucket_sulfuric_acid.get())).fluid(0);

        long taken = 0;
        for (BlockPos pos : BlockPos.betweenClosed(core.offset(-3, -1, -3), core.offset(3, 4, 3))) {
            for (Direction side : Direction.values()) {
                FluidView view = FluidCompat.find(helper.getLevel(), pos, side);
                if (view != null && taken == 0) taken = view.insert(poured, 500, false);
            }
        }
        helper.assertTrue(taken == 500 && plant.inputTanks[0].getTankType() == Fluids.SULFURIC_ACID
                        && plant.inputTanks[0].getFill() == 500,
                "the plant took " + taken + " mB of bucket acid, its acid tank holds " + plant.inputTanks[0].getFill());
        helper.succeed();
    }
}
