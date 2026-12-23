package com.hbm.client.render.armor;

import com.hbm.client.model.WavefrontObj;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.golem.core.hook.Hook;
import dev.golem.core.render.BodyAnimations;
import dev.golem.core.render.BodyAnimations.Bone;
import dev.golem.core.render.BodyAnimations.Limb;
import dev.golem.core.render.HumanoidPose;
import dev.golem.core.render.SubmitSink;
import dev.golem.core.render.gem.Cuts;
import dev.golem.core.render.gem.Gem;
import dev.golem.core.render.gem.Geometry;
import dev.golem.core.render.gem.Surface;
import dev.golem.core.world.ArmorSlot;
import java.util.function.Function;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

/**
 * The worn body of one modelled armour set: an OBJ declared over the wearer's skeleton.
 *
 * <p>An armour OBJ is authored in absolute biped space, so a bone's pivot is a centre of rotation and
 * nothing more. <b>The geometry is never moved to the bone</b>, or every limb lands at twice its
 * offset. Crouching moves the live pivot but not the authored geometry, so the translate back uses the
 * rest pivot; using the live one in both directions cancels the crouch and detaches the suit. While a mod bends limbs
 * ({@link BodyAnimations#BENDS}), arm, leg and body pieces are cut at the joint and the far half follows the bend.
 */
public abstract class ArmorRenderer {

    protected static final float UNIT = 1F / 16F;

    /** Veto on drawing a worn part: {@code part} is a bone name, or a worn-model name for non-suit layers. */
    public interface PartFilter {
        boolean draws(@Nullable Player wearer, ArmorSlot slot, String part);
    }

    /** Any false answer hides the part. */
    public static final Hook<PartFilter> PART_FILTER = Hook.notifying();

    public static boolean draws(@Nullable Player wearer, ArmorSlot slot, String part) {
        if (PART_FILTER.isEmpty()) return true;
        for (PartFilter filter : PART_FILTER) {
            if (!filter.draws(wearer, slot, part)) return false;
        }
        return true;
    }

    /** A bone, the rest pivot the OBJ was authored around, and the crouched height that replaces it. */
    protected enum Pivot {
        HEAD(HumanoidPose::head, Bone.HEAD, 0F, 0F, 0F, 1F, null),
        BODY(HumanoidPose::body, Bone.BODY, 0F, 0F, 0F, 0F, Limb.BODY),
        LEFT_ARM(HumanoidPose::leftArm, Bone.LEFT_ARM, 5F, 2F, 0F, 2F, Limb.LEFT_ARM),
        RIGHT_ARM(HumanoidPose::rightArm, Bone.RIGHT_ARM, -5F, 2F, 0F, 2F, Limb.RIGHT_ARM),
        LEFT_LEG(HumanoidPose::leftLeg, Bone.LEFT_LEG, 1.9F, 12F, 0F, 9F, Limb.LEFT_LEG),
        RIGHT_LEG(HumanoidPose::rightLeg, Bone.RIGHT_LEG, -1.9F, 12F, 0F, 9F, Limb.RIGHT_LEG);

        private final Function<HumanoidPose, ModelPart> bone;
        private final Bone frame;
        private final float x;
        private final float y;
        private final float z;
        private final float crouchY;
        private final @Nullable Limb limb;

        Pivot(Function<HumanoidPose, ModelPart> bone, Bone frame, float x, float y, float z, float crouchY,
                @Nullable Limb limb) {
            this.bone = bone;
            this.frame = frame;
            this.x = x;
            this.y = y;
            this.z = z;
            this.crouchY = crouchY;
            this.limb = limb;
        }

        ModelPart bone(HumanoidPose wearer) {
            return bone.apply(wearer);
        }

        /**
         * The scale out of model units is not folded in here: a pose stack handed a
         * matrix that scales recomputes its normal matrix as the inverse transpose, leaving normals
         * sixteen times too long. 1.20.1 does not normalise afterwards. Stated as an op it is
         * recognised as uniform and the normals are left alone.
         */
        Matrix4f pose(HumanoidPose wearer) {
            return pose(wearer, null);
        }

        /** As {@link #pose(HumanoidPose)}, with {@code bend} applied in the bone's frame after the bone. */
        Matrix4f pose(HumanoidPose wearer, @Nullable Matrix4fc bend) {
            Matrix4fc framed = BodyAnimations.frame(wearer, frame);
            Matrix4f m;
            if (framed != null) {
                m = new Matrix4f(framed);
            } else {
                ModelPart part = bone(wearer);
                m = new Matrix4f()
                        .translate(part.x * UNIT, (wearer.sneaking ? crouchY : part.y) * UNIT, part.z * UNIT)
                        .rotateZ(part.zRot)
                        .rotateY(part.yRot)
                        .rotateX(part.xRot);
            }
            if (bend != null) m.mul(bend);
            return m.translate(-x * UNIT, -y * UNIT, -z * UNIT);
        }

        /** The authored geometry on a caller's frame for this bone's local space (blocks). */
        Matrix4f onto(Matrix4fc frame) {
            return new Matrix4f(frame).translate(-x * UNIT, -y * UNIT, -z * UNIT);
        }
    }

