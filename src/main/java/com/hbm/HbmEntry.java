package com.hbm;

import com.hbm.api.data.HbmDataMaps;
import com.hbm.api.script.HbmScripts;
import com.hbm.handler.ExplosivesEntityHooks;
import com.hbm.hazard.Hazards;
import com.hbm.packet.HbmPackets;
import dev.golem.core.platform.ModEntry;
import dev.golem.core.world.EntityTicks;

public class HbmEntry implements ModEntry {

    @Override
    public void declare() {
        CommonClass.init();
        HbmPackets.declare();
        HbmDataMaps.declare();
        HbmScripts.declare();
    }

    @Override
    public void registered() {
        EntityTicks.AFTER.register(ExplosivesEntityHooks::tick);
        Hazards.init();
    }
}
