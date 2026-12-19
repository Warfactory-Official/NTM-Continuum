package com.hbm.hazard;

public final class Hazards {

    private Hazards() {}

    private static boolean done = false;

    public static void init() {
        if (done) return;
        done = true;
        HazardRegistry.registerTrafos();
        HazardSystem.install();
    }
}
