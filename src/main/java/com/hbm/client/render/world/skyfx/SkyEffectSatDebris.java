package com.hbm.client.render.world.skyfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.golem.core.render.CompatRenderTypes;
import dev.golem.core.render.Vertexes;
import dev.golem.core.render.WorldEffects;
import net.minecraft.client.multiplayer.ClientLevel;

/** 1.7 {@code SkyEffectSatDebris}: a burning fragment streaking down, a tapered bar from white to dark grey. */
public class SkyEffectSatDebris extends SkyEffect {

    protected int lifetime;
    protected int burnDelay;

    public SkyEffectSatDebris(ClientLevel world) {
        super(world);

        this.lifetime = 900 + world.getRandom().nextInt(300);
        this.burnDelay = 200 + world.getRandom().nextInt(200);
    }

    @Override
    public void updateTick() {
        super.updateTick();

        if (this.ticksExisted > lifetime) this.expire();
    }

    @Override
    public void renderTick(PoseStack pose, float interp) {
        double x = prevPosX + (posX - prevPosX) * interp;
        double y = prevPosY + (posY - prevPosY) * interp;
        double z = prevPosZ + (posZ - prevPosZ) * interp;

        float angleYaw = prevYaw + (yaw - prevYaw) * interp;
        float anglePitch = prevPitch + (pitch - prevPitch) * interp;

        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.YP.rotationDegrees(angleYaw));
        pose.mulPose(Axis.ZP.rotationDegrees(anglePitch + 45));

        double alpha = ticksExisted < burnDelay ? 0D : ticksExisted > lifetime - 100
                ? 1D - (ticksExisted - lifetime + 100) / 100D : (ticksExisted - burnDelay) / (double) burnDelay;
        // 1.7 Tessellator clamps each colour channel to 0..255
        int alphaI = Math.max(0, Math.min(255, (int) (alpha * 255)));
        int dark = alphaI << 24 | 0x404040;
        int light = alphaI << 24 | 0xffffff;

        WorldEffects.submit(pose, CompatRenderTypes.translucentWithoutFog(), 1, (p, buffer) -> bar(p, buffer, dark, light));
        pose.popPose();
    }

    protected static void bar(PoseStack.Pose p, VertexConsumer b, int dark, int light) {
        float length = 10;
        float widthB = 0.02F;
        float widthF = 0.25F;

        Vertexes.color(b, p, length, widthB, -widthB, dark); Vertexes.color(b, p, length, widthB, widthB, dark);
        Vertexes.color(b, p, 0, widthF, widthF, light); Vertexes.color(b, p, 0, widthF, -widthF, light);
        Vertexes.color(b, p, length, -widthB, -widthB, dark); Vertexes.color(b, p, length, -widthB, widthB, dark);
        Vertexes.color(b, p, 0, -widthF, widthF, light); Vertexes.color(b, p, 0, -widthF, -widthF, light);
        Vertexes.color(b, p, length, -widthB, widthB, dark); Vertexes.color(b, p, length, widthB, widthB, dark);
        Vertexes.color(b, p, 0, widthF, widthF, light); Vertexes.color(b, p, 0, -widthF, widthF, light);
        Vertexes.color(b, p, length, -widthB, -widthB, dark); Vertexes.color(b, p, length, widthB, -widthB, dark);
        Vertexes.color(b, p, 0, widthF, -widthF, light); Vertexes.color(b, p, 0, -widthF, -widthF, light);
        Vertexes.color(b, p, length, widthB, widthB, dark); Vertexes.color(b, p, length, widthB, -widthB, dark);
        Vertexes.color(b, p, length, -widthB, -widthB, dark); Vertexes.color(b, p, length, -widthB, widthB, dark);
        Vertexes.color(b, p, 0, widthF, widthF, light); Vertexes.color(b, p, 0, widthF, -widthF, light);
        Vertexes.color(b, p, 0, -widthF, -widthF, light); Vertexes.color(b, p, 0, -widthF, widthF, light);
    }
}
