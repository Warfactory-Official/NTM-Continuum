package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.inventory.recipes.ShredderRecipes;
import com.hbm.items.ModItems;
import dev.golem.core.Ids;
import dev.golem.core.gametest.GameTests;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;

/** Shredder rows that the c: tag sweep must not invent. */
public final class ShredderGameTests {
    private ShredderGameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function UNTAGGED_PLATES = TESTS.function(
            "shredder_untagged_plates_give_scrap", 20, () -> ShredderGameTests::untaggedPlates);

    public static void init() {}

    // 1.7 keeps these plates out of its ore dictionary, so they shred to scrap. The insulator to
    // polymer powder row was a dupe: 2 polymer bars craft 8 insulators.
    private static void untaggedPlates(GameTestHelper helper) {
        for (String id : new String[]{"plate_polymer", "plate_desh", "plate_bismuth", "plate_dineutronium",
                "plate_euphemium", "plate_armor_titanium", "plate_kevlar"}) {
            ItemStack out = ShredderRecipes.getShredderResult(
                    new ItemStack(BuiltInRegistries.ITEM.getValue(Ids.of(Constants.MOD_ID, id))));
            helper.assertTrue(out.is(ModItems.scrap.get()), id + " shreds to " + out);
        }
        ItemStack bar = ShredderRecipes.getShredderResult(new ItemStack(ModItems.ingot_polymer.get()));
        helper.assertTrue(bar.is(ModItems.powder_polymer.get()) && bar.getCount() == 1, "polymer bar shreds to " + bar);
        helper.succeed();
    }
}
