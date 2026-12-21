package com.hbm.advancement;

import dev.golem.core.world.Regions;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;

/** Shared 1.7-era advancement award shapes; each event supplies its own award action. */
public final class AwardRegions {

    private AwardRegions() {}

    public static void nearby(ServerLevel level, AABB box, Consumer<ServerPlayer> award) {
        Regions.onMain(level, null, () -> {
            for (ServerPlayer player : level.players()) {
                // getEntitiesOfClass's default predicate skipped spectators
                if (!player.isSpectator() && player.getBoundingBox().intersects(box)) award.accept(player);
            }
        });
    }

    public static void within(ServerLevel level, double x, double y, double z, double radius,
                              Consumer<ServerPlayer> award) {
        nearby(level, new AABB(x, y, z, x, y, z).inflate(radius), award);
    }

    public static void inLevel(ServerLevel level, Consumer<ServerPlayer> award) {
        Regions.onMain(level, null, () -> {
            for (ServerPlayer player : level.players()) award.accept(player);
        });
    }
}
