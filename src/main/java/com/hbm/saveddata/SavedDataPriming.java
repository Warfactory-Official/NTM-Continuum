package com.hbm.saveddata;

import com.hbm.world.chunk.ForcedChunkData;
import com.hbm.world.chunk.PendingDetonations;
import dev.golem.core.platform.Lifecycle;
import dev.golem.core.world.Regions;
import net.minecraft.server.level.ServerLevel;

/** Hosted: main loads the satellite, annihilator and existing impact data of every level before region workers can miss. */
public final class SavedDataPriming {

    private static boolean installed;

    private SavedDataPriming() {}

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        Lifecycle.onBeforeLevelTicks(server -> {
            if (!Regions.hosted()) return;
            for (ServerLevel level : server.getAllLevels()) {
                SatelliteSavedData.get(level);
                AnnihilatorSavedData.getData(level);
                TomSaveData.publishIfPresent(level);
                ForcedChunkData.get(level);
                PendingDetonations.get(level);
            }
        });
    }
}
