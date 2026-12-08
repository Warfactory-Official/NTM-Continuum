package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.inventory.RecipesCommon.AStack;
import com.hbm.inventory.recipes.ChemicalPlantRecipes;
import com.hbm.inventory.recipes.RockMillRecipes;
import com.hbm.inventory.recipes.SpaceAssemblerRecipes;
import com.hbm.inventory.recipes.SuperComputerRecipes;
import com.hbm.inventory.recipes.loader.DataGenericRecipes;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import dev.golem.core.gametest.GameTests;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;

/**
 * GitHub issue 267: the gluon gun asked for two lithium battery packs, which do not stack, and a machine takes each
 * ingredient from one input slot. No machine row may ask for more of an item than one stack of it holds.
 */
public final class Gh267GameTests {

    private Gh267GameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function FITS =
            TESTS.function("gh267_machine_inputs_fit_one_stack", 40, () -> Gh267GameTests::fits);

    public static void init() {}

    public static void fits(GameTestHelper helper) {
        Map<String, DataGenericRecipes<?>> tables = new LinkedHashMap<>(GenericRecipeTableGameTests.tables());
        tables.put("chemical_plant", ChemicalPlantRecipes.INSTANCE);
        tables.put("rock_mill", RockMillRecipes.INSTANCE);
        tables.put("space_assembler", SpaceAssemblerRecipes.INSTANCE);
        tables.put("supercomputer", SuperComputerRecipes.INSTANCE);
        List<String> wrong = new ArrayList<>();
        for (Map.Entry<String, DataGenericRecipes<?>> e : tables.entrySet()) {
            for (GenericRecipe recipe : e.getValue().recipes()) {
                check(e.getKey(), recipe, recipe.normalInputItems(), wrong);
                check(e.getKey(), recipe, recipe.inputItemEx, wrong);
            }
        }
        helper.assertTrue(wrong.isEmpty(), "inputs larger than one stack: " + wrong);
        helper.succeed();
    }

    private static void check(String table, GenericRecipe recipe, AStack[] inputs, List<String> wrong) {
        if (inputs == null) return;
        for (AStack input : inputs) {
            List<ItemStack> stacks = input.getDisplayStacks();
            if (stacks.isEmpty()) continue;
            int max = 0;
            for (ItemStack stack : stacks) max = Math.max(max, stack.getMaxStackSize());
            if (input.stacksize > max) {
                wrong.add(table + " " + recipe.getInternalName() + ": " + input.stacksize + " x "
                        + stacks.get(0).getItem() + " (stacks to " + max + ")");
            }
        }
    }
}
