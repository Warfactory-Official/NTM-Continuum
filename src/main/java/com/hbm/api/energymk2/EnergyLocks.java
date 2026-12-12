package com.hbm.api.energymk2;

import dev.golem.core.hook.Hook;
import java.util.function.Predicate;

public final class EnergyLocks {

    private EnergyLocks() {}

    /** Any true answer: {@code handler} neither takes nor gives power, on HBM nets or through foreign energy. */
    public static final Hook<Predicate<IEnergyHandlerMK2>> LOCKED = Hook.notifying();

    public static boolean locked(IEnergyHandlerMK2 handler) {
        if (LOCKED.isEmpty()) return false;
        for (Predicate<IEnergyHandlerMK2> listener : LOCKED) {
            if (listener.test(handler)) return true;
        }
        return false;
    }
}
