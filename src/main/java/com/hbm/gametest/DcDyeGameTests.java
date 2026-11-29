package com.hbm.gametest;

import com.hbm.Constants;
import dev.golem.core.Ids;
import dev.golem.core.gametest.GameTests;
import dev.golem.core.world.Recipes;
import dev.golem.core.world.Recipes.CraftingMatch;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Discord report "Dyeing in Continuum": HBM's 1.7 ore-dictionary dyes (OreDictManager) dye in the vanilla recipes
 * Forge 1.7 rewrote to ore names, through the loaded recipe manager, and in no recipe 1.7 did not have.
 */
public final class DcDyeGameTests {

    private DcDyeGameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function VANILLA =
            TESTS.function("dc_dye_hbm_dyes_in_1_7_vanilla_recipes", 20, () -> DcDyeGameTests::vanilla);
    public static final GameTests.Function BEYOND =
            TESTS.function("dc_dye_no_dyeing_beyond_1_7", 20, () -> DcDyeGameTests::beyond);

    public static void init() {}

    /** 1.7 OreDictManager: each HBM item registered under a {@code dyeX} name, and that colour. */
    private static final String[][] HBM_DYES = {
            {"cinnabar", "red"}, {"sulfur", "yellow"}, {"powder_coal", "black"}, {"powder_lignite", "brown"},
            {"powder_titanium", "light_gray"}, {"fluorite", "white"}, {"powder_lapis", "blue"},
            {"oil_tar_crude", "black"}, {"oil_tar_crack", "black"}, {"oil_tar_coal", "gray"}, {"oil_tar_wood", "brown"},
            {"oil_tar_wax", "cyan"}, {"oil_tar_paraffin", "white"}, {"powder_cadmium", "orange"},
            {"powder_ash_wood", "light_gray"}, {"powder_ash_coal", "black"}, {"powder_ash_misc", "gray"},
            {"powder_ash_fly", "brown"}, {"powder_ash_soot", "black"}, {"powder_ash_fullerene", "magenta"},
            {"chemical_dye_silver", "light_gray"}, {"crayon_green", "green"}};

    private static void vanilla(GameTestHelper helper) {
        for (String[] dye : HBM_DYES) {
            ItemStack d = hbm(dye[0]);
            String colour = dye[1];
            expect(helper, craft(helper, d, mc("white_wool")), colour + "_wool", 1, dye[0] + " + white wool");
            ItemStack t = mc("terracotta");
            expect(helper, craft(helper, t, t, t, t, d, t, t, t, t), colour + "_terracotta", 8, dye[0] + " + 8 terracotta");
            ItemStack g = mc("glass");
            expect(helper, craft(helper, g, g, g, g, d, g, g, g, g), colour + "_stained_glass", 8, dye[0] + " + 8 glass");
        }
        ItemStack red = hbm("cinnabar"), white = hbm("fluorite"), black = hbm("powder_coal"), blue = hbm("powder_lapis");
        expect(helper, craft(helper, red, hbm("sulfur")), "orange_dye", 2, "cinnabar + sulfur");
        expect(helper, craft(helper, red, white), "pink_dye", 2, "cinnabar + fluorite");
        expect(helper, craft(helper, black, white), "gray_dye", 2, "coal dust + fluorite");
        expect(helper, craft(helper, hbm("powder_ash_misc"), white), "light_gray_dye", 2, "ash + fluorite");
        expect(helper, craft(helper, black, white, white), "light_gray_dye", 3, "coal dust + 2 fluorite");
        expect(helper, craft(helper, blue, white), "light_blue_dye", 2, "lapis dust + fluorite");
        expect(helper, craft(helper, blue, hbm("crayon_green")), "cyan_dye", 2, "lapis dust + green crayon");
        expect(helper, craft(helper, hbm("crayon_green"), white), "lime_dye", 2, "green crayon + fluorite");
        expect(helper, craft(helper, blue, red), "purple_dye", 2, "lapis dust + cinnabar");
        expect(helper, craft(helper, hbm("crayon_purple"), hbm("crayon_pink")), "magenta_dye", 2, "purple + pink");
        expect(helper, craft(helper, blue, red, hbm("crayon_pink")), "magenta_dye", 3, "blue + red + pink");
        expect(helper, craft(helper, blue, red, red, white), "magenta_dye", 4, "blue + 2 red + white");
        expect(helper, craft(helper, mc("book"), black, mc("feather")), "writable_book", 1, "book + coal dust + feather");
        helper.succeed();
    }

    /**
     * Modern dye recipes 1.7 did not have get no HBM recipe (NeoForge 26.1's own tagged vanilla recipes may take them),
     * and 1.7's item-only special recipes (leather, fireworks) take no HBM dye anywhere.
     */
    private static void beyond(GameTestHelper helper) {
        ItemStack coal = hbm("powder_coal");
        notHbm(helper, "coal dust + red wool", coal, mc("red_wool"));
        notHbm(helper, "coal dust + white carpet", coal, mc("white_carpet"));
        notHbm(helper, "coal dust + white bed", coal, mc("white_bed"));
        notHbm(helper, "coal dust + candle", coal, mc("candle"));
        ItemStack s = mc("sand"), v = mc("gravel");
        notHbm(helper, "coal dust + concrete powder base", coal, s, s, s, s, v, v, v, v);
        ItemStack p = mc("glass_pane");
        notHbm(helper, "coal dust + 8 glass panes", p, p, p, p, coal, p, p, p, p);
        none(helper, craft(helper, coal, mc("leather_helmet")), "coal dust + leather helmet");
        none(helper, craft(helper, mc("gunpowder"), coal), "coal dust + gunpowder");
        helper.succeed();
    }

    private static void notHbm(GameTestHelper helper, String what, ItemStack... stacks) {
        for (CraftingMatch match : Recipes.craftingMatches(helper.getLevel(), 3, 3, grid(stacks))) {
            helper.assertTrue(!match.id().startsWith(Constants.MOD_ID + ":"), what + " must match no HBM recipe, matched " + match.id());
        }
    }

    private static List<ItemStack> grid(ItemStack... stacks) {
        List<ItemStack> grid = new ArrayList<>();
        for (int i = 0; i < 9; i++) grid.add(i < stacks.length ? stacks[i].copy() : ItemStack.EMPTY);
        return grid;
    }

    private static ItemStack craft(GameTestHelper helper, ItemStack... stacks) {
        return Recipes.craftingResult(helper.getLevel(), 3, 3, grid(stacks)).orElse(ItemStack.EMPTY);
    }

    private static void expect(GameTestHelper helper, ItemStack result, String id, int count, String what) {
        helper.assertTrue(result.is(item("minecraft", id)) && result.getCount() == count,
                what + ": expected " + count + "x minecraft:" + id + ", got " + result);
    }

    private static void none(GameTestHelper helper, ItemStack result, String what) {
        helper.assertTrue(result.isEmpty(), what + " must craft nothing, got " + result);
    }

    private static ItemStack hbm(String path) {
        return new ItemStack(item(Constants.MOD_ID, path));
    }

    private static ItemStack mc(String path) {
        return new ItemStack(item("minecraft", path));
    }

    private static Item item(String namespace, String path) {
        return BuiltInRegistries.ITEM.getValue(Ids.of(namespace, path));
    }
}
