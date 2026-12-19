package com.hbm.handler.jei;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.special.ItemCell;
import dev.golem.core.viewer.ViewerPlugin;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/**
 * Minimal recipe-viewer declaration shared by JEI, REI and EMI for the nuclear-bombs-only build:
 * ensures all bomb fluid cells are listed and distinguishable via {@link HbmViewerSubtypes}.
 */
public final class HbmRecipeViewer implements ViewerPlugin {

    public static final HbmRecipeViewer INSTANCE = new HbmRecipeViewer();

    private HbmRecipeViewer() {}

    @Override
    public void ingredients(Ingredients reg) {
        List<ItemStack> cells = new ArrayList<>();
        for (FluidType fluid : new FluidType[]{Fluids.DEUTERIUM, Fluids.TRITIUM, Fluids.SAS3, Fluids.AMAT, Fluids.ASCHRAB}) {
            cells.add(ItemCell.getFullCell(fluid));
        }
        reg.addItemStacks(cells);
    }

    @Override
    public void categories(Categories reg) {}

    @Override
    public void recipes(Recipes reg) {}

    @Override
    public void stations(Stations reg) {}
}
