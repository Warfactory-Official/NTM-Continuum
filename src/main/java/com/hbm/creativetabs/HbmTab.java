package com.hbm.creativetabs;

import dev.golem.core.registry.RegistryObject;
import dev.golem.core.registry.TabTarget;
import net.minecraft.world.item.Item;

/**
 * Single creative tab holding only the 11 nuclear bombs, their component items, and detonators.
 */
public enum HbmTab implements TabTarget {

    BOMBS("bombs");

    public final String id;

    HbmTab(String id) {
        this.id = id;
    }

    @Override
    public void list(RegistryObject<? extends Item> item) {
        ModTabs.addTo(this, item);
    }
}
