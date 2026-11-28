package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.items.ModZirnoxItems;
import com.hbm.items.machine.ZirnoxFuel;
import dev.golem.core.Ids;
import dev.golem.core.gametest.GameTests;
import dev.golem.core.world.Recipes;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;

/** GitHub issue 243: every ZIRNOX rod loads from the empty rod and two billets in a crafting grid (1.7 RodRecipes). */
public final class Gh243GameTests {

    private Gh243GameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function RODS =
            TESTS.function("gh243_zirnox_rods_craft_from_loaded_recipes", 20, () -> Gh243GameTests::rods);

    public static void init() {}

    private static void rods(GameTestHelper helper) {
        check(helper, ZirnoxFuel.NATURAL_URANIUM, "billet_uranium", "billet_uranium");
        check(helper, ZirnoxFuel.URANIUM, "billet_uranium_fuel", "billet_uranium_fuel");
        check(helper, ZirnoxFuel.TH232, "billet_th232", "billet_th232");
        check(helper, ZirnoxFuel.THORIUM, "billet_thorium_fuel", "billet_thorium_fuel");
        check(helper, ZirnoxFuel.MOX, "billet_mox_fuel", "billet_mox_fuel");
        check(helper, ZirnoxFuel.PLUTONIUM, "billet_plutonium_fuel", "billet_plutonium_fuel");
        check(helper, ZirnoxFuel.U233, "billet_u233", "billet_u233");
        check(helper, ZirnoxFuel.U235, "billet_u235", "billet_u235");
        check(helper, ZirnoxFuel.LES, "billet_les", "billet_les");
        check(helper, ZirnoxFuel.LITHIUM, "lithium", "lithium");
        check(helper, ZirnoxFuel.ZFB_MOX, "billet_mox_fuel", "billet_zirconium");
        helper.succeed();
    }

    private static void check(GameTestHelper helper, ZirnoxFuel fuel, String first, String second) {
        List<ItemStack> grid = new ArrayList<>(List.of(stack("rod_zirnox_empty"), stack(first), ItemStack.EMPTY,
                stack(second), ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY));
        Optional<ItemStack> result = Recipes.craftingResult(helper.getLevel(), 3, 3, grid);
        helper.assertTrue(result.isPresent() && result.get().is(ModZirnoxItems.active(fuel)),
                "empty ZIRNOX rod + " + first + " + " + second + " must craft the " + fuel + " rod, got " + result);
    }

    private static ItemStack stack(String path) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Ids.of(Constants.MOD_ID, path)));
    }
}
