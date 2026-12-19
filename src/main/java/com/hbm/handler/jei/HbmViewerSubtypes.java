package com.hbm.handler.jei;

import com.hbm.items.ModDataComponents;
import com.hbm.items.ModSingularityItems;
import dev.golem.core.viewer.Subtypes;

/**
 * The HBM items whose stacks a recipe viewer must keep apart (JEI subtypes, REI item comparators, EMI comparison),
 * declared once for all three viewers. Keeps the five bomb fluid cell variants distinct.
 */
public final class HbmViewerSubtypes {

    private HbmViewerSubtypes() {}

    public static void register(Subtypes reg) {
        reg.components(ModSingularityItems.cell.get(),
                ModDataComponents.FLUID, ModDataComponents.FLUID_AMOUNT);
    }
}
