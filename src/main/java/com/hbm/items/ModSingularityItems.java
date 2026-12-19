package com.hbm.items;

import com.hbm.Constants;
import com.hbm.creativetabs.HbmTab;
import com.hbm.creativetabs.ModTabs;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.special.CellVariants;
import com.hbm.items.special.ItemCell;
import com.hbm.registration.Reg;
import dev.golem.core.dejson.Models;
import dev.golem.core.registry.DeferredRegister;
import dev.golem.core.registry.RegistryObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/**
 * Fluid cells used by The Prototype (SAS3) and Custom Nuke (Deuterium, Tritium, Antimatter, SAS3, Anti-Schrabidium).
 */
public final class ModSingularityItems {
    private ModSingularityItems() {}

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Constants.MOD_ID);
    private static final Reg REG = Reg.of(ITEMS);

    public static final RegistryObject<ItemCell> cell = REG.item("cell", ItemCell::new)
            .icon(d -> d.models(cellModels()).selects(Constants.MOD_ID + ":model_state"));

    private static Models.Group cellModels() {
        Models.Group models = Models.group();
        String[] names = CellVariants.NAMES;
        for (int i = 0; i < names.length; i++) {
            models = models.and(i == 0 ? "" : "_" + names[i], Models.generated(Constants.MOD_ID + ":items/cell_" + names[i]));
        }
        return models;
    }

    static {
        ModTabs.addTo(HbmTab.BOMBS, cell);
        ModTabs.displayStacks(HbmTab.BOMBS, cell, ModSingularityItems::cellStacks);
    }

    private static List<ItemStack> cellStacks() {
        List<ItemStack> stacks = new ArrayList<>();
        for (FluidType fluid : new FluidType[]{Fluids.DEUTERIUM, Fluids.TRITIUM, Fluids.SAS3, Fluids.AMAT, Fluids.ASCHRAB}) {
            stacks.add(ItemCell.getFullCell(fluid));
        }
        return stacks;
    }

    public static void init() {}
}
