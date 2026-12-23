package com.hbm.client.render;

import com.google.gson.JsonObject;
import com.hbm.Constants;
import com.hbm.blocks.machine.BlockSpinnyLight;
import com.hbm.client.model.WavefrontObj;
import com.hbm.tileentity.deco.TileEntitySpinnyLight;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.golem.core.Ids;
import dev.golem.core.client.DynamicLights;
import dev.golem.core.render.CameraInfo;
import dev.golem.core.render.CompatRenderState;
import dev.golem.core.render.CompatRenderTypes;
import dev.golem.core.render.Poses;
import dev.golem.core.render.SubmitSink;
import dev.golem.core.render.Vertexes;
import dev.golem.core.render.gem.Gem;
import dev.golem.core.render.gem.GemBER;
import dev.golem.core.render.gem.Surface;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 1.12.2 {@code RenderSpinnyLight}: the lamp turns 7 degrees a tick while powered and the dome takes the dye colour.
 * With GemRender shading, the two beams are spot lights; otherwise they are 1.12.2's two additive cones.
 */
public class SpinnyLightRenderer extends GemBER<TileEntitySpinnyLight, SpinnyLightRenderer.State> {

    public static class State extends CompatRenderState {
        public Direction facing = Direction.UP;
        public boolean powered;
        public DyeColor color = DyeColor.WHITE;
        public float angle;
    }

    protected static final String TEXTURE = Constants.MOD_ID + ":textures/blocks/spinnylight.png";
    /** 1.12.2 {@code EnumDyeColor.colorValue}, by {@code DyeColor} order; red is drawn pure red. */
    protected static final int[] RGB = {0xF9FFFE, 0xF9801D, 0xC74EBD, 0x3AB3DA, 0xFED83D, 0x80C71F, 0xF38BAA, 0x474F52,
            0x9D9D97, 0x169C9C, 0x8932B8, 0x3C44AA, 0x835432, 0x5E7C16, 0xFF0000, 0x1D1D21};
    /** The cone: 12 sides, 5 long, radius 3, from the bulb 0.1708 above the base. */
    protected static final float BULB_Y = 0.1708F;
    protected static final float CONE_LENGTH = 5F;
    protected static final float CONE_RADIUS = 3F;
    protected static final int CONE_SIDES = 12;
    protected static final float CONE_DEGREES = (float) Math.toDegrees(Math.atan2(CONE_RADIUS, CONE_LENGTH));
    protected static final double LIGHT_REACH = 96D;

    /** For the harness: spot lights handed to GemRender last frame, and fallback cone pairs drawn so far. */
    protected static int spotsLastFrame;
    protected static int conesDrawn;

    protected WavefrontObj model;

    public static void registerLights() {
        DynamicLights.register(SpinnyLightRenderer::collect);
    }

    public static int rgb(DyeColor color) {
        return RGB[color.ordinal()];
    }

    /** 1.12.2's metadata switch: centre, turn onto the mounting face, drop to the face. */
    protected static Matrix4f orient(Direction facing) {
        Matrix4f m = new Matrix4f().translate(0.5F, 0.5F, 0.5F);
        float quarter = (float) Math.PI / 2;
        switch (facing) {
            case DOWN -> m.rotateX(2 * quarter);
            case UP -> { }
            case NORTH -> m.rotateY(2 * quarter).rotateX(quarter);
            case SOUTH -> m.rotateX(quarter);
            case WEST -> m.rotateY(3 * quarter).rotateX(quarter);
            case EAST -> m.rotateY(quarter).rotateX(quarter);
        }
        return m.translate(0F, -0.5F, 0F);
    }

    protected static Matrix4f lamp(Direction facing, float angle) {
        return orient(facing).rotateY((float) Math.toRadians(angle));
    }

    protected static float angle(TileEntitySpinnyLight light, boolean powered, float partialTicks) {
        if (!powered || light.getLevel() == null) return 0F;
        float time = (light.getLevel().getGameTime() - light.timeAdded) % 10000 + partialTicks;
        return time * 7 % 360;
    }

