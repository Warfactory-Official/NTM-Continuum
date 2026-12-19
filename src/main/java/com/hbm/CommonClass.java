package com.hbm;

import com.hbm.blocks.MapColors;
import com.hbm.lib.IdConstants;
import com.hbm.main.MainRegistry;

public class CommonClass {

    public static final double ATTRIBUTE_CAP = 1_000_000.0D;

    public static void init() {
        MapColors.register();
        MainRegistry.bootstrap();
        IdConstants.install();
    }
}
