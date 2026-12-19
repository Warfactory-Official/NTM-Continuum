package com.hbm.items;

import com.hbm.Constants;
import com.hbm.creativetabs.HbmTab;
import com.hbm.items.tool.ItemDetonator;
import com.hbm.registration.Presets;
import com.hbm.registration.Reg;
import dev.golem.core.registry.DeferredRegister;
import dev.golem.core.registry.RegistryObject;

/**
 * Standard remote detonator for triggering nuclear bombs.
 */
public final class ModMissileItems {
    private ModMissileItems() {}

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Constants.MOD_ID);
    private static final Reg REG = Reg.of(ITEMS);

    public static final RegistryObject<ItemDetonator> detonator =
            REG.item("detonator", ItemDetonator::new).transform(Presets.handheld()).tab(HbmTab.BOMBS);

    public static void init() {}
}
