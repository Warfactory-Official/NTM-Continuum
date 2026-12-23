package com.hbm.saveddata.satellites;

import com.hbm.saveddata.SatelliteSavedData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Ages out the two emission logs satellites read from; 1.7 {@code ModEventHandler} world tick (START phase):
 * the detector's bursts every tick, then every satellite's own tick, then the ray scanner's events once a second
 * on tick 10. Runs in the exclusive window.
 */
public final class SatelliteSystems {

    private SatelliteSystems() {}

    public static boolean due(MinecraftServer server) {
        if (SatelliteDetector.active() || SatelliteRayScan.active()) return true;
        for (ServerLevel level : server.getAllLevels()) {
            if (!SatelliteSavedData.get(level).sats.isEmpty()) return true;
        }
        return false;
    }

    public static void tickServer(MinecraftServer server) {
        SatelliteDetector.drainInbox();
        SatelliteRayScan.drainInbox();
        for (ServerLevel level : server.getAllLevels()) {
            SatelliteDetector.updateSystem(level);
            SatelliteSavedData.get(level).tick(level);
            if (level.getGameTime() % 20 == 10) SatelliteRayScan.updateSystem(level);
        }
    }
}
