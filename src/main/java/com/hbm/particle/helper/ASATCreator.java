package com.hbm.particle.helper;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** 1.7 {@code ASATCreator.composeEffect}: every player in the level sees the satellite break up. */
public final class ASATCreator {

    private ASATCreator() {
    }

    public static void composeEffect(ServerLevel level) {
        for (ServerPlayer player : level.players()) HbmEffectNT.ASAT.sendTo(player, 0, 0, 0, null);
    }
}
