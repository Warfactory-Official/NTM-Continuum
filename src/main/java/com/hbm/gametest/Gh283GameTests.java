package com.hbm.gametest;

import com.hbm.Constants;
import dev.golem.core.Ids;
import dev.golem.core.gametest.GameTests;
import dev.golem.core.world.Ingredients;
import dev.golem.core.world.Recipes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * GitHub issue 283: every 1.7 crafting recipe that names a {@code dyeX} ore name takes HBM's dyes (chemical dyes,
 * crayons, fluorite, tars, ...), not only the vanilla dye item.
 */
public final class Gh283GameTests {

    private Gh283GameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function CRAFTS =
            TESTS.function("gh283_ore_dye_recipes_take_hbm_dyes", 20, () -> Gh283GameTests::crafts);

    public static void init() {}

    /** Port colour name and 1.7's chemical dye / crayon suffix. */
    private static final String[][] COLOURS = {{"black", "black"}, {"blue", "blue"}, {"brown", "brown"},
            {"cyan", "cyan"}, {"gray", "gray"}, {"green", "green"}, {"light_blue", "lightblue"}, {"lime", "lime"},
            {"magenta", "magenta"}, {"orange", "orange"}, {"pink", "pink"}, {"purple", "purple"}, {"red", "red"},
            {"light_gray", "silver"}, {"white", "white"}, {"yellow", "yellow"}};

    public static void crafts(GameTestHelper helper) {
        ItemStack concrete = of("hbm:concrete_smooth");
        for (String[] c : COLOURS) {
            String out = c[0].equals("light_gray") ? "silver" : c[0];
            expect(helper, ring(helper, concrete, dye(c[1])), "hbm:concrete_" + out, 8, "concrete + " + c[1]);
        }
        for (String white : new String[] {"hbm:crayon_white", "hbm:fluorite", "hbm:oil_tar_paraffin", "minecraft:white_dye"}) {
            expect(helper, ring(helper, concrete, of(white)), "hbm:concrete_white", 8, "concrete + " + white);
        }
        String[][] ext = {{"bronze", "orange", "brown"}, {"hazard", "yellow", "black"}, {"indigo", "blue", "purple"},
                {"machine", "brown", "gray"}, {"machine_stripe", "brown", "black"}, {"pink", "pink", "red"},
                {"purple", "purple", "purple"}, {"sand", "yellow", "gray"}};
        for (String[] e : ext) {
            ItemStack a = of("hbm:crayon_" + e[1]), b = of("hbm:crayon_" + e[2]);
            expect(helper, craft(helper, concrete, concrete, concrete, a, null, b, concrete, concrete, concrete),
                    "hbm:concrete_ext_" + e[0], 6, "extended concrete " + e[0]);
        }
        ItemStack plate = of("hbm:platemetal_base");
        for (String[] c : COLOURS) {
            if (c[0].equals("brown") || c[0].equals("gray")) continue;
            expect(helper, ring(helper, plate, dye(c[1])), "hbm:platemetal_" + c[0], 8, "platemetal + " + c[1]);
        }
        for (String base : new String[] {"deco_pipe", "deco_pipe_rim", "deco_pipe_quad", "deco_pipe_framed"}) {
            expect(helper, ring(helper, of("hbm:" + base), of("hbm:cinnabar")), "hbm:" + base + "_red", 8, base + " red");
            expect(helper, ring(helper, of("hbm:" + base), dye("green")), "hbm:" + base + "_green", 8, base + " green");
            expect(helper, ring(helper, of("hbm:" + base + "_green"), of("hbm:crayon_green")), "hbm:" + base + "_marked",
                    8, base + " marked");
        }
        ItemStack torch = of("minecraft:redstone_torch"), circuit = of("hbm:circuit_basic");
        expect(helper, craft(helper, null, dye("green"), null, null, torch, null, null, circuit), "hbm:drone_waypoint", 4,
                "drone waypoint");
        expect(helper, craft(helper, null, of("hbm:powder_lapis"), null, null, torch, null, null, circuit),
                "hbm:drone_waypoint_request", 4, "request waypoint");
        ItemStack request = of("hbm:drone_waypoint_request"), crate = of("hbm:crate_steel");
        expect(helper, craft(helper, null, request, null, null, crate, null, null, of("hbm:sulfur")),
                "hbm:drone_crate_requester", 1, "requester crate");
        expect(helper, craft(helper, null, request, null, null, crate, null, null, of("hbm:powder_cadmium")),
                "hbm:drone_crate_provider", 1, "provider crate");
        ItemStack paper = of("minecraft:paper"), red = of("hbm:cinnabar"), coal = of("hbm:powder_coal");
        expect(helper, craft(helper, null, red, null, red, paper, red, null, red), "hbm:flame_opinion", 1, "flame opinion");
        expect(helper, craft(helper, null, coal, null, coal, paper, coal, null, coal), "hbm:flame_politics", 1,
                "flame politics");
        ItemStack sulfur = of("hbm:sulfur"), pink = dye("pink");
        expect(helper, craft(helper, null, sulfur, null, pink, paper, pink, null, sulfur), "hbm:flame_pony", 1, "flame pony");
        expect(helper, craft(helper, null, sulfur, null, sulfur, of("minecraft:stone"), sulfur, null, sulfur), "hbm:lemon",
                1, "lemon");
        ItemStack steel = tag(helper, "c:ingots/steel"), shell = tag(helper, "c:shells/steel"), tar = of("hbm:oil_tar_crude");
        expect(helper, craft(helper, steel, shell, steel, tar, shell, tar, steel, shell, steel), "hbm:machine_solar_boiler",
                1, "solar boiler");
        expect(helper, ring(helper, of("hbm:steel_scaffold_red"), of("hbm:oil_tar_coal")), "hbm:steel_scaffold", 8,
                "grey scaffold");
        ItemStack blue = of("hbm:crayon_blue"), euph = tag(helper, "c:ingots/euphemium"), yh = of("hbm:billet_yharonite");
        expect(helper, craft(helper, blue, yh, blue, euph, of("minecraft:clock"), euph, blue, yh, blue), "hbm:watch", 1,
                "watch");
        helper.succeed();
    }

    private static ItemStack dye(String suffix) {
        return of("hbm:chemical_dye_" + suffix);
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getValue(Ids.parse(id));
    }

    private static ItemStack of(String id) {
        return new ItemStack(item(id));
    }

    private static ItemStack tag(GameTestHelper helper, String tag) {
        List<Item> items = Ingredients.tagItems(tag);
        helper.assertTrue(!items.isEmpty(), "tag " + tag + " is empty");
        return new ItemStack(items.get(0));
    }

    /** Eight of {@code outer} around {@code centre}. */
    private static ItemStack ring(GameTestHelper helper, ItemStack outer, ItemStack centre) {
        return craft(helper, outer, outer, outer, outer, centre, outer, outer, outer, outer);
    }

    private static ItemStack craft(GameTestHelper helper, ItemStack... stacks) {
        List<ItemStack> grid = new ArrayList<>();
        for (int i = 0; i < 9; i++) grid.add(i < stacks.length && stacks[i] != null ? stacks[i].copy() : ItemStack.EMPTY);
        return Recipes.craftingResult(helper.getLevel(), 3, 3, grid).orElse(ItemStack.EMPTY);
    }

    private static void expect(GameTestHelper helper, ItemStack result, String id, int count, String what) {
        helper.assertTrue(result.is(item(id)) && result.getCount() == count,
                what + ": expected " + count + "x " + id + ", got " + result);
    }
}
