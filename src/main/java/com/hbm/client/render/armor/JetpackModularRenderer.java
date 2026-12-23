package com.hbm.client.render.armor;

import com.hbm.client.model.WavefrontObj;
import com.hbm.entity.EntityHbmProps;
import com.hbm.extprop.HbmPlayerProps;
import com.hbm.handler.ArmorModHandler;
import com.hbm.items.armor.jetpack.JetpackModular;
import com.hbm.items.armor.jetpack.JetpackModular.JetpackMode;
import com.hbm.items.armor.jetpack.JetpackPart.EnumJetpackPart;
import com.hbm.items.weapon.sedna.factory.XFactoryJetpack;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.golem.core.Ids;
import dev.golem.core.client.Frames;
import dev.golem.core.render.CompatRenderTypes;
import dev.golem.core.render.HumanoidPose;
import dev.golem.core.render.Poses;
import dev.golem.core.render.SubmitSink;
import dev.golem.core.render.Vertexes;
import java.util.Random;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * 1.7 {@code ModelJetpackModular}: the base and whichever parts the stack has, on the torso when worn and in
 * {@code renderFromItem}'s slot frame as an item. The OBJ is 1.7's {@code models/armor/jetpack.obj}, kept under its
 * own name because the regular jetpack's worn model already uses that path.
 */
public final class JetpackModularRenderer {

    private static final Identifier OBJ = Ids.of("hbm", "models/armor/jetpack_modular.obj");
    private static final Identifier FATMAN = Ids.of("hbm", "models/weapons/fatman.obj");
    private static final Identifier MININUKE = Ids.of("hbm", "textures/models/weapons/fatman_mininuke.png");
    private static final Identifier BASE = tex("jetpack_base");
    private static final Identifier TANK = tex("jetpack_tank");
    private static final Identifier THRUSTER = tex("jetpack_thruster");
    private static final Identifier THRUSTER_LARGE = tex("jetpack_thruster_large");
    private static final Identifier STABILIZER = tex("jetpack_stabilizer");
    private static final Identifier WINGS = tex("jetpack_wings");
    private static final Identifier LMG = tex("jetpack_lmg");
    private static final Identifier HMG = tex("jetpack_hmg");
    private static final Identifier LASER = tex("jetpack_laser");
    private static final Identifier ROCKET = tex("jetpack_rocket");
    private static final Identifier BOMB = tex("jetpack_bomb");

    private static final Random ENGINE_RAND = new Random();

    private static WavefrontObj model;
    private static WavefrontObj fatman;

    private JetpackModularRenderer() {}

    private static Identifier tex(String name) {
        return Ids.of("hbm", "textures/models/jetpack/" + name + ".png");
    }

    private static WavefrontObj model() {
        if (model == null) model = WavefrontObj.load(OBJ);
        return model;
    }

    private static WavefrontObj fatman() {
        if (fatman == null) fatman = WavefrontObj.load(FATMAN);
        return fatman;
    }

    /**
     * Worn: on the body bone at 1/16, from the chest slot or the jetpack installed in it, with the wearer's wings
     * and engines.
     */
    public static void submitWorn(PoseStack pose, SubmitSink sink, int light, HumanoidPose wearer, ItemStack chest) {
        ItemStack stack = chest;
        if (!(stack.getItem() instanceof JetpackModular)) {
            ItemStack jetpack = ArmorModHandler.pryMod(stack, ArmorModHandler.plate_only);
            if (jetpack.getItem() instanceof JetpackModular) stack = jetpack;
        }
        double extension = 0;
        boolean enginesOn = false;
        Player player = wearer.player();
        if (player != null) {
            EntityHbmProps props = HbmPlayerProps.getData(player);
            extension = props.prevWingExtension + (props.wingExtension - props.prevWingExtension) * Frames.partialTick();
            enginesOn = props.jetpackPowered;
        }
        pose.pushPose();
        Poses.mulPose(pose, ArmorRenderer.Pivot.BODY.pose(wearer));
        pose.scale(1F / 16F, 1F / 16F, 1F / 16F);
        renderFromItem(pose, sink, stack, false, light, 1 - extension, enginesOn);
        pose.popPose();
    }

