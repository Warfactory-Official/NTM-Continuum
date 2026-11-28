package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.blocks.machine.ModMachineBlocks;
import com.hbm.handler.ae2.AE2CompatHandler;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.tileentity.machine.TileEntityMachineChemicalPlant;
import dev.golem.core.autocraft.CraftingMachine;
import dev.golem.core.autocraft.CraftingPlan;
import dev.golem.core.gametest.GameTestHelpers;
import dev.golem.core.gametest.GameTests;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;

/** GitHub issue 241: an autocrafting job whose product is a fluid selects the chemical plant recipe that makes it. */
public final class Gh241GameTests {

    private Gh241GameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function FLUID_PRODUCT =
            TESTS.function("gh241_fluid_product_job_selects_recipe", 40, 8, () -> Gh241GameTests::fluidProduct);

    public static void init() {}

    private static void fluidProduct(GameTestHelper helper) {
        BlockPos core = new BlockPos(3, 1, 3);
        FoldedTestSupport.assemble(helper, ModMachineBlocks.machine_chemical_plant.get(), core);
        TileEntityMachineChemicalPlant plant = GameTestHelpers.blockEntity(helper, core, TileEntityMachineChemicalPlant.class);
        plant.chemplantModule.setRecipe("chem.rubber", false);
        CraftingMachine target = AE2CompatHandler.machineOf(plant);
        CraftingPlan job = new CraftingPlan(List.of(),
                List.of(new CraftingPlan.FluidAmount(Fluids.WATER.getFluid(), 1_000)), null, Fluids.PEROXIDE.getFluid());
        helper.assertTrue(target != null && target.push(job), "the plant refused 1,000 mB water for hydrogen peroxide");
        helper.assertTrue("chem.peroxide".equals(plant.chemplantModule.recipe),
                "the job selected " + plant.chemplantModule.recipe + ", not chem.peroxide");
        helper.assertTrue(plant.inputTanks[0].getTankType() == Fluids.WATER && plant.inputTanks[0].getFill() == 1_000,
                "the water was not placed: " + plant.inputTanks[0].getTankType().getName() + " " + plant.inputTanks[0].getFill());
        helper.succeed();
    }
}
