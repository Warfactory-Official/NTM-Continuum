package com.hbm.client.jetpack;

import com.hbm.client.HbmKeybindsClient;
import com.hbm.config.ClientConfig;
import com.hbm.entity.EntityHbmProps;
import com.hbm.extprop.HbmPlayerProps;
import com.hbm.handler.JetpackHandler;
import com.hbm.items.ModFluidNetItems;
import com.hbm.items.armor.jetpack.JetpackGuns;
import com.hbm.items.armor.jetpack.JetpackModular;
import com.hbm.items.armor.jetpack.JetpackModular.JetpackMode;
import com.hbm.items.armor.jetpack.JetpackPart;
import com.hbm.items.armor.jetpack.JetpackPart.EnumJetpackPart;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.Crosshair;
import com.hbm.items.weapon.sedna.factory.XFactoryJetpack;
import com.hbm.items.weapon.sedna.mags.IMagazine;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.golem.core.Ids;
import dev.golem.core.client.ClientTicks;
import dev.golem.core.client.Frames;
import dev.golem.core.client.PlayerRenderHooks;
import dev.golem.core.gui.GuiDraw;
import dev.golem.core.render.CameraInfo;
import dev.golem.core.render.CompatRenderTypes;
import dev.golem.core.render.Vertexes;
import dev.golem.core.render.WorldEffects;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** 1.7's modular jetpack client: the glide tilt, the HUD panel and the gun-wing crosshair. */
public final class JetpackModularClient {

    private static final Identifier MISC = Ids.of("hbm", "textures/misc/overlay_misc.png");
    private static boolean initialized;

    private JetpackModularClient() {}

    public static void init() {
        if (initialized) return;
        initialized = true;
        PlayerRenderHooks.POSE.register("hbm:player", JetpackModularClient::applyPlayerPose);
        WorldEffects.init();
        WorldEffects.onBegin(JetpackModularClient::renderCrosshair);
        ClientTicks.onEndTick(JetpackModularClient::stillLimbs);
    }

    private static boolean gliding(Player player) {
        if (JetpackPart.getWornJetpack(player).isEmpty()) return false;
        EntityHbmProps props = HbmPlayerProps.getData(player);
        return props.wasFlying && props.lastJetpackMode != null;
    }

