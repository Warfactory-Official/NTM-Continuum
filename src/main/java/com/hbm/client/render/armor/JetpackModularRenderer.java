package com.hbm.client.render.armor;

import com.hbm.client.model.WavefrontObj;
import com.hbm.items.armor.JetpackPart.EnumJetpackPart;
import com.hbm.items.armor.jetpack.JetpackModular;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.golem.core.Ids;
import dev.golem.core.render.CompatRenderTypes;
import dev.golem.core.render.HumanoidPose;
import dev.golem.core.render.Poses;
import dev.golem.core.render.SubmitSink;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * 1.7 {@code ModelJetpackModular}: the base and whichever parts the stack has, on the torso when worn and in
 * {@code renderFromItem}'s slot frame as an item. The OBJ is 1.7's {@code models/armor/jetpack.obj}, kept under its
 * own name because the regular jetpack's worn model already uses that path.
 */
public final class JetpackModularRenderer {

    private static final Identifier OBJ = Ids.of("hbm", "models/armor/jetpack_modular.obj");
    private static final Identifier BASE = tex("jetpack_base");
    private static final Identifier TANK = tex("jetpack_tank");
    private static final Identifier THRUSTER = tex("jetpack_thruster");
    private static final Identifier THRUSTER_LARGE = tex("jetpack_thruster_large");
    private static final Identifier STABILIZER = tex("jetpack_stabilizer");
    private static final Identifier WINGS = tex("jetpack_wings");

    private static WavefrontObj model;

    private JetpackModularRenderer() {}

    private static Identifier tex(String name) {
        return Ids.of("hbm", "textures/models/jetpack/" + name + ".png");
    }

    private static WavefrontObj model() {
        if (model == null) model = WavefrontObj.load(OBJ);
        return model;
    }

    /**
     * Worn: on the body bone at 1/16, read from the chest slot. With the jetpack installed in a chestplate that slot
     * holds the chestplate, so 1.7 draws only the base.
     */
    public static void submitWorn(PoseStack pose, SubmitSink sink, int light, HumanoidPose wearer, ItemStack chest) {
        pose.pushPose();
        Poses.mulPose(pose, ArmorRenderer.Pivot.BODY.pose(wearer));
        pose.scale(1F / 16F, 1F / 16F, 1F / 16F);
        renderFromItem(pose, sink, chest, false, light);
        pose.popPose();
    }

    /** 1.7 {@code renderFromItem}; {@code inSlot} turns it upright for an item and spreads the wings. */
    public static void renderFromItem(PoseStack pose, SubmitSink sink, ItemStack stack, boolean inSlot, int light) {
        pose.pushPose();
        if (inSlot) {
            float scale = 0.5625F;
            pose.mulPose(Axis.XP.rotationDegrees(180F));
            pose.translate(0F, -24F, 0F);
            pose.scale(scale, scale, scale);
        }

        part(pose, sink, BASE, "Base", light);

        EnumJetpackPart thruster = JetpackModular.getInstalledThruster(stack);
        EnumJetpackPart tank = JetpackModular.getInstalledTank(stack);
        EnumJetpackPart flightModel = JetpackModular.getInstalledFlightModel(stack);

        if (thruster == EnumJetpackPart.THRUSTERS) part(pose, sink, THRUSTER, "Thrusters", light);
        if (thruster == EnumJetpackPart.THRUSTER_LARGE) part(pose, sink, THRUSTER_LARGE, "ThrusterLarge", light);
        if (tank != null) {
            part(pose, sink, TANK, "Tank", light);
            if (JetpackModular.isPartInstalled(stack, EnumJetpackPart.EXTENSION_TANKS)) {
                part(pose, sink, TANK, "ExtensionTanks", light);
            }
        }
        if (flightModel == EnumJetpackPart.STABILIZER) part(pose, sink, STABILIZER, "Stabilizer", light);
        if (flightModel == EnumJetpackPart.WINGS) {
            float extension = inSlot ? 12F : 0F;
            pose.pushPose();
            pose.translate(-extension, 0F, 0F);
            part(pose, sink, WINGS, "WingLeft", light);
            pose.popPose();
            pose.pushPose();
            pose.translate(extension, 0F, 0F);
            part(pose, sink, WINGS, "WingRight", light);
            pose.popPose();
        }
        pose.popPose();
    }

    private static void part(PoseStack pose, SubmitSink sink, Identifier texture, String name, int light) {
        WavefrontObj obj = model();
        sink.submitCustomGeometry(pose, CompatRenderTypes.entityCutoutNoCull(texture),
                (p, buffer) -> obj.renderPart(name, p, buffer, light, OverlayTexture.NO_OVERLAY));
    }
}
