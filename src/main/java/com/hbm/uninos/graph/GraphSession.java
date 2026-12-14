package com.hbm.uninos.graph;

import com.hbm.Constants;
import dev.golem.core.platform.Lifecycle;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Whether this world's last session ended without its final save. A marker file exists while graphs are in use and is
 * deleted once the overworld unloads, which is after the levels are saved.
 */
final class GraphSession {

    private static final String MARKER = "hbm_graphs_in_use";
    private static final Map<MinecraftServer, Boolean> UNCLEAN = new WeakHashMap<>();
    private static boolean installed;

    private GraphSession() {}

    static boolean lastEndedUnclean(MinecraftServer server) {
        Boolean known = UNCLEAN.get(server);
        if (known != null) return known;
        if (!installed) {
            installed = true;
            Lifecycle.onLevelUnload((stopping, level) -> {
                if (level.dimension() != Level.OVERWORLD || UNCLEAN.remove(stopping) == null) return;
                try {
                    Files.deleteIfExists(marker(stopping));
                } catch (IOException e) {
                    Constants.LOG.warn("Could not delete {}", marker(stopping), e);
                }
            });
        }
        Path marker = marker(server);
        boolean unclean = Files.exists(marker);
        try {
            Files.writeString(marker, "");
        } catch (IOException e) {
            Constants.LOG.warn("Could not write {}", marker, e);
        }
        if (unclean) Constants.LOG.warn("The last session of this world ended without saving; network cells are checked as chunks load");
        UNCLEAN.put(server, unclean);
        return unclean;
    }

    private static Path marker(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(MARKER);
    }
}
