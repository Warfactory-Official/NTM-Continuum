package com.hbm.items;

import com.hbm.Constants;
import com.hbm.creativetabs.HbmTab;
import com.hbm.registration.Presets;
import com.hbm.registration.Reg;
import dev.golem.core.registry.DeferredRegister;
import dev.golem.core.registry.RegistryObject;
import net.minecraft.world.item.Item;

/**
 * The three quad breeding rods used to assemble The Prototype nuclear bomb.
 */
public final class ModNuclearMiscItems {
    private ModNuclearMiscItems() {}

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Constants.MOD_ID);
    private static final Reg REG = Reg.of(ITEMS);

    public static final RegistryObject<Item> rod_quad_uranium = REG.simpleItem("rod_quad_uranium", p -> p)
            .transform(Presets.sprite()).tab(HbmTab.BOMBS);
    public static final RegistryObject<Item> rod_quad_lead = REG.simpleItem("rod_quad_lead", p -> p)
            .transform(Presets.sprite()).tab(HbmTab.BOMBS);
    public static final RegistryObject<Item> rod_quad_np237 = REG.simpleItem("rod_quad_np237", p -> p)
            .transform(Presets.sprite()).tab(HbmTab.BOMBS);

    public static void init() {}
}
