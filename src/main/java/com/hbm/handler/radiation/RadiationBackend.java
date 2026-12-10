package com.hbm.handler.radiation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Replacement chunk radiation field; installed through {@link RadiationSystemNT#installBackend}. */
public interface RadiationBackend {

    double getRadiation(ServerLevel level, BlockPos pos);

    void setRadiation(ServerLevel level, BlockPos pos, double amount);

    void incrementRad(ServerLevel level, BlockPos pos, double amount, double max);

    void decrementRad(ServerLevel level, BlockPos pos, double amount);

    void clear(ServerLevel level);

    void markSectionForRebuild(ServerLevel level, BlockPos pos);

    void markAllForRebuild();

    void forEachChunkMax(ServerLevel level, RadiationSystemNT.ChunkMaxConsumer consumer);
}
