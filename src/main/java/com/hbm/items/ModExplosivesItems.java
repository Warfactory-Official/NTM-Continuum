package com.hbm.items;

import com.hbm.Constants;
import com.hbm.creativetabs.HbmTab;
import com.hbm.items.tool.ItemDropDetonator;
import com.hbm.items.tool.ItemLaserDetonator;
import com.hbm.items.tool.ItemMultiDetonator;
import com.hbm.registration.Presets;
import com.hbm.registration.Reg;
import dev.golem.core.registry.DeferredRegister;
import dev.golem.core.registry.RegistryObject;

/**
 * Multi, laser, and dead man's detonators for triggering nuclear bombs.
 */
public final class ModExplosivesItems {
    private ModExplosivesItems() {}

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Constants.MOD_ID);
    private static final Reg REG = Reg.of(ITEMS);

    public static final RegistryObject<ItemMultiDetonator> detonator_multi =
            REG.item("detonator_multi", ItemMultiDetonator::new).transform(Presets.handheld()).tab(HbmTab.BOMBS);
    public static final RegistryObject<ItemLaserDetonator> detonator_laser =
            REG.item("detonator_laser", ItemLaserDetonator::new).tab(HbmTab.BOMBS)
                    .andThen(h -> ItemRendererDeclarations.model(h.path(), "detonator_laser", "weapon_full3d"));
    public static final RegistryObject<ItemDropDetonator> detonator_deadman =
            REG.item("detonator_deadman", p -> new ItemDropDetonator(p, ItemDropDetonator.Kind.DEADMAN), p -> p)
                    .transform(Presets.handheld()).tab(HbmTab.BOMBS);
    public static final RegistryObject<ItemDropDetonator> detonator_de =
            REG.item("detonator_de", p -> new ItemDropDetonator(p, ItemDropDetonator.Kind.DE), p -> p)
                    .transform(Presets.handheld()).tab(HbmTab.BOMBS);

    public static void init() {
        Object touch = ItemMultiDetonator.POSITIONS;
    }
}
