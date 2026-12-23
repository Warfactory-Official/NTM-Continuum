package com.hbm.client.render.entity;

import com.hbm.entity.mob.EntityMass;
import com.hbm.entity.mob.EntityMass.MassFragment;
import com.hbm.lib.Library;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.golem.core.render.CameraInfo;
import dev.golem.core.render.CompatEntityRenderState;
import dev.golem.core.render.CompatEntityRenderer;
import dev.golem.core.render.CompatRenderTypes;
import dev.golem.core.render.SubmitSink;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** 1.7 {@code RenderMass}: every fragment drawn at its interpolated offset and spin, culling off. */
public class RenderMass extends CompatEntityRenderer<EntityMass, RenderMass.State> {

    protected static final RenderType TYPE = CompatRenderTypes.entityCutoutNoCull(Library.id("textures/entity/mass.png"));
    protected static final float SCALE = 0.75F;

    public RenderMass(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extract(EntityMass entity, State state, float partialTicks) {
        int count = entity.frags.size();
        if (state.parts.length != count) {
            state.parts = new String[count];
            state.transforms = new float[count * 6];
        }
        for (int i = 0; i < count; i++) {
            MassFragment frag = entity.frags.get(i);
            state.parts[i] = frag.type.model;
            float[] t = state.transforms;
            t[i * 6] = (float) (frag.prevX + (frag.posX - frag.prevX) * partialTicks);
            t[i * 6 + 1] = (float) (frag.prevY + (frag.posY - frag.prevY) * partialTicks);
            t[i * 6 + 2] = (float) (frag.prevZ + (frag.posZ - frag.prevZ) * partialTicks);
            t[i * 6 + 3] = (float) (frag.prevYaw + (frag.yaw - frag.prevYaw) * partialTicks);
            t[i * 6 + 4] = (float) (frag.prevPitch + (frag.pitch - frag.prevPitch) * partialTicks);
            t[i * 6 + 5] = (float) (frag.prevRoll + (frag.roll - frag.prevRoll) * partialTicks);
        }
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitSink sink, CameraInfo camera) {
        int light = state.lightCoords;
        poseStack.pushPose();
        poseStack.translate(0F, 1.5F, 0F);
        float[] t = state.transforms;
        for (int i = 0; i < state.parts.length; i++) {
            String part = state.parts[i];
            poseStack.pushPose();
            poseStack.translate(t[i * 6], t[i * 6 + 1], t[i * 6 + 2]);
            poseStack.mulPose(Axis.ZP.rotationDegrees(t[i * 6 + 4]));
            poseStack.mulPose(Axis.YP.rotationDegrees(t[i * 6 + 3]));
            poseStack.mulPose(Axis.XP.rotationDegrees(t[i * 6 + 5]));
            poseStack.scale(SCALE, SCALE, SCALE);
            sink.submitCustomGeometry(poseStack, TYPE, (pose, buffer) ->
                    NtmEntityModels.MASS.renderPart(part, pose, buffer, light, OverlayTexture.NO_OVERLAY));
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    public static final class State extends CompatEntityRenderState {
        String[] parts = new String[0];
        float[] transforms = new float[0];
    }
}
