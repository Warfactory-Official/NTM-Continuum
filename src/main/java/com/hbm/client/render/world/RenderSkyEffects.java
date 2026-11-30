package com.hbm.client.render.world;

import com.hbm.Constants;
import com.hbm.client.render.world.skyfx.SkyEffect;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.golem.core.client.ClientResourceReloads;
import dev.golem.core.client.ClientTicks;
import dev.golem.core.client.Frames;
import dev.golem.core.render.WorldEffects;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/** 1.7 {@code RenderSkyEffects}: the client's list of sky effects, ticked and drawn after the world. */
public final class RenderSkyEffects {

    public static final RenderSkyEffects RENDER_INSTANCE = new RenderSkyEffects();

    private final List<SkyEffect> effectList = new ArrayList<>();
    private ClientLevel activeLevel;
    private boolean registered;

    private RenderSkyEffects() {}

    public void register() {
        if (registered) return;
        registered = true;
        WorldEffects.init();
        ClientTicks.onStartTick(this::clientTick);
        WorldEffects.onBegin(camera -> renderWorldLast(Frames.partialTick()));
        ClientResourceReloads.register(Constants.MOD_ID, "sky_effects", effectList::clear);
    }

    /** Effects of another level than the one being drawn are dropped, as 1.7 dropped another dimension's. */
    public void addEffect(SkyEffect fx) {
        if (fx.world != activeLevel) return;
        effectList.add(fx);
    }

    public int active() {
        return effectList.size();
    }

    private void clientTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != activeLevel) {
            activeLevel = mc.level;
            effectList.clear();
        }
        if (mc.isPaused() || mc.level == null) return;

        effectList.removeIf(SkyEffect::getExpired);
        for (SkyEffect fx : effectList) fx.updateTick();
    }

    private void renderWorldLast(float interp) {
        if (Minecraft.getInstance().level != activeLevel) return;
        PoseStack pose = new PoseStack();
        for (SkyEffect fx : effectList) fx.renderTick(pose, interp);
    }
}
