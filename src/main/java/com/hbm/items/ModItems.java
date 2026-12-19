package com.hbm.items;

import com.hbm.Constants;
import com.hbm.creativetabs.HbmTab;
import com.hbm.items.special.ItemCustomLore;
import com.hbm.registration.Presets;
import com.hbm.registration.Reg;
import dev.golem.core.registry.DeferredRegister;
import dev.golem.core.registry.RegistryObject;
import java.util.function.UnaryOperator;
import net.minecraft.world.item.Item;

/**
 * Nuclear bomb fuel/trigger items plus fallout block drops.
 */
public final class ModItems {

    private ModItems() {}

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Constants.MOD_ID);
    private static final Reg REG = Reg.of(ITEMS);

    private static Reg.Handle<Item> item(String name, HbmTab tab, UnaryOperator<Item.Properties> props) {
        return REG.simpleItem(name, props).tab(tab);
    }

    private static Reg.Handle<ItemCustomLore> lore(String name, HbmTab tab, UnaryOperator<Item.Properties> props) {
        return REG.item(name, ItemCustomLore::new, props).tab(tab);
    }

    // Balefire Bomb (nuke_fstbmb) components
    public static final RegistryObject<Item> battery_trixite = item("battery_trixite", HbmTab.BOMBS, p -> p.stacksTo(1)).transform(Presets.sprite());
    public static final RegistryObject<Item> battery_spark = item("battery_spark", HbmTab.BOMBS, p -> p.stacksTo(1)).transform(Presets.sprite());
    public static final RegistryObject<ItemCustomLore> egg_balefire = lore("egg_balefire", HbmTab.BOMBS, p -> p.stacksTo(1)).transform(Presets.sprite());
    public static final RegistryObject<ItemCustomLore> egg_balefire_shard = lore("egg_balefire_shard", HbmTab.BOMBS, p -> p.stacksTo(16)).transform(Presets.sprite());

    // Prototype trigger tool
    public static final RegistryObject<ItemCustomLore> igniter = lore("igniter", HbmTab.BOMBS, p -> p.stacksTo(1)).transform(Presets.handheld("hbm:items/trigger"));

    // Custom Nuke dedicated charges & falling-bomb modifier
    public static final RegistryObject<ItemCustomLore> custom_tnt = lore("custom_tnt", HbmTab.BOMBS, p -> p.stacksTo(1)).transform(Presets.sprite());
    public static final RegistryObject<ItemCustomLore> custom_nuke = lore("custom_nuke", HbmTab.BOMBS, p -> p.stacksTo(1)).transform(Presets.sprite());
    public static final RegistryObject<ItemCustomLore> custom_hydro = lore("custom_hydro", HbmTab.BOMBS, p -> p.stacksTo(1)).transform(Presets.sprite());
    public static final RegistryObject<ItemCustomLore> custom_amat = lore("custom_amat", HbmTab.BOMBS, p -> p.stacksTo(1)).transform(Presets.sprite());
    public static final RegistryObject<ItemCustomLore> custom_dirty = lore("custom_dirty", HbmTab.BOMBS, p -> p.stacksTo(1)).transform(Presets.sprite());
    public static final RegistryObject<ItemCustomLore> custom_schrab = lore("custom_schrab", HbmTab.BOMBS, p -> p.stacksTo(1)).transform(Presets.sprite());
    public static final RegistryObject<ItemCustomLore> custom_sol = lore("custom_sol", HbmTab.BOMBS, p -> p.stacksTo(1)).transform(Presets.sprite());
    public static final RegistryObject<ItemCustomLore> custom_euph = lore("custom_euph", HbmTab.BOMBS, p -> p.stacksTo(1)).transform(Presets.sprite());
    public static final RegistryObject<ItemCustomLore> custom_fall = lore("custom_fall", HbmTab.BOMBS, p -> p.stacksTo(1)).transform(Presets.sprite());

    // Fallout block drops (not listed in creative tab)
    public static final RegistryObject<Item> falloutitem = REG.simpleItem("falloutitem", p -> p).transform(Presets.sprite("hbm:items/fallout"));
    public static final RegistryObject<Item> trinitite = REG.simpleItem("trinitite", p -> p).transform(Presets.sprite());
    public static final RegistryObject<ItemCustomLore> burnt_bark = REG.item("burnt_bark", ItemCustomLore::new).transform(Presets.sprite());

    public static void init() {}
}