    /** 1.7 {@code renderFromItem}; {@code inSlot} turns it upright for an item and spreads the wings. */
    public static void renderFromItem(PoseStack pose, SubmitSink sink, ItemStack stack, boolean inSlot, int light,
                                      double wings, boolean enginesOn) {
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

        if (thruster == EnumJetpackPart.THRUSTERS) {
            part(pose, sink, THRUSTER, "Thrusters", light);
            if (enginesOn) {
                double len1 = 0.8D + ENGINE_RAND.nextDouble() * 0.4D;
                double len2 = 0.8D + ENGINE_RAND.nextDouble() * 0.4D;
                plume(pose, sink, 7, 15, 5, 1F, 0.8F, 0.2F, 0.75D, len1);
                plume(pose, sink, 7, 15, 5, 0.25F, 0.2F, 0.05F, 1.5D, len1);
                plume(pose, sink, -7, 15, 5, 1F, 0.8F, 0.2F, 0.75D, len2);
                plume(pose, sink, -7, 15, 5, 0.25F, 0.2F, 0.05F, 1.5D, len2);
            }
        }
        if (thruster == EnumJetpackPart.THRUSTER_LARGE) {
            part(pose, sink, THRUSTER_LARGE, "ThrusterLarge", light);
            if (enginesOn) {
                double len = 0.8D + ENGINE_RAND.nextDouble() * 0.4D;
                plume(pose, sink, 0, 23, 8, 0.2F, 0.8F, 1F, 1.5D, len);
                plume(pose, sink, 0, 23, 8, 0.05F, 0.2F, 0.25F, 3D, len);
            }
        }
        if (tank != null) {
            part(pose, sink, TANK, "Tank", light);
            if (JetpackModular.isPartInstalled(stack, EnumJetpackPart.EXTENSION_TANKS)) {
                part(pose, sink, TANK, "ExtensionTanks", light);
            }
        }
        if (flightModel == EnumJetpackPart.STABILIZER) {
            part(pose, sink, STABILIZER, "Stabilizer", light);
            JetpackMode mode = JetpackModular.getMode(stack);
            if (enginesOn && (mode == JetpackMode.STABILIZER || mode == JetpackMode.STABILIZER_HOVER)) {
                double len1 = 1.2D + ENGINE_RAND.nextDouble() * 0.4D;
                double len2 = 1.2D + ENGINE_RAND.nextDouble() * 0.4D;
                plume(pose, sink, 9, 14, 9, 1F, 0.4F, 0.2F, 0.375D, len1);
                plume(pose, sink, 9, 14, 9, 0.25F, 0.1F, 0.05F, 0.625D, len1);
                plume(pose, sink, -9, 14, 9, 1F, 0.4F, 0.2F, 0.375D, len2);
                plume(pose, sink, -9, 14, 9, 0.25F, 0.1F, 0.05F, 0.625D, len2);
            }
        }

        float extension = inSlot ? 12F : (float) (wings * 12);
        if (flightModel == EnumJetpackPart.WINGS) {
            pose.pushPose();
            pose.translate(-extension, 0F, 0F);
            part(pose, sink, WINGS, "WingLeft", light);
            pose.popPose();
            pose.pushPose();
            pose.translate(extension, 0F, 0F);
            part(pose, sink, WINGS, "WingRight", light);
            pose.popPose();
        }
        if (flightModel == EnumJetpackPart.WINGS_LMG) wings(pose, sink, light, extension, LMG, "LMGLeft", "LMGRight");
        if (flightModel == EnumJetpackPart.WINGS_HMG) wings(pose, sink, light, extension, HMG, "HMGLeft", "HMGRight");
        if (flightModel == EnumJetpackPart.WINGS_LASER) {
            wings(pose, sink, light, extension, LASER, "LaserLeft", "LaserRight");
        }
        if (flightModel == EnumJetpackPart.WINGS_ROCKET) {
            wings(pose, sink, light, extension, ROCKET, "RocketLeft", "RocketRight");
        }
        if (flightModel == EnumJetpackPart.WINGS_BOMB) {
            wings(pose, sink, light, extension, BOMB, "BombLeft", "BombRight");
            int amount = inSlot ? 2 : XFactoryJetpack.MAG_BOMB.getAmount(stack, null);
            if (amount >= 2) miniNuke(pose, sink, light, -extension + 23);
            if (amount >= 1) miniNuke(pose, sink, light, extension - 23);
        }
        pose.popPose();
    }

