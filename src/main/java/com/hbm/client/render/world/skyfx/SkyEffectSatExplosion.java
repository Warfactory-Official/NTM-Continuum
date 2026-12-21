package com.hbm.client.render.world.skyfx;

import com.hbm.Constants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.golem.core.Ids;
import dev.golem.core.render.CompatRenderTypes;
import dev.golem.core.render.Vertexes;
import dev.golem.core.render.WorldEffects;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/** 1.7 {@code SkyEffectSatExplosion}: a flash and a widening shockwave in the sky, additive, for ten seconds. */
public class SkyEffectSatExplosion extends SkyEffect {

    protected static final Identifier FLASH_TEX = Ids.of(Constants.MOD_ID, "textures/particle/flare.png");
    protected static final Identifier WAVE_TEX = Ids.of(Constants.MOD_ID, "textures/particle/shockwave.png");

    public SkyEffectSatExplosion(ClientLevel world) {
        super(world);
    }

    @Override
    public void updateTick() {
        super.updateTick();

        if (this.ticksExisted >= 200) this.expire();
    }

    @Override
    public void renderTick(PoseStack pose, float interp) {
        double x = prevPosX + (posX - prevPosX) * interp;
        double y = prevPosY + (posY - prevPosY) * interp;
        double z = prevPosZ + (posZ - prevPosZ) * interp;

        float waveSize = (float) ((ticksExisted + interp) / 200D * 15);
        float flashSize = (float) (15D - (ticksExisted + interp) / 100F);
        float arcSize = (float) ((ticksExisted + interp) / 2.5D + 10);
        float waveAlpha = 1F - (ticksExisted + interp) / 200F;
        float flashAlpha = 1F - (ticksExisted + interp) / 200F;
        float arcAlpha = 1F - (ticksExisted + interp) / 40F;

        pose.pushPose();
        pose.translate(x, y, z);
        WorldEffects.submit(pose, CompatRenderTypes.flare(WAVE_TEX), 1,
                (p, buffer) -> square(p, buffer, 0, waveSize, waveAlpha * 0.5F));
        pose.translate(0, -1, 0);
        WorldEffects.submit(pose, CompatRenderTypes.flare(FLASH_TEX), 1, (p, buffer) -> {
            square(p, buffer, 0, flashSize, flashAlpha);
            square(p, buffer, 0, arcSize, arcAlpha);
        });
        pose.popPose();
    }

    protected static void square(PoseStack.Pose p, VertexConsumer buffer, float y, float size, float alpha) {
        // 1.7 Tessellator clamps each colour channel to 0..255
        float a = Math.max(0F, Math.min(1F, alpha));
        vertex(p, buffer, -size, y, -size, 0, 0, a);
        vertex(p, buffer, size, y, -size, 1, 0, a);
        vertex(p, buffer, size, y, size, 1, 1, a);
        vertex(p, buffer, -size, y, size, 0, 1, a);
    }

    protected static void vertex(PoseStack.Pose p, VertexConsumer buffer, float x, float y, float z, float u, float v,
                               float alpha) {
        Vertexes.vertex(buffer, p, x, y, z, 1F, 1F, 1F, alpha, u, v, OverlayTexture.NO_OVERLAY, 0x00F000F0, 0F, 1F, 0F);
    }
}