    /** 26.1 copies the limb swing into the render state before the pose hook runs, so it is also zeroed after the tick. */
    private static void stillLimbs() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        for (Player player : mc.level.players()) if (gliding(player)) player.walkAnimation.setSpeed(0F);
    }

    /**
     * 1.7 {@code setJetpackRotationsPre}: while gliding the player tilts along the glide pitch, about a point one
     * block under 1.7's render origin, and stops swinging its limbs.
     */
    private static void applyPlayerPose(Player player, PoseStack pose, float partialTick) {
        if (!gliding(player)) return;

        if (HbmPlayerProps.getData(player).lastJetpackMode.flightModel.tiltsPlayer()) {
            double pitch = JetpackGuns.getPitch(player, partialTick) - 90D;
            float yaw = player.getYRot();
            Vec3 origin = PlayerRenderHooks.renderOffset(player, partialTick);
            pose.translate(-origin.x, -origin.y - 1D, -origin.z);
            pose.mulPose(Axis.YN.rotationDegrees(yaw));
            pose.mulPose(Axis.XN.rotationDegrees((float) pitch));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            pose.translate(origin.x, origin.y + 1D, origin.z);
        }
        player.walkAnimation.setSpeed(0F);
    }

    /** 1.7 {@code RenderOverhead.renderJetpackCrosshairs}: a green box ten blocks out along the glide. */
    private static void renderCrosshair(CameraInfo camera) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) return;
        if (player.onGround() || player.getAbilities().flying) return;
        if (!JetpackHandler.isBackpackEnabled(player)) return;
        if (JetpackPart.getWornJetpack(player).isEmpty()) return;

        double pitch = JetpackGuns.getPitch(player, Frames.partialTick()) - 90D;
        PoseStack pose = new PoseStack();
        pose.mulPose(Axis.YN.rotationDegrees(player.getYRot()));
        pose.mulPose(Axis.XN.rotationDegrees((float) pitch));
        pose.mulPose(Axis.XN.rotationDegrees(90F));

        Crosshair crs = Crosshair.L_BOX;
        float minU = (crs.x + 1) / 256F;
        float minV = (crs.y + 1) / 256F;
        float maxU = minU + (crs.size - 2) / 256F;
        float maxV = minV + (crs.size - 2) / 256F;
        int green = 0xFF00FF00;
        int light = 0xF000F0;
        WorldEffects.submit(pose, CompatRenderTypes.flatCutout(MISC), 10, (p, buffer) -> {
            Vertexes.vertex(buffer, p, 1, -1, 10, green, maxU, minV, OverlayTexture.NO_OVERLAY, light, 0, 1, 0);
            Vertexes.vertex(buffer, p, -1, -1, 10, green, minU, minV, OverlayTexture.NO_OVERLAY, light, 0, 1, 0);
            Vertexes.vertex(buffer, p, -1, 1, 10, green, minU, maxV, OverlayTexture.NO_OVERLAY, light, 0, 1, 0);
            Vertexes.vertex(buffer, p, 1, 1, 10, green, maxU, maxV, OverlayTexture.NO_OVERLAY, light, 0, 1, 0);
        });
    }

    /** 1.7 {@code RenderScreenOverlay.renderJetpackHUD}, drawn before the hotbar while a modular jetpack is worn. */
    public static void renderHud(GuiGraphicsExtractor graphics) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.options.hideGui) return;
        ItemStack jetpack = JetpackPart.getWornJetpack(player);
        if (jetpack.isEmpty()) return;

        // 1.7 reads the vertical offset into x and the horizontal one into y
        int x = ClientConfig.JETPACK_HUD_OFFSET_VERTICAL;
        int y = ClientConfig.JETPACK_HUD_OFFSET_HORIZONTAL;
        Font font = mc.font;
        boolean enabled = JetpackHandler.isBackpackEnabled(player);

        int yOff = 4;
        int inset = 4;
        int colorFont = 0xb0b0b0;
        int colorBG = 0xff404040;
        int colorFrame = 0xff000000;
        int lineHeight = 10;
        int iconHeight = 18;
        int sepHeight = 2;
        int postIconInset = 22;
        int width = 120;

        int modeCount = 0;
        for (JetpackMode mode : JetpackMode.VALUES) {
            if (JetpackModular.supportsMode(jetpack, mode)) {
                modeCount++;
                int length = font.width(modeName(mode)) + 10;
                if (width < length) width = length;
            }
        }

        String toggleKeybind = keyName(HbmKeybindsClient.toggleJetpackKey);
        String throttleDown = keyName(HbmKeybindsClient.jetpackThrottleDownKey);
        String throttleUp = keyName(HbmKeybindsClient.jetpackThrottleUpKey);
        // port: modern key names ("Down Arrow") are wider than 1.7's ("DOWN"), so the throttle line also sets the width
        width = Math.max(width, inset * 2 + font.width(throttleDown) + 48 + font.width(throttleUp));

        double scale = ClientConfig.JETPACK_HUD_SCALE;
        if (scale <= 0.01) scale = 0.01D;

        EnumJetpackPart tank = JetpackModular.getInstalledTank(jetpack);
        IMagazine<BulletConfig> mag = null;
        EnumJetpackPart wings = JetpackModular.getInstalledFlightModel(jetpack);
        if (wings == EnumJetpackPart.WINGS_LMG) mag = XFactoryJetpack.MAG_LMG;
        if (wings == EnumJetpackPart.WINGS_HMG) mag = XFactoryJetpack.MAG_HMG;
        if (wings == EnumJetpackPart.WINGS_LASER) mag = XFactoryJetpack.MAG_LASER;
        if (wings == EnumJetpackPart.WINGS_ROCKET) mag = XFactoryJetpack.MAG_ROCKET;
        if (wings == EnumJetpackPart.WINGS_BOMB) mag = XFactoryJetpack.MAG_BOMB;

        int height = lineHeight * (4 + modeCount) + sepHeight + 8;
        if (tank != null && tank.tankType() != null) height += iconHeight + sepHeight;
        if (mag != null) height += iconHeight + sepHeight;

        if (ClientConfig.JETPACK_HUD_MIRROR_HORIZONTALLY) {
            x = (int) (mc.getWindow().getGuiScaledWidth() / scale - x - width);
        }
        if (ClientConfig.JETPACK_HUD_MIRROR_VERTICALLY) {
            y = (int) (mc.getWindow().getGuiScaledHeight() / scale - y - height);
        }

        GuiDraw.pushMatrix(graphics);
        GuiDraw.scale(graphics, (float) scale, (float) scale);

        GuiDraw.fill(graphics, x, y, x + width, y + height, colorBG);
        GuiDraw.fill(graphics, x + 1, y + 1, x + 2, y + height - 1, colorFrame);
        GuiDraw.fill(graphics, x + width - 2, y + 1, x + width - 1, y + height - 1, colorFrame);
        GuiDraw.fill(graphics, x + 1, y + 1, x + width - 1, y + 2, colorFrame);
        GuiDraw.fill(graphics, x + 1, y + height - 2, x + width - 1, y + height - 1, colorFrame);

        Vec3 vec = new Vec3(player.getX() - player.xo, player.getY() - player.yo, player.getZ() - player.zo);

        String enabledDisabled = enabled ? "Jetpack Enabled" : "Jetpack Disabled";

        String speed = "Speed:";
        String vel = ((int) Math.round(vec.length() * 20 * 100)) / 100D + "";
        if (vel.charAt(vel.length() - 3) != '.') vel += "0";
        int velOffset = vel.length() < 5 ? 12 : vel.length() < 6 ? 6 : 0;
        vel += " m/s";

        String availableModes = "Jetpack Modes";
        String cycleKeybind = keyName(HbmKeybindsClient.cycleJetpackKey);

        GuiDraw.text(graphics, font, toggleKeybind, x + inset, y + yOff, colorFont, true);
        GuiDraw.text(graphics, font, enabledDisabled, x + inset + font.width(toggleKeybind) + 4, y + yOff,
                enabled ? 0x00ff00 : 0xff0000, true);
        yOff += lineHeight;

        GuiDraw.text(graphics, font, throttleDown, x + inset, y + yOff, colorFont, true);
        int throttleStart = x + inset + font.width(throttleDown) + 4;
        int throttleLength = (int) Math.round(JetpackModular.getThrottle(jetpack) * 40);
        GuiDraw.fill(graphics, throttleStart, y + yOff, throttleStart + 40, y + yOff + 7, 0xff000000);
        GuiDraw.fill(graphics, throttleStart, y + yOff, throttleStart + throttleLength, y + yOff + 7, 0xffffffff);
        GuiDraw.text(graphics, font, throttleUp, x + inset + font.width(throttleDown) + 8 + 40, y + yOff, colorFont,
                true);
        yOff += lineHeight;

        GuiDraw.text(graphics, font, speed, x + inset, y + yOff, colorFont, true);
        GuiDraw.text(graphics, font, vel, x + inset + velOffset + font.width(speed) + 4, y + yOff, 0xffffff, true);
        yOff += lineHeight + sepHeight;

        GuiDraw.fill(graphics, x + 1, y + yOff - 2, x + width - 1, y + yOff - 1, colorFrame);

        if (mag != null) {
            GuiDraw.item(graphics, mag.getIconForHUD(jetpack, player), x + inset, y + yOff);
            GuiDraw.text(graphics, font, mag.reportAmmoStateForHUD(jetpack, player), x + inset + postIconInset,
                    y + yOff + 9 - font.lineHeight / 2,
                    mag.getAmount(jetpack, player.getInventory()) > 0 ? 0xffffff : 0xff0000, true);
            yOff += iconHeight + sepHeight;
            GuiDraw.fill(graphics, x + 1, y + yOff - 3, x + width - 1, y + yOff - 2, colorFrame);
        }

        if (tank != null && tank.tankType() != null) {
            GuiDraw.item(graphics, ModFluidNetItems.canister_full.get().make(tank.tankType(), 1_000), x + inset,
                    y + yOff - 1);
            int percent = (int) Math.round(JetpackModular.getFuel(jetpack) * 100D / JetpackModular.getMaxFuel(jetpack));
            GuiDraw.text(graphics, font, percent + "%", x + inset + postIconInset, y + yOff + 8 - font.lineHeight / 2,
                    percent > 25 ? 0x00ff00 : percent > 10 ? 0xffff00 : 0xff0000, true);
            yOff += iconHeight + sepHeight;
            GuiDraw.fill(graphics, x + 1, y + yOff - 3, x + width - 1, y + yOff - 2, colorFrame);
        }

        GuiDraw.text(graphics, font, cycleKeybind, x + inset, y + yOff, colorFont, true);
        GuiDraw.text(graphics, font, availableModes, x + inset + font.width(cycleKeybind) + 4, y + yOff, 0xff8000,
                true);
        yOff += lineHeight;

        JetpackMode current = JetpackModular.getMode(jetpack);
        for (JetpackMode mode : JetpackMode.VALUES) {
            if (JetpackModular.supportsMode(jetpack, mode)) {
                GuiDraw.text(graphics, font, modeName(mode), x + inset, y + yOff,
                        current == mode ? 0xffff00 : 0xffffff, true);
                yOff += lineHeight;
            }
        }
        GuiDraw.popMatrix(graphics);
    }

    private static String modeName(JetpackMode mode) {
        return Component.translatable("jetpack." + mode.name().toLowerCase(Locale.US)).getString();
    }

    private static String keyName(KeyMapping key) {
        return "[" + key.getTranslatedKeyMessage().getString() + "]";
    }
}