    /**
     * Frames taking a vanilla arm part's local space (blocks) to where a first-person view draws its own arms. A null
     * side is not drawn. The forearm frames are used only while limbs bend; otherwise the whole sleeve is on the upper.
     */
    public record ArmFrames(@Nullable Matrix4fc rightUpper, @Nullable Matrix4fc rightLower,
                            @Nullable Matrix4fc leftUpper, @Nullable Matrix4fc leftLower) {

        @Nullable Matrix4fc frame(Pivot pivot, boolean lower) {
            boolean right = pivot == Pivot.RIGHT_ARM;
            return lower ? (right ? rightLower : leftLower) : (right ? rightUpper : leftUpper);
        }
    }

    protected final ArmorPose pose = new ArmorPose();
    protected Gem.@Nullable Model<ArmorPose> model;

    protected abstract void setup(Gem.Model<ArmorPose> declaration);

    /** Built on first use, which is after resources load and so after {@link #setup} can name groups. */
    public final Gem.Model<ArmorPose> gem() {
        Gem.Model<ArmorPose> built = model;
        if (built == null) {
            built = Gem.model();
            setup(built);
            built.seal();
            model = built;
        }
        return built;
    }

    /** Draws the piece worn in {@code slot}. Slots this suit does not model draw nothing. */
    public final void submit(ArmorSlot slot, PoseStack poseStack, SubmitSink sink, int light,
            HumanoidPose wearer) {
        pose.slot = slot;
        pose.wearer = wearer;
        Gem.replay(gem(), pose, poseStack, sink, light);
    }

    /** Draws only the chestplate's sleeves, on a first-person view's own arms. */
    public final void submitSleeves(PoseStack poseStack, SubmitSink sink, int light, ArmFrames arms) {
        pose.slot = ArmorSlot.CHESTPLATE;
        pose.wearer = null;
        pose.arms = arms;
        try {
            Gem.replay(gem(), pose, poseStack, sink, light);
        } finally {
            pose.arms = null;
        }
    }

    protected final void piece(Gem.Model<ArmorPose> declaration, ArmorSlot slot,
            WavefrontObj model, String group, Surface surface, Pivot pivot) {
        // Only the slot gates a piece, never the wearer bone's `visible` flag. 1.7's ModelRendererObj copied
        // the biped's pose but not its isHidden, so a suit that hides the wearer's own limbs (FAU leggings,
        // full set: LEFT_LEG/RIGHT_LEG via ArmorPartHiding) still drew its own leg and boot geometry over them.
        // Reading `visible` here made the FAU legs and boots vanish as soon as the boots completed the set.
        Geometry whole = model.part(group);
        if (pivot.limb == null || !BodyAnimations.bendsLimbs()) {
            half(declaration, whole, surface, slot, pivot, false);
            return;
        }
        Cuts.Halves halves = Cuts.at(whole, pivot.y + pivot.limb.joint);
        // the waist bends the chest above it, every other joint the half below
        if (halves.above() != null) half(declaration, halves.above(), surface, slot, pivot, pivot == Pivot.BODY);
        if (halves.below() != null) half(declaration, halves.below(), surface, slot, pivot, pivot != Pivot.BODY);
    }

    /** As {@link #piece}, never cut, for a piece that takes further ops: it follows the half its centre is in. */
    protected final Gem.Part<ArmorPose> rigidPiece(Gem.Model<ArmorPose> declaration, ArmorSlot slot,
            WavefrontObj model, String group, Surface surface, Pivot pivot) {
        Geometry whole = model.part(group);
        boolean bent = false;
        float[][] bounds = whole.bounds();
        if (pivot.limb != null && BodyAnimations.bendsLimbs() && bounds != null) {
            boolean above = (bounds[0][1] + bounds[1][1]) / 2F < pivot.y + pivot.limb.joint;
            bent = above == (pivot == Pivot.BODY);
        }
        return half(declaration, whole, surface, slot, pivot, bent);
    }

    protected static Gem.Part<ArmorPose> half(Gem.Model<ArmorPose> declaration, Geometry geometry, Surface surface,
            ArmorSlot slot, Pivot pivot, boolean bent) {
        boolean sleeve = slot == ArmorSlot.CHESTPLATE && (pivot == Pivot.RIGHT_ARM || pivot == Pivot.LEFT_ARM);
        return declaration.part(geometry, surface)
                .visibleIf(state -> state.slot == slot
                        && (state.arms == null || sleeve && state.arms.frame(pivot, false) != null)
                        && (state.wearer == null || draws(state.wearer.player(), slot, pivot.name())))
                .pose(state -> {
                    if (state.arms != null) {
                        Matrix4fc lower = bent ? state.arms.frame(pivot, true) : null;
                        return pivot.onto(lower != null ? lower : state.arms.frame(pivot, false));
                    }
                    return pivot.pose(state.wearer, bent ? BodyAnimations.bend(state.wearer, pivot.limb) : null);
                })
                .scale(UNIT);
    }
}
