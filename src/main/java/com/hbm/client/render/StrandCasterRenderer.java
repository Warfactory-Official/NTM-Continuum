package com.hbm.client.render;

import com.hbm.Constants;
import com.hbm.client.model.WavefrontObj;
import com.hbm.lib.ForgeDirection;
import com.hbm.tileentity.MachineCore;
import com.hbm.tileentity.machine.TileEntityMachineStrandCaster;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.golem.core.Ids;
import dev.golem.core.render.CameraInfo;
import dev.golem.core.render.CompatRenderState;
import dev.golem.core.render.CompatRenderTypes;
import dev.golem.core.render.SubmitSink;
import dev.golem.core.render.gem.Gem;
import dev.golem.core.render.gem.GemBER;
import dev.golem.core.render.gem.Geometry;
import dev.golem.core.render.gem.Quads;
import dev.golem.core.render.gem.Surface;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;

/** The strand caster: its body, the billet sliding out of the mold and the molten surface, both in the metal's colour. */
public class StrandCasterRenderer extends GemBER<TileEntityMachineStrandCaster, StrandCasterRenderer.State> {

    public static class State extends CompatRenderState {
        public ForgeDirection direction = ForgeDirection.NORTH;
        public boolean hasMelt;
        public int color;
        public float level;
        public float plateOffset;
    }

    protected static final String TEXTURE = Constants.MOD_ID + ":textures/models/machines/strand_caster.png";
    protected static final RenderType BILLET = CompatRenderTypes.flatCutout(Ids.parse(TEXTURE));
    /** 1.7's clip plane {@code z <= 0.5}: the billet's hidden end never leaves the back of the mold. */
    protected static final double[][] MOLD_BACK = {{0D, 0D, -1D, 0.5D}};
    protected static final Surface LAVA =
            Surface.emissive(Constants.MOD_ID + ":textures/models/machines/lava_gray.png");

    protected static final Geometry MELT = Quads.named(Constants.MOD_ID + ":strand_caster_melt")
            .normal(0F, 1F, 0F)
            .vertex(-0.9F, 0F, -0.999F, 0F, 0F).vertex(-0.9F, 0F, 0.999F, 0F, 1F)
            .vertex(0.9F, 0F, 0.999F, 1F, 1F).vertex(0.9F, 0F, -0.999F, 1F, 0F)
            .build();

    protected final WavefrontObj model = WavefrontObj.load(
            Ids.of(Constants.MOD_ID, "models/machines/strand_caster.obj"));
    protected final ClippedObjPart billet = new ClippedObjPart(model, "plate");
    protected final Surface body = Surface.cutout(TEXTURE);

    @Override
    protected void setup(Gem.Model<State> declaration) {
        Gem.Part<State> machine = declaration.offScreen().viewDistance(256)
                .joint()
                .translate(0.5F, 0F, 0.5F)
                .angle(Gem.Axes.Y, state -> yaw(state.direction))
                .translate(0.5F, 0F, 0.5F)
                .rotate(Gem.Axes.Y, 180F);

        machine.child(model.part("caster"), body);
        machine.child(MELT, LAVA)
                .visibleIf(state -> state.hasMelt)
                .slide(Gem.Axes.Y, state -> 2.3F + state.level)
                .tint(state -> state.color)
                .light(state -> FoundryRenderHelper.FULLBRIGHT);
    }

    @Override public State createRenderState() { return new State(); }

    @Override
    public void extract(TileEntityMachineStrandCaster be, State state, float partialTicks, Vec3 cameraPosition) {
        int meta = MachineCore.facingOrdinal(be.getBlockState(), 2);
        state.direction = ForgeDirection.getOrientation(meta);
        state.hasMelt = be.amount > 0 && be.type != null && be.getInstalledMold() != null;
        if (state.hasMelt) {
            state.color = 0xFF000000 | (be.type.moltenColor & 0xFFFFFF);
            state.level = (float) (be.amount * 0.675D / Math.max(be.getCapacity(), 1));
            state.plateOffset = (float) (be.amount * 0.375D / Math.max(be.getInstalledMold().getCost(), 1));
        }
    }

    @Override
    protected void submitUndeclared(State state, PoseStack pose, SubmitSink sink, CameraInfo camera) {
        if (!state.hasMelt) return;
        float slide = Math.max(3.4F - state.plateOffset, 0F);
        int color = state.color, light = state.lightCoords;
        pose.pushPose();
        pose.translate(0.5F, 0F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(yaw(state.direction)));
        pose.translate(0.5F, 0F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(180F));
        pose.translate(0F, 0F, slide);
        sink.submitCustomGeometry(pose, BILLET, (p, buffer) -> billet.draw(p, buffer, color, light,
                OverlayTexture.NO_OVERLAY, MOLD_BACK, 0D, 0D, slide));
        pose.popPose();
    }

    protected static float yaw(ForgeDirection direction) {
        return switch (direction) {
            case WEST -> 90F;
            case SOUTH -> 180F;
            case EAST -> 270F;
            default -> 0F;
        };
    }
}
