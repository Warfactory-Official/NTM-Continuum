package com.hbm.gametest;

import com.hbm.blocks.ModDecoContent;
import com.hbm.blocks.generic.DungeonSpawner.EnumSpawnerType;
import com.hbm.capability.HbmLivingProps;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.recipes.HydrotreatingRecipes;
import com.hbm.inventory.recipes.PedestalRecipes;
import com.hbm.inventory.recipes.PlasmaForgeRecipes;
import com.hbm.inventory.recipes.RockMillRecipes;
import com.hbm.inventory.recipes.SpaceAssemblerRecipes;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.items.ModSingularityItems;
import com.hbm.items.ModTerrainItems;
import com.hbm.util.EnumUtil;
import dev.golem.core.Ids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;

/** 1.7 X5894: singularity items and recipes, bog dirt and anthrax, the altar spawner and the red key pedestal recipe. */
public final class X5894ContentGameTests {

    private X5894ContentGameTests() {}

    public static void singularities(GameTestHelper helper) {
        for (String id : new String[] {"singularity", "singularity_counter_resonant", "singularity_super_heated", "black_hole",
                "plate_fuel_u233", "waste_plate_u233"}) {
            helper.assertFalse(BuiltInRegistries.ITEM.containsKey(Ids.of("hbm", id)), "1.7 removed hbm:" + id);
        }
        GenericRecipe space = SpaceAssemblerRecipes.INSTANCE.getRecipe("space.singularity");
        helper.assertTrue(space != null && space.outputItem[0].is(ModSingularityItems.singularity_standard.get()),
                "the 0G assembler turns the orbital assembly into a singularity container");
        GenericRecipe bhole = PlasmaForgeRecipes.INSTANCE.getRecipe("plsm.bhole");
        helper.assertTrue(bhole != null && bhole.outputItem[0].is(ModSingularityItems.singularity_bhole.get()),
                "the plasma forge turns a container into a black hole");
        helper.succeed();
    }

    public static void bogDirtAndAnthrax(GameTestHelper helper) {
        GenericRecipe swamp = RockMillRecipes.INSTANCE.getRecipe("rock.swamp");
        helper.assertTrue(swamp != null && swamp.inputItem[0].matchesRecipe(ModDecoContent.dirt_swamp.get().asItem().getDefaultInstance(), false),
                "the rock mill crushes bog dirt");

        helper.assertTrue(ModTerrainItems.bacteria_anthrax_inert.get() != null, "inert anthrax is registered");
        var pig = helper.spawn(EntityType.PIG, new BlockPos(1, 1, 1));
        pig.setHealth(5F);
        HbmLivingProps.applyAnthrax(pig);
        pig.heal(4F);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(HbmLivingProps.hasAnthrax(pig), "anthrax lasts 300 ticks");
            helper.assertTrue(pig.getHealth() <= 5F, "an infected entity cannot regenerate, health " + pig.getHealth());
            pig.discard();
            helper.succeed();
        });
    }

    public static void altarAndPedestal(GameTestHelper helper) {
        helper.assertTrue(EnumUtil.grabEnumSafely(EnumSpawnerType.class, 1) == EnumSpawnerType.ALTAR,
                "1.7 structure files store the altar spawner as type 1");
        helper.assertTrue(PedestalRecipes.recipes().stream().anyMatch(r -> r.output.equals("hbm:key_red")),
                "the red key is a pedestal recipe");
        HydrotreatingRecipes.HydrotreatingRecipe flue = HydrotreatingRecipes.getOutput(Fluids.FLUE);
        helper.assertTrue(flue != null && flue.out1().type == Fluids.CARBONDIOXIDE, "flue gas hydrotreats into CO2");
        helper.succeed();
    }
}
