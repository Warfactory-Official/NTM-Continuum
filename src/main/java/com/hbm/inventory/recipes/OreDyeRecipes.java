package com.hbm.inventory.recipes;

import static dev.golem.core.dejson.Crafting.rows;
import static dev.golem.core.dejson.Crafting.shaped;
import static dev.golem.core.dejson.Crafting.shapeless;

/**
 * The 1.7 vanilla recipes that took a dye, as Forge's {@code OreDictionary.initVanillaEntries} rewrote them to
 * {@code dyeX} ore names: so every item in a {@code c:dyes/<colour>} tag (HBM's coal dust, ashes, tars, ...) dyes as in
 * 1.7. Only 1.7's recipes ({@code RecipesDyes}, the book and quill); special recipes (leather, fireworks) stayed
 * item-only there and are not repeated. 1.7 dyed white wool only, and Forge also turned glass into
 * {@code blockGlassColorless}.
 */
public final class OreDyeRecipes {

    private static final String NS = "hbm";
    private static final String[] COLOURS = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink",
            "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"};
    private static boolean declared;

    private OreDyeRecipes() {}

    public static void declare() {
        if (declared) return;
        declared = true;
        for (String colour : COLOURS) {
            String dye = dye(colour);
            shapeless(NS, colour + "_wool_from_ore_dye", "minecraft:" + colour + "_wool", dye, "minecraft:white_wool");
            shaped(NS, colour + "_terracotta_from_ore_dye", "minecraft:" + colour + "_terracotta", 8,
                    rows("###", "#X#", "###"), "#", "minecraft:terracotta", "X", dye);
            shaped(NS, colour + "_stained_glass_from_ore_dye", "minecraft:" + colour + "_stained_glass", 8,
                    rows("###", "#X#", "###"), "#", "#c:glass_blocks/colorless", "X", dye);
        }
        // RecipesDyes, in 1.7's order
        mix("pink", 2, "red", "white");
        mix("orange", 2, "red", "yellow");
        mix("lime", 2, "green", "white");
        mix("gray", 2, "black", "white");
        mix("light_gray", 2, "gray", "white");
        mix("light_gray", 3, "black", "white", "white");
        mix("light_blue", 2, "blue", "white");
        mix("cyan", 2, "blue", "green");
        mix("purple", 2, "blue", "red");
        mix("magenta", 2, "purple", "pink");
        mix("magenta", 3, "blue", "red", "pink");
        mix("magenta", 4, "blue", "red", "red", "white");
        // CraftingManager: book, ink sac (dye 0), feather
        shapeless(NS, "writable_book_from_ore_dye", "minecraft:writable_book",
                "minecraft:book", dye("black"), "minecraft:feather");
    }

    private static void mix(String result, int count, String... colours) {
        String[] dyes = new String[colours.length];
        for (int i = 0; i < colours.length; i++) dyes[i] = dye(colours[i]);
        shapeless(NS, result + "_dye_from_ore_dyes_" + colours.length, "minecraft:" + result + "_dye", count, dyes);
    }

    private static String dye(String colour) {
        return "#c:dyes/" + colour;
    }
}