    /** 1.7 {@code JetpackPart.getRenderer}'s common half: one part, framed by kind, over the base. */
    public static void renderPart(PoseStack pose, SubmitSink sink, EnumJetpackPart part, int light) {
        float extension = 12F;
        pose.pushPose();
        pose.mulPose(Axis.XP.rotationDegrees(180F));
        switch (part) {
            case TANK_COALGAS, TANK_JETFUEL, TANK_KEROSENE -> part(pose, sink, TANK, "Tank", light);
            case EXTENSION_TANKS -> {
                pose.translate(3F, -2F, 0F);
                pose.scale(0.875F, 0.875F, 0.875F);
                part(pose, sink, TANK, "Tank", light);
                part(pose, sink, TANK, "ExtensionTanks", light);
            }
            case THRUSTERS -> {
                pose.scale(0.75F, 0.75F, 0.75F);
                part(pose, sink, THRUSTER, "Thrusters", light);
            }
            case THRUSTER_LARGE -> {
                pose.translate(0F, -0.5F, 0F);
                pose.scale(0.625F, 0.625F, 0.625F);
                part(pose, sink, THRUSTER_LARGE, "ThrusterLarge", light);
            }
            case STABILIZER -> {
                pose.translate(1F, -0.5F, 0F);
                pose.scale(0.75F, 0.75F, 0.75F);
                part(pose, sink, STABILIZER, "Stabilizer", light);
            }
            case WINGS -> {
                pose.translate(-1F, 2F, 0F);
                pose.scale(0.75F, 0.75F, 0.75F);
                pose.pushPose();
                pose.translate(-extension, 0F, 0F);
                part(pose, sink, WINGS, "WingLeft", light);
                pose.popPose();
                pose.pushPose();
                pose.translate(extension, 0F, 0F);
                part(pose, sink, WINGS, "WingRight", light);
                pose.popPose();
            }
            case WINGS_LMG -> {
                pose.translate(-4.5F, 6F, 0F);
                pose.scale(0.625F, 0.625F, 0.625F);
                wings(pose, sink, light, extension, LMG, "LMGLeft", "LMGRight");
            }
            case WINGS_HMG -> {
                pose.translate(-4.5F, 6F, 0F);
                pose.scale(0.625F, 0.625F, 0.625F);
                wings(pose, sink, light, extension, HMG, "HMGLeft", "HMGRight");
            }
            case WINGS_LASER -> {
                pose.translate(-2.5F, 3F, 0F);
                pose.scale(0.75F, 0.75F, 0.75F);
                wings(pose, sink, light, extension, LASER, "LaserLeft", "LaserRight");
            }
            case WINGS_ROCKET -> {
                pose.translate(-3F, 5F, 0F);
                pose.scale(0.6875F, 0.6875F, 0.6875F);
                wings(pose, sink, light, extension, ROCKET, "RocketLeft", "RocketRight");
            }
            case WINGS_BOMB -> {
                pose.translate(-4F, 5F, 0F);
                pose.scale(0.625F, 0.625F, 0.625F);
                wings(pose, sink, light, extension, BOMB, "BombLeft", "BombRight");
                miniNuke(pose, sink, light, -extension + 23);
                miniNuke(pose, sink, light, extension - 23);
            }
        }
        part(pose, sink, BASE, "Base", light);
        pose.popPose();
    }

    /** 1.7 {@code renderWings}: each wing and its gun, moved out by {@code extension}. */
    private static void wings(PoseStack pose, SubmitSink sink, int light, float extension, Identifier texture,
                              String left, String right) {
        pose.pushPose();
        pose.translate(-extension, 0F, 0F);
        part(pose, sink, WINGS, "WingLeft", light);
        part(pose, sink, texture, left, light);
        pose.popPose();
        pose.pushPose();
        pose.translate(extension, 0F, 0F);
        part(pose, sink, WINGS, "WingRight", light);
        part(pose, sink, texture, right, light);
        pose.popPose();
    }

