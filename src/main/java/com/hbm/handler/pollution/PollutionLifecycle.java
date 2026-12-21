package com.hbm.handler.pollution;

import com.hbm.uninos.NetInbox;
import dev.golem.core.platform.Lifecycle;
import dev.golem.core.world.Regions;
import net.minecraft.server.level.ServerLevel;

/** Loader-neutral bootstrap for the pollution field's server-side driver. */
public final class PollutionLifecycle {
    private static boolean initialized;
    private PollutionLifecycle() {}
    public static void init() {
        if (initialized) return;
        initialized = true;
        Lifecycle.onBeforeLevelTicks(server -> {
            if (!Regions.hosted()) return;
            for (ServerLevel level : server.getAllLevels()) PollutionSavedData.get(level);
        });
        NetInbox.install();
        NetInbox.exclusive(PollutionHandler::updateSystem, PollutionHandler::due, PollutionHandler::idle);
    }
}
