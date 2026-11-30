package com.hbm.items;

import com.hbm.Constants;
import com.hbm.creativetabs.HbmTab;
import com.hbm.registration.Presets;
import com.hbm.registration.Reg;
import dev.golem.core.registry.DeferredRegister;
import dev.golem.core.registry.RegistryObject;
import net.minecraft.world.item.Item;

/** 1.7 {@code plant_item} and {@code bacteria} ({@code ItemEnumMulti} families), flattened to one item per type in the parts tab. */
public final class ModTerrainItems {

    private ModTerrainItems() {}

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Constants.MOD_ID);
    private static final Reg REG = Reg.of(ITEMS);

    public static final RegistryObject<Item> plant_item_tobacco = item("plant_item_tobacco");
    public static final RegistryObject<Item> plant_item_rope = item("plant_item_rope");
    public static final RegistryObject<Item> plant_item_mustardwillow = item("plant_item_mustardwillow");

    // 1.7 bacteria, ItemEnumMulti over EnumBacteriaType
    public static final RegistryObject<Item> bacteria_agar = bacteria("agar");
    public static final RegistryObject<Item> bacteria_anthrax_inert = bacteria("anthrax_inert");
    public static final RegistryObject<Item> bacteria_anthrax_dead = bacteria("anthrax_dead");
    public static final RegistryObject<Item> bacteria_anthrax_mutated = bacteria("anthrax_mutated");

    /** The flat 1.7 sprite under its dotted name ({@code plant_item.tobacco}). */
    private static RegistryObject<Item> item(String id) {
        return REG.item(id)
                .transform(Presets.sprite("hbm:items/plant_item." + id.substring("plant_item_".length())))
                .tab(HbmTab.MATERIALS);
    }

    private static RegistryObject<Item> bacteria(String type) {
        return REG.item("bacteria_" + type).transform(Presets.sprite("hbm:items/bacteria." + type)).tab(HbmTab.MATERIALS);
    }

    public static void init() {}
}
