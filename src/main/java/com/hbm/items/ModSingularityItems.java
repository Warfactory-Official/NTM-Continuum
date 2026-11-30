package com.hbm.items;

import com.hbm.items.special.CellVariants;
import dev.golem.core.dejson.Models;
import com.hbm.registration.Reg;
import com.hbm.registration.Presets;
import com.hbm.Constants;
import com.hbm.creativetabs.HbmTab;
import com.hbm.creativetabs.ModTabs;
import com.hbm.items.special.ItemSingularity;
import com.hbm.items.special.ItemSingularity.EnumSingularityType;
import com.hbm.items.special.ItemCell;
import com.hbm.items.special.ItemAntimatterPellet;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.world.item.ItemStack;
import dev.golem.core.registry.DeferredRegister;
import dev.golem.core.registry.RegistryObject;

/** The cell, the antimatter pellet and the singularities: the drop items of the antimatter and singularity chain. */
public final class ModSingularityItems {
    private ModSingularityItems() {}

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Constants.MOD_ID);
    private static final Reg REG = Reg.of(ITEMS);

    /** The metadata cell required by the old antimatter-to-singularity production chain. */
    public static final RegistryObject<ItemCell> cell = REG.item("cell", ItemCell::new)
            .icon(d -> d.models(cellModels()).selects(Constants.MOD_ID + ":model_state"));

    /**
     * The fluid cell: {@code hbm:model_state} case <i>n</i> (computed from the fluid) is {@code CellVariants} <i>n</i>, the 1.7 cell item of that
     * declaration order (empty, uf6, puf6, antimatter, deuterium, tritium, sas3, anti_schrabidium). The
     * variant is the cell's own index, never the fluid id. See {@link com.hbm.items.special.CellVariants}.
     */
    private static Models.Group cellModels() {
        Models.Group models = Models.group();
        String[] names = CellVariants.NAMES;
        for (int i = 0; i < names.length; i++) {
            models = models.and(i == 0 ? "" : "_" + names[i], Models.generated(Constants.MOD_ID + ":items/cell_" + names[i]));
        }
        return models;
    }
    public static final RegistryObject<ItemAntimatterPellet> pellet_antimatter = REG.item(
                    "pellet_antimatter", p -> new ItemAntimatterPellet(ItemAntimatterPellet.properties(p)))
            .transform(Presets.sprite());

    // 1.7 ItemSingularity, one item per EnumSingularityType
    public static final RegistryObject<ItemSingularity> singularity_proto = register(EnumSingularityType.PROTO);
    public static final RegistryObject<ItemSingularity> singularity_standard = register(EnumSingularityType.STANDARD);
    public static final RegistryObject<ItemSingularity> singularity_bhole = register(EnumSingularityType.BHOLE);
    public static final RegistryObject<ItemSingularity> singularity_spark = register(EnumSingularityType.SPARK);

    static {
        ModTabs.addTo(HbmTab.CONTROL, cell);
        ModTabs.displayStacks(HbmTab.CONTROL, cell, ModSingularityItems::cellStacks);
        ModTabs.addTo(HbmTab.CONTROL, pellet_antimatter);
    }

    /** 1.7 registers one item per cell in this order: empty, uf6, puf6, deuterium, tritium, sas3, antimatter, anti-schrabidium. */
    private static List<ItemStack> cellStacks() {
        List<ItemStack> stacks = new ArrayList<>();
        stacks.add(new ItemStack(cell.get()));
        for (FluidType fluid : new FluidType[]{Fluids.UF6, Fluids.PUF6, Fluids.DEUTERIUM, Fluids.TRITIUM, Fluids.SAS3,
                Fluids.AMAT, Fluids.ASCHRAB}) {
            stacks.add(ItemCell.getFullCell(fluid));
        }
        return stacks;
    }

    private static RegistryObject<ItemSingularity> register(EnumSingularityType type) {
        String name = type.name().toLowerCase(Locale.ROOT);
        RegistryObject<ItemSingularity> item = REG.item("singularity_" + name,
                        p -> new ItemSingularity(ItemSingularity.properties(p), type))
                .transform(Presets.sprite("hbm:items/singularity." + name));
        ModTabs.addTo(HbmTab.CONTROL, item);
        return item;
    }

    public static ItemSingularity singularity(EnumSingularityType type) {
        return switch (type) {
            case PROTO -> singularity_proto.get();
            case STANDARD -> singularity_standard.get();
            case BHOLE -> singularity_bhole.get();
            case SPARK -> singularity_spark.get();
        };
    }

    public static void init() {}
}
