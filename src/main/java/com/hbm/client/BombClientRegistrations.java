package com.hbm.client;

import com.hbm.Constants;
import com.hbm.blocks.bomb.NukeBombBlock;
import com.hbm.client.render.BombObjRenderer;
import com.hbm.client.render.HbmBlockEntityRenderers;
import com.hbm.inventory.ModMenus;
import com.hbm.inventory.gui.GUINukeMike;
import com.hbm.tileentity.ModBlockEntities;
import dev.golem.core.Ids;

public final class BombClientRegistrations {

    private BombClientRegistrations() {}

    public static void registerScreens(HbmClientRegistrations.ScreenSink sink) {
        sink.register(ModMenus.NUKE_MIKE.get(), GUINukeMike::new);
    }

    public static void registerBlockEntityRenderers(HbmBlockEntityRenderers.Sink sink) {
        sink.register(ModBlockEntities.NUKE_MIKE.get(), context -> new BombObjRenderer<>(
                Ids.of(Constants.MOD_ID, "models/bombs/ivymike.obj"),
                Ids.of(Constants.MOD_ID, "textures/models/bombs/ivymike.png"),
                1F, NukeBombBlock.FACING, 0F, 0F, 0F,
                90F, 270F, 180F, 0F));
    }
}