    /** A Fat Man mini nuke hanging from a bomb rack. */
    private static void miniNuke(PoseStack pose, SubmitSink sink, int light, double x) {
        float scale = 3F;
        pose.pushPose();
        pose.translate(x, 3D, -3D);
        pose.mulPose(Axis.XP.rotationDegrees(90F));
        pose.scale(scale, scale, scale);
        WavefrontObj obj = fatman();
        sink.submitCustomGeometry(pose, CompatRenderTypes.entityCutoutNoCull(MININUKE),
                (p, buffer) -> obj.renderPart("MiniNuke", p, buffer, light, OverlayTexture.NO_OVERLAY));
        pose.popPose();
    }

    private static void part(PoseStack pose, SubmitSink sink, Identifier texture, String name, int light) {
        WavefrontObj obj = model();
        sink.submitCustomGeometry(pose, CompatRenderTypes.entityCutoutNoCull(texture),
                (p, buffer) -> obj.renderPart(name, p, buffer, light, OverlayTexture.NO_OVERLAY));
    }

    /**
     * 1.7 {@code renderEnginePlume}: an additive eight-sided cone, white-hot at the nozzle, fading out five units down.
     * 1.7's tessellator clamps the boosted core colour to 1.
     */
    private static void plume(PoseStack pose, SubmitSink sink, double x, double y, double z, float r, float g, float b,
                              double scale, double length) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.scale((float) scale, (float) (scale * length), (float) scale);
        sink.submitCustomGeometry(pose, CompatRenderTypes.additive(), (p, buffer) -> {
            double ring1 = 0.8;
            double ringDist = 1.5;
            double ring2 = 1;
            double endDist = 5;
            double ring3 = 0.125;
            float ringAlpha = 0.75F;
            float endAlpha = 0;
            float iMult = 5F;
            float hr = Math.min(r * iMult, 1F);
            float hg = Math.min(g * iMult, 1F);
            float hb = Math.min(b * iMult, 1F);
            Vec3 vec = new Vec3(1, 0, 0);

            for (int i = 0; i < 8; i++) {
                Vec3 next = turn(vec);
                vertex(buffer, p, vec, ring1, 0, r, g, b, 1F);
                vertex(buffer, p, Vec3.ZERO, 0, 0, hr, hg, hb, 1F);
                vertex(buffer, p, Vec3.ZERO, 0, 0, hr, hg, hb, 1F);
                vertex(buffer, p, next, ring1, 0, r, g, b, 1F);
                vec = next;
            }
            for (int i = 0; i < 8; i++) {
                Vec3 next = turn(vec);
                vertex(buffer, p, vec, ring1, 0, r, g, b, 1F);
                vertex(buffer, p, vec, ring2, ringDist, r, g, b, ringAlpha);
                vertex(buffer, p, next, ring2, ringDist, r, g, b, ringAlpha);
                vertex(buffer, p, next, ring1, 0, r, g, b, 1F);
                vec = next;
            }
            for (int i = 0; i < 8; i++) {
                Vec3 next = turn(vec);
                vertex(buffer, p, vec, ring2, ringDist, r, g, b, ringAlpha);
                vertex(buffer, p, vec, ring3, endDist, r, g, b, endAlpha);
                vertex(buffer, p, next, ring3, endDist, r, g, b, endAlpha);
                vertex(buffer, p, next, ring2, ringDist, r, g, b, ringAlpha);
                vec = next;
            }
        });
        pose.popPose();
    }

    /** 1.7 {@code Vec3NT.rotateAroundYDeg(-45)}. */
    private static Vec3 turn(Vec3 vec) {
        return vec.yRot((float) Math.toRadians(-45D));
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, Vec3 dir, double radius, double y,
                               float r, float g, float b, float a) {
        Vertexes.color(buffer, pose, (float) (dir.x * radius), (float) y, (float) (dir.z * radius), r, g, b, a);
    }
}
