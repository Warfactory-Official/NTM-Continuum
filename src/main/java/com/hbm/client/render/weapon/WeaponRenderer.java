package com.hbm.client.render.weapon;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import dev.golem.core.client.Frames;
import dev.golem.core.client.HandSpace;
import dev.golem.core.client.ViewBob;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import dev.golem.core.render.SubmitSink;
import dev.golem.core.render.gem.Gem;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionHand;
import dev.golem.core.render.display.Pose17;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * The first-person body of a Sedna weapon.
 *
 * <p>A held weapon is not posed by vanilla's item display transforms at all: it is drawn in camera
 * space, as 1.12's cancelled {@code RenderHandEvent} did, with {@link PoseStack#setIdentity()} then the
 * camera's rotation. A {@code display{}} slot would give the wrong size, place and pivot. On that
 * frame come upstream's three layers in order: turn lag, walk sway, then the weapon's own offset with
 * its aim-down-sights lerp.
 */
public abstract class WeaponRenderer {

    protected static float interp;

    /** Phases sampled over one turn when framing an icon that spins; see {@link #staticExtents}. */
    protected static final int SPIN_SAMPLES = 16;

    protected final WeaponPose pose = new WeaponPose();
    protected Gem.@Nullable Model<WeaponPose> model;

    protected abstract void setup(Gem.Model<WeaponPose> declaration);

    /** Built on first use, which is after resources load and so after {@link #setup} can name groups. */
    public final Gem.Model<WeaponPose> gem() {
        Gem.Model<WeaponPose> built = model;
        if (built == null) {
            built = Gem.model();
            built.overlay(state -> state.overlay).resident();
            setup(built);
            built.seal();
            model = built;
        }
        return built;
    }