    @Override
    protected void setup(Gem.Model<State> declaration) {
        model = WavefrontObj.load(Ids.of(Constants.MOD_ID, "models/lights/spinny_light.obj"));
        Surface solid = Surface.cutout(TEXTURE);
        Surface translucent = Surface.translucent(TEXTURE);
        Surface glow = Surface.glow(TEXTURE);
        declaration.offScreen().viewDistance(256);
        Gem.Part<State> body = declaration.joint().pose(state -> orient(state.facing));
        body.joint().pose(state -> new Matrix4f().rotateY((float) Math.toRadians(state.angle)))
                .child(model.part("light"), solid)
                .light(state -> state.powered ? 0xF000F0 : state.lightCoords);
        body.child(model.part("base"), solid);
        body.child(model.part("dome"), translucent)
                .skin(state -> state.powered ? glow : translucent)
                .tint(state -> 0x9C000000 | rgb(state.color))
                .order(1);
    }

    @Override
    protected void submitUndeclared(State state, PoseStack poseStack, SubmitSink sink, CameraInfo camera) {
        if (!state.powered || DynamicLights.shading()) return;
        conesDrawn++;
        poseStack.pushPose();
        Poses.mulPose(poseStack, lamp(state.facing, state.angle));
        int rgb = rgb(state.color);
        int tip = 0xA6000000 | rgb;
        sink.submitCustomGeometry(poseStack, CompatRenderTypes.additiveTriangles(), (pose, buffer) -> {
            for (int side = -1; side <= 1; side += 2) {
                for (int i = 0; i < CONE_SIDES; i++) {
                    double a0 = 2 * Math.PI * (i + 1) / CONE_SIDES;
                    double a1 = 2 * Math.PI * ((i + 1) % CONE_SIDES + 1) / CONE_SIDES;
                    Vertexes.color(buffer, pose, 0F, BULB_Y, 0F, tip);
                    rim(buffer, pose, side, a0, rgb);
                    rim(buffer, pose, side, a1, rgb);
                }
            }
        });
        poseStack.popPose();
    }

    /** A rim vertex at full transparency: 1.12.2 rotates (0, radius, 0) about x by the side's angle. */
    protected static void rim(VertexConsumer buffer, PoseStack.Pose pose, int side, double angle, int rgb) {
        float y = (float) (CONE_RADIUS * Math.cos(angle)) + BULB_Y;
        float z = (float) (CONE_RADIUS * Math.sin(angle));
        Vertexes.color(buffer, pose, side * CONE_LENGTH, y, z, rgb);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extract(TileEntitySpinnyLight light, State state, float partialTicks, Vec3 cameraPosition) {
        BlockState block = light.getBlockState();
        state.facing = block.getValue(BlockSpinnyLight.FACING);
        state.powered = block.getValue(BlockSpinnyLight.POWERED);
        state.color = light.color;
        state.angle = angle(light, state.powered, partialTicks);
    }

    public static JsonObject query() {
        JsonObject json = new JsonObject();
        json.addProperty("shading", DynamicLights.shading());
        json.addProperty("spots_last_frame", DynamicLights.shading() ? spotsLastFrame : 0);
        json.addProperty("cones_drawn", conesDrawn);
        json.addProperty("loaded", TileEntitySpinnyLight.CLIENT_LIGHTS.size());
        return json;
    }

    protected static void collect(DynamicLights.Sink sink, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        spotsLastFrame = 0;
        if (mc.level == null || mc.getCameraEntity() == null) return;
        Vec3 camera = mc.getCameraEntity().getEyePosition(partialTick);
        for (TileEntitySpinnyLight light : TileEntitySpinnyLight.CLIENT_LIGHTS) {
            if (light.getLevel() != mc.level || light.isRemoved()) continue;
            BlockState block = light.getBlockState();
            if (!(block.getBlock() instanceof BlockSpinnyLight) || !block.getValue(BlockSpinnyLight.POWERED)) continue;
            var pos = light.getBlockPos();
            if (camera.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > LIGHT_REACH * LIGHT_REACH) continue;
            Matrix4f m = lamp(block.getValue(BlockSpinnyLight.FACING), angle(light, true, partialTick));
            Vector3f origin = m.transformPosition(new Vector3f(0F, BULB_Y, 0F));
            Vector3f up = m.transformDirection(new Vector3f(0F, 1F, 0F));
            int rgb = rgb(light.color);
            for (int side = -1; side <= 1; side += 2) {
                Vector3f direction = m.transformDirection(new Vector3f(side, 0F, 0F));
                // port: 1.12.2's cone shape as a lit beam reaching five cone lengths
                sink.spot(pos.getX() + origin.x, pos.getY() + origin.y, pos.getZ() + origin.z, direction, up,
                        5 * CONE_LENGTH, CONE_DEGREES * 0.6F, CONE_DEGREES, rgb, 150F, null, true, 2F);
                spotsLastFrame++;
            }
        }
    }
}
