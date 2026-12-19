package com.hbm.api.data;

public final class HbmDataMaps {

    private HbmDataMaps() {}

    public static void declare() {
        HazardDataMaps.declare();
        WorldDataMaps.declare();
        MachineDataMaps.declare();
        RadiationDataMaps.declare();
    }
}
