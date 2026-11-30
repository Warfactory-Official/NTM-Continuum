package com.hbm.client;

import com.hbm.client.render.HbmBlockEntityRenderers;
import com.hbm.tileentity.ModNuclearMiscBlockEntities;
import com.hbm.inventory.ModNuclearMiscMenus;
import com.hbm.client.render.RenderBreeder;
import com.hbm.client.render.RenderRadiolysis;
import com.hbm.client.render.RenderSmallReactor;
import com.hbm.inventory.gui.GUIMachineReactorBreeding;
import com.hbm.inventory.gui.GUIRadiolysis;

/** Screens and block-entity renderers for the miscellaneous nuclear machines. */
public final class NuclearMiscClientRegistrations {
    private NuclearMiscClientRegistrations() {}

    public static void registerScreens(HbmClientRegistrations.ScreenSink sink) {
        sink.register(ModNuclearMiscMenus.RADIOLYSIS.get(), GUIRadiolysis::new);
        sink.register(ModNuclearMiscMenus.REACTOR_BREEDING.get(), GUIMachineReactorBreeding::new);
    }

    public static void registerRenderers(HbmBlockEntityRenderers.Sink sink) {
        HbmBlockEntityRenderers.regGem(sink, ModNuclearMiscBlockEntities.RADIOLYSIS.get(), RenderRadiolysis::new);
        HbmBlockEntityRenderers.regGem(sink, ModNuclearMiscBlockEntities.REACTOR_BREEDING.get(), RenderBreeder::new);
        HbmBlockEntityRenderers.regGem(sink, ModNuclearMiscBlockEntities.REACTOR_RESEARCH.get(), RenderSmallReactor::new);
    }
}
