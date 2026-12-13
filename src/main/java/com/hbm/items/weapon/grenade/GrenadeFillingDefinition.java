package com.hbm.items.weapon.grenade;

import com.hbm.entity.grenade.EntityGrenadeUniversal;
import net.minecraft.resources.Identifier;

/**
 * One universal grenade filling: its id, part item, colours, the shells it fits and its detonation. The 1.7
 * {@link ItemGrenadeFilling.EnumGrenadeFilling} constants are definitions; another mod registers its own immutable
 * singletons through {@link GrenadeFillings#register}, with a part item that is an {@link ItemGrenadeFilling} of
 * that definition so the grenade assembly accepts it.
 */
public interface GrenadeFillingDefinition {

    /** The stack data spelling: HBM's own fillings by bare path, every other one by full id. */
    Identifier id();

    int bodyColor();

    int labelColor();

    ItemGrenadeFilling item();

    boolean compatible(ItemGrenadeShell.EnumGrenadeShell shell);

    /** Detonates {@code grenade}, already discarded, before its extra fires; called on the server. */
    void explode(EntityGrenadeUniversal grenade);
}
