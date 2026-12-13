package com.hbm.items.weapon.sedna;

import org.jspecify.annotations.Nullable;

/** Implemented on {@code ItemStack} by {@code MixinItemStack}; see {@link GunTimers}. */
public interface GunTickState {

    @Nullable GunTimers hbm$gunTimers();

    void hbm$setGunTimers(@Nullable GunTimers timers);
}