    /** The pose arrives carrying vanilla's item transform, which is discarded: this is camera space. */
    public void submitFirstPerson(ItemStack stack, PoseStack pose, SubmitSink collector, int light,
            int overlay, boolean otherArm) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null) return;

        interp = Frames.partialTick();

        pose.pushPose();
        HandSpace.enterCameraSpace(pose);
        if (otherArm) pose.scale(-1F, 1F, 1F);
        setupTransformsAndSubmit(stack, player, pose, collector, light, overlay, otherArm);
        pose.popPose();
    }

    /** Turn lag, walk sway, then the weapon's own offset. This is upstream's {@code setupTransformsAndRender}. */
    protected void setupTransformsAndSubmit(ItemStack stack, LocalPlayer player, PoseStack pose,
            SubmitSink collector, int light, int overlay, boolean otherArm) {

        float swayMagnitude = getSwayMagnitude(stack);
        float swayPeriod = getSwayPeriod(stack);
        float turnMagnitude = getTurnMagnitude(stack);

        float armPitch = Mth.lerp(interp, player.xBobO, player.xBob);
        float armYaw = Mth.lerp(interp, player.yBobO, player.yBob);
        pose.mulPose(Axis.XP.rotationDegrees((player.getViewXRot(interp) - armPitch) * 0.1F * turnMagnitude));
        pose.mulPose(Axis.YP.rotationDegrees((player.getViewYRot(interp) - armYaw) * 0.1F * turnMagnitude));

        pose.mulPose(Axis.YP.rotationDegrees(180));

        float distanceInterp = ViewBob.walkDistance(player, interp);
        float bob = ViewBob.bob(player, interp);
        pose.translate(
                Mth.sin(distanceInterp * (float) Math.PI * swayPeriod) * bob * 0.5F * swayMagnitude,
                -Math.abs(Mth.cos(distanceInterp * (float) Math.PI * swayPeriod) * bob) * swayMagnitude,
                0.0F);
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(distanceInterp * (float) Math.PI * swayPeriod) * bob * 3.0F));
        pose.mulPose(Axis.XP.rotationDegrees(
                Math.abs(Mth.cos(distanceInterp * (float) Math.PI * swayPeriod - 0.2F) * bob) * 5.0F));

        setupFirstPerson(stack, pose);
        renderFirstPerson(stack, pose, collector, light, overlay,
                otherArm ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
    }

    /** Where the weapon sits relative to the camera. Overridden per weapon. */
    public void setupFirstPerson(ItemStack stack, PoseStack pose) {
        pose.translate(0, 0, 1);
        if (Minecraft.getInstance().player.isShiftKeyDown()) {
            pose.translate(0, -3.875 / 8D, 0);
        } else {
            float offset = 0.8F;
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.translate(offset, -0.75F * offset, -0.5F * offset);
            pose.mulPose(Axis.YP.rotationDegrees(180));
        }
    }

    /**
     * Whether the weapon is being sighted through its scope right now.
     *
     * <p>Upstream returns from {@code renderFirstPerson} before drawing anything when this holds, so
     * the scope overlay {@code GunScopeOverlay} paints is not obstructed by the weapon it belongs to.
     * The muzzle flash and smoke go with it, which is why the test sits here and not on a declaration.
     */
    protected boolean scopedIn(ItemStack stack) {
        return false;
    }

    /** The aim transition has finished, in the previous tick as well as this one. */
    protected static boolean fullyAimed() {
        return ItemGunBaseNT.prevAimingProgress == 1F && ItemGunBaseNT.aimingProgress == 1F;
    }

    /** The upstream FOV adjustment for this renderer. Most renderers leave it unchanged. */
    public float viewFov(ItemStack stack, float fov, float partialTick) {
        return fov;
    }

    protected static float aimingFov(ItemStack stack, float fov, float partialTick, float zoom) {
        return ItemGunBaseNT.applyAimingFov(fov, partialTick, zoom);
    }

    /** Lerps between the hip position and the sighted one by how far the aim transition has run. */
    public static void standardAimingTransform(ItemStack stack, PoseStack pose,
            double sX, double sY, double sZ, double aX, double aY, double aZ) {
        pose.translate(aimLerp(sX, aX), aimLerp(sY, aY), aimLerp(sZ, aZ));
    }

    protected static float aimLerp(double hip, double sighted) {
        float aimingProgress = ItemGunBaseNT.prevAimingProgress
                + (ItemGunBaseNT.aimingProgress - ItemGunBaseNT.prevAimingProgress) * interp;
        return (float) (hip + (sighted - hip) * aimingProgress);
    }

    protected float getSwayMagnitude(ItemStack stack) {
        return ItemGunBaseNT.getIsAiming(stack) ? 0.1F : 0.5F;
    }

    protected float getSwayPeriod(ItemStack stack) {
        return 0.75F;
    }

    protected float getTurnMagnitude(ItemStack stack) {
        return 2.75F;
    }

    /**
     * Whether {@code context} draws the local player's own hand, the camera-space draw of {@link #submitFirstPerson}
     * (scope hiding, aim, sway). Any other owner in a first-person context, an item display, takes the static pose
     * for that context instead.
     */
    public static boolean isLocalHand(ItemDisplayContext context, @Nullable Entity owner) {
        return (context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND || context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND)
                && owner != null && owner == Minecraft.getInstance().player;
    }

    /** The local player's own hand: the item models send every other owner to {@link #renderStatic}. */
    public final void renderFirstPerson(ItemStack stack, PoseStack pose, SubmitSink collector,
            int light, int overlay, InteractionHand hand) {
        if (scopedIn(stack)) return;
        replay(stack, true, pose, collector, light, overlay,
                hand == InteractionHand.OFF_HAND ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                        : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
                Minecraft.getInstance().player, hand);
    }

    public final void renderStatic(ItemStack stack, PoseStack pose, SubmitSink collector,
            int light, int overlay) {
        renderStatic(stack, pose, collector, light, overlay, null);
    }

    public final void renderStatic(ItemStack stack, PoseStack pose, SubmitSink collector,
            int light, int overlay, net.minecraft.world.entity.@Nullable LivingEntity owner) {
        replay(stack, false, pose, collector, light, overlay, staticContext, owner, InteractionHand.MAIN_HAND);
    }

    /**
     * 1.7 {@code renderModTable(stack, index)}: the gun at rest in its own model space, as the weapon table's
     * preview draws it after {@link WeaponTableFrames}' {@code setupModTable} frame. The default is 1.7's
     * {@code renderOther(stack, INVENTORY)}; the renderers whose 1.7 class overrode either hook gate on
     * {@link WeaponPose#modTable} (the akimbo guns draw the one gun of configuration {@code index}).
     */
    public final void renderModTable(ItemStack stack, int index, PoseStack pose, SubmitSink collector,
            int light, int overlay) {
        replay(stack, false, pose, collector, light, overlay, ItemDisplayContext.GUI, null,
                InteractionHand.MAIN_HAND, index);
    }

    protected void replay(ItemStack stack, boolean animated, PoseStack poseStack, SubmitSink collector,
            int light, int overlay, ItemDisplayContext context,
            net.minecraft.world.entity.@Nullable LivingEntity owner, InteractionHand hand) {
        replay(stack, animated, poseStack, collector, light, overlay, context, owner, hand, -1);
    }

    /** {@code tableIndex} below zero is every draw but the weapon table's. */
    protected void replay(ItemStack stack, boolean animated, PoseStack poseStack, SubmitSink collector,
            int light, int overlay, ItemDisplayContext context,
            net.minecraft.world.entity.@Nullable LivingEntity owner, InteractionHand hand, int tableIndex) {
        if (stack.getItem() instanceof ItemGunBaseNT gun && !gun.isUsable(stack)) return;
        pose.begin(stack, animated, overlay, context, owner, hand);
        if (tableIndex >= 0) {
            pose.modTable = true;
            pose.tableIndex = tableIndex;
        }
        Gem.replay(gem(), pose, poseStack, collector, light);
        overlays(pose, poseStack, collector, light);
        WeaponEffects.render(pose, poseStack, collector, light, overlay);
    }

    /**
     * Passes a weapon draws over its own declared parts after them (1.7's Fat Man balefire glint). Walk the
     * declaration with {@code Gem.walk} so each pass gets the exact pose its part was drawn at.
     */
    protected void overlays(WeaponPose state, PoseStack poseStack, SubmitSink collector, int light) {}

    /**
     * The pose upstream puts a weapon in for every context that is not the first-person hand.
     *
     * <p>The chains are GUI-space calls that would throw the weapon off screen on their own. They
     * need the matrix 1.7 had already applied before it called the renderer, which
     * {@link Pose17.Klass#ITEM_RENDER_WEAPON} supplies through the base model's {@code display{}}. With
     * the engine slot in front of them the chains land where they did in 1.7 and carry the fifty-two
     * per-weapon poses, so every gun keeps its own inventory and third-person framing.
     */
    public final void setupStatic(PoseStack pose, ItemStack stack, ItemDisplayContext context) {
        staticContext = context;
        applyStatic(pose, stack, context, guiSpinAngle());
    }

    /** The context-to-chain dispatch, without the side effect, so framing can run it too. */
    protected void applyStatic(PoseStack pose, ItemStack stack, ItemDisplayContext context, float spinDegrees) {
        switch (context) {
            case GUI -> setupInv(pose, stack, spinDegrees);
            case THIRD_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND, HEAD -> setupThirdPerson(pose, stack);
            case GROUND, FIXED -> setupEntity(pose, stack);
            default -> { }
        }
    }

    /**
     * {@code ItemRenderWeaponBase.setupInv}. Written in 1.7's pixel slot, sixteen units wide, y down,
     * because that is the space {@link Pose17.Klass#ITEM_RENDER_WEAPON}'s GUI frame ends in.
     */
    protected void setupInv(PoseStack pose, ItemStack stack, float spinDegrees) {
        setupInv(pose, stack);
    }

    /**
     * Degrees per millisecond of the GUI-only spin some icons have, zero when the icon is still. The
     * angle is wrapped at a whole turn rather than at the millisecond count 1.7 wrote.
     */
    protected float guiSpinSpeed() {
        return 0F;
    }

    protected float guiSpinAngle() {
        float speed = guiSpinSpeed();
        return speed == 0F ? 0F : (float) (System.currentTimeMillis() * (double) speed % 360D);
    }

    /**
     * Whether the drawing changes with time in this context. 26.1 has to be told: an icon it believes is
     * still is drawn once and blitted from a cache afterwards.
     */
    public boolean animated(ItemDisplayContext context) {
        return context == ItemDisplayContext.GUI && guiSpinSpeed() != 0F;
    }

    protected void setupInv(PoseStack pose, ItemStack stack) {
        pose.scale(1F, 1F, -1F);
        pose.translate(8F, 8F, 0F);
        pose.mulPose(Axis.ZP.rotationDegrees(225F));
        pose.mulPose(Axis.YP.rotationDegrees(90F));
    }

    /** {@code ItemRenderWeaponBase.setupThirdPerson}, which the head slot inherits. */
    protected void setupThirdPerson(PoseStack pose, ItemStack stack) {
        pose.scale(0.125F, 0.125F, 0.125F);
        pose.mulPose(Axis.ZP.rotationDegrees(15F));
        pose.mulPose(Axis.YP.rotationDegrees(12.5F));
        pose.mulPose(Axis.XP.rotationDegrees(15F));
        pose.translate(3.5F, 0F, 0F);
    }

    /** {@code ItemRenderWeaponBase.setupEntity}: the dropped item, and with it the frame and shelf. */
    protected void setupEntity(PoseStack pose, ItemStack stack) {
        pose.scale(0.125F, 0.125F, 0.125F);
        pose.mulPose(Axis.YP.rotationDegrees(-90F));
    }

    /** Recorded because {@code renderStatic} is not handed it and Dani's rest pose depends on it. */
    protected ItemDisplayContext staticContext = ItemDisplayContext.NONE;

    /** Separate from the drawing pose: framing runs from {@code update}, which a draw may be mid-way through. */
    protected final WeaponPose framePose = new WeaponPose();

    /**
     * The box the icon is framed on in one context: what the model draws at rest, carried through the
     * same chain the draw uses.
     *
     * <p>Both halves have to be the declaration's and not the mesh's. The static pose scales the body
     * by anything from 0.375 to 7.5, so an unposed box sizes the picture-in-picture rectangle for a
     * weapon nobody draws; and the rest pose turns the body. Every gun here opens with a half turn
     * about Y, so a box taken from the OBJ's own bounds sits mirrored about the pivot (the SPAS mesh
     * runs ten units back from its origin, which put the rectangle most of a slot away from the
     * drawing). Nothing on this path reads a clock, and the result is the union box, so the
     * rectangle 26.1 floors to whole pixels is fixed for a given stack and context.
     */
    public final Vector3fc[] staticExtents(ItemStack stack, ItemDisplayContext context) {
        framePose.begin(stack, false, OverlayTexture.NO_OVERLAY,
                context, null, InteractionHand.MAIN_HAND);
        List<Vector3fc> mesh = new ArrayList<>();
        Gem.extents(gem(), framePose, new Matrix4f(), mesh::add);
        int phases = animated(context) ? SPIN_SAMPLES : 1;
        float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
        float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        Vector3f point = new Vector3f();
        for (int phase = 0; phase < phases; phase++) {
            PoseStack pose = new PoseStack();
            applyStatic(pose, stack, context, 360F / phases * phase);
            Matrix4f matrix = pose.last().pose();
            for (Vector3fc corner : mesh) {
                matrix.transformPosition(point.set(corner));
                min[0] = Math.min(min[0], point.x); max[0] = Math.max(max[0], point.x);
                min[1] = Math.min(min[1], point.y); max[1] = Math.max(max[1], point.y);
                min[2] = Math.min(min[2], point.z); max[2] = Math.max(max[2], point.z);
            }
        }
        if (min[0] > max[0]) return new Vector3fc[0];
        Vector3fc[] corners = new Vector3fc[8];
        int i = 0;
        for (int x = 0; x < 2; x++) for (int y = 0; y < 2; y++) for (int z = 0; z < 2; z++) {
            corners[i++] = new Vector3f(x == 0 ? min[0] : max[0], y == 0 ? min[1] : max[1],
                    z == 0 ? min[2] : max[2]);
        }
        return corners;
    }
}
