package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.creativetabs.HbmTab;
import com.hbm.creativetabs.ModTabs;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ModSingularityItems;
import com.hbm.items.special.ItemCell;
import dev.golem.core.Ids;
import dev.golem.core.gametest.GameTests;
import dev.golem.core.world.ComponentIngredient;
import dev.golem.core.world.ComponentShapedRecipe;
import dev.golem.core.world.Recipes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;

/** GitHub issue 253: every 1.7 cell is in the creative tab, and a cell recipe shows and takes the filled cell. */
public final class Gh253GameTests {

    private Gh253GameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function TAB =
            TESTS.function("gh253_creative_tab_lists_every_cell", 20, () -> Gh253GameTests::tab);
    public static final GameTests.Function RECIPE =
            TESTS.function("gh253_cell_recipe_shows_and_takes_filled_cells", 20, () -> Gh253GameTests::recipe);

    public static void init() {}

    private static void tab(GameTestHelper helper) {
        List<FluidType> listed = new ArrayList<>();
        int empty = 0;
        for (ItemStack stack : ModTabs.displayStacks(ModTabs.get(HbmTab.CONTROL).getKey())) {
            if (!stack.is(ModSingularityItems.cell.get())) continue;
            if (ItemCell.isEmptyCell(stack)) empty++;
            else listed.add(ItemCell.getFluidType(stack));
        }
        List<FluidType> expected = List.of(Fluids.UF6, Fluids.PUF6, Fluids.DEUTERIUM, Fluids.TRITIUM, Fluids.SAS3,
                Fluids.AMAT, Fluids.ASCHRAB);
        helper.assertTrue(empty == 1 && listed.equals(expected),
                "the control tab lists " + empty + " empty cell(s) and filled cells " + listed + ", 1.7 lists every cell");
        helper.succeed();
    }

    private static void recipe(GameTestHelper helper) {
        ItemStack quartz = stack("glass_quartz");
        ItemStack cmb = stack("ingot_combine_steel");
        ItemStack sbd = stack("ingot_schrabidate");
        ItemStack full = ItemCell.getFullCell(Fluids.ASCHRAB);
        List<ItemStack> grid = List.of(quartz, cmb, quartz, sbd, full, sbd, quartz, cmb, quartz);
        List<Recipes.CraftingMatch> matches = Recipes.craftingMatches(helper.getLevel(), 3, 3, grid);
        helper.assertTrue(matches.size() == 1 && matches.get(0).id().equals("hbm:laser_crystal_cmb"),
                "an anti-schrabidium cell must craft the CMB laser crystal, matched " + matches.size());
        ComponentIngredient cells = ((ComponentShapedRecipe) matches.get(0).recipe()).key().get("S");
        List<ItemStack> shown = cells.displayStacks();
        helper.assertTrue(shown.size() == 1 && ItemCell.isFullCell(shown.get(0), Fluids.ASCHRAB),
                "a viewer must show the anti-schrabidium cell, shows " + shown);

        ItemStack empty = new ItemStack(ModSingularityItems.cell.get());
        List<ItemStack> emptyGrid = List.of(quartz, cmb, quartz, sbd, empty, sbd, quartz, cmb, quartz);
        helper.assertTrue(Recipes.craftingMatches(helper.getLevel(), 3, 3, emptyGrid).isEmpty(),
                "an empty cell must not craft the CMB laser crystal");
        helper.succeed();
    }

    private static ItemStack stack(String path) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Ids.of(Constants.MOD_ID, path)));
    }
}
