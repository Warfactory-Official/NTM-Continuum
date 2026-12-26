package com.hbm.client.model;

import dev.golem.core.Ids;
import dev.golem.core.client.UnbakedModels;

/** Registers HBM's grouped OBJ resources with the shared native model bakers. */
public final class ObjBlockModels {
    private static boolean installed;

    private ObjBlockModels() {}

    public static synchronized void install() {
        if (installed) return;
        UnbakedModels.registerGroups(Ids.of("hbm", "obj"), WavefrontObj::load);
        installed = true;
    }
}
