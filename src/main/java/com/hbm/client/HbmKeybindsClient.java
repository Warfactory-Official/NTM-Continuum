package com.hbm.client;

import com.hbm.client.jetpack.JetpackClientVisuals;
import com.hbm.config.GeneralConfig;
import com.hbm.handler.HbmKeybinds.EnumKeybind;
import com.hbm.handler.JetpackHandler;
import com.hbm.inventory.gui.GUIScreenCalculator;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.impl.ItemGunChargeThrower;
import com.hbm.packet.DuckPayload;
import com.hbm.packet.KeybindPayload;
import com.mojang.blaze3d.platform.InputConstants;
import dev.golem.core.client.ClientTicks;
import dev.golem.core.client.KeyMappings;
import dev.golem.core.client.MouseInput;
import dev.golem.core.client.PlayerInputs;
import dev.golem.core.hook.Hook;
import dev.golem.core.net.GolemNetwork;
import dev.golem.core.world.ItemStacks;
import java.util.Arrays;
import java.util.UUID;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/**
 * The client half of HBM's keybinds: registers the mappings, watches them, and reports every change to
 * the server.
 *
 * <p>Ported from the client parts of 1.12.2 {@code HbmKeybinds}. The design point is that this reports
 * <em>state</em>, never intent: "the trigger is down", not "fire a shot". Everything else is the
 * server's decision, so a modified client cannot fire faster than the gun cycles.
 *
 * <p>Default bindings match upstream: primary is the vanilla attack button, secondary and tertiary are
 * the right and middle mouse buttons (upstream's {@code -99}/{@code -98} are 1.12's spelling of exactly
 * those), and reload is R.
 */
public final class HbmKeybindsClient {

    private static final String CATEGORY = "hbm";

    public static KeyMappings.Mapping reloadKey;
    public static KeyMappings.Mapping gunSecondaryKey;
    public static KeyMappings.Mapping gunTertiaryKey;
    public static KeyMappings.Mapping qmawKey;
    public static KeyMappings.Mapping jetpackActivateKey;
    public static KeyMappings.Mapping jetpackHoverKey;
    public static KeyMappings.Mapping jetpackHudKey;
    public static KeyMappings.Mapping toggleJetpackKey;
    public static KeyMappings.Mapping toggleHeadKey;
    public static KeyMappings.Mapping cycleJetpackKey;
    public static KeyMappings.Mapping jetpackThrottleUpKey;
    public static KeyMappings.Mapping jetpackThrottleDownKey;
    /** 1.7 {@code calculatorKey} (N): opens {@link GUIScreenCalculator} from the world. */
    public static KeyMappings.Mapping calculatorKey;

    private static boolean lastJetpack;
    private static boolean lastJetpackHover;
    private static boolean lastJetpackHud;
    private static boolean lastToggleJetpack;
    private static boolean lastToggleHead;
    /** 1.7 {@code ModEventHandlerClient.ducked}: O asks for the duck once per client session. */
    private static boolean ducked;

    /** Last reported state per keybind, so only edges go over the wire. */
    private static final boolean[] LAST_STATE = new boolean[EnumKeybind.VALUES.length];

    private HbmKeybindsClient() {}

    public static void register() {
        reloadKey = KeyMappings.register(CATEGORY, "key.hbm.reload", InputConstants.KEY_R, CATEGORY);
        gunSecondaryKey = KeyMappings.register(CATEGORY, "key.hbm.gunSecondary",
                InputConstants.Type.MOUSE, 1, CATEGORY);
        gunTertiaryKey = KeyMappings.register(CATEGORY, "key.hbm.gunTertiary",
                InputConstants.Type.MOUSE, 2, CATEGORY);
        qmawKey = KeyMappings.register(CATEGORY, "key.hbm.qmaw", InputConstants.KEY_F1, CATEGORY);
        jetpackActivateKey = KeyMappings.register(CATEGORY, "key.jetpack_activate", InputConstants.KEY_J, CATEGORY);
        jetpackHoverKey = KeyMappings.register(CATEGORY, "key.jetpack_hover", InputConstants.KEY_H, CATEGORY);
        jetpackHudKey = KeyMappings.register(CATEGORY, "key.jetpack_hud", InputConstants.KEY_U, CATEGORY);
        toggleJetpackKey = KeyMappings.register(CATEGORY, "key.hbm.toggleBack", InputConstants.KEY_C, CATEGORY);
        toggleHeadKey = KeyMappings.register(CATEGORY, "key.hbm.toggleHUD", InputConstants.KEY_V, CATEGORY);
        // port: 1.7 binds F, vanilla's swap-hands key here; H is shared with hover, which only the glider jetpack uses
        cycleJetpackKey = KeyMappings.register(CATEGORY, "key.hbm.cycleJetpack", InputConstants.KEY_H, CATEGORY);
        jetpackThrottleUpKey = KeyMappings.register(CATEGORY, "key.hbm.throttleUp", InputConstants.KEY_UP, CATEGORY);
        jetpackThrottleDownKey = KeyMappings.register(CATEGORY, "key.hbm.throttleDown", InputConstants.KEY_DOWN, CATEGORY);
        calculatorKey = KeyMappings.register(CATEGORY, "key.hbm.calculator", InputConstants.KEY_N, CATEGORY);

        MouseInput.onButton(HbmKeybindsClient::onMouseButton);
        ClientTicks.onEndTick(HbmKeybindsClient::onEndTick);
    }

    private static void onEndTick() {
        Minecraft mc = Minecraft.getInstance();
        JetpackClientVisuals.tick();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            // Leaving a world must not leave the server believing a trigger is still held.
            Arrays.fill(LAST_STATE, false);
            lastJetpack = lastJetpackHover = lastJetpackHud = false;
            lastToggleJetpack = lastToggleHead = false;
            return;
        }

        // 1.7 KeyInputEvent: only fires with no screen open; the calculator replaces the (absent) screen.
        while (calculatorKey.consumeClick()) {
            if (mc.screen == null) mc.setScreen(new GUIScreenCalculator());
        }

        // 1.7 reads the raw O key, not a mapping: there is no Controls entry for it.
        if (!ducked && mc.screen == null && KeyMappings.isKeyDown(GLFW.GLFW_KEY_O)) {
            ducked = true;
            GolemNetwork.sendToServer(DuckPayload.CODEC, new DuckPayload());
        }

        PlayerInputs.State input = PlayerInputs.read(player);
        JetpackHandler.sendInput(player, input.forward(), input.strafe(), input.jump(),
                input.sneak(), input.sprint());

        // Legacy HbmKeybinds.JETPACK follows vanilla Jump; only the advanced glider has a J toggle.
        boolean jetpack = mc.screen == null && (JetpackHandler.hasGlider(player)
                ? jetpackActivateKey.isHeld() : KeyMappings.isHeld(mc.options.keyJump));
        boolean hover = mc.screen == null && jetpackHoverKey.isHeld();
        boolean hud = mc.screen == null && jetpackHudKey.isHeld();
        boolean toggleJetpack = mc.screen == null && toggleJetpackKey.isHeld();
        boolean toggleHead = mc.screen == null && toggleHeadKey.isHeld();
        reportJetpack(player, EnumKeybind.JETPACK, jetpack, lastJetpack);
        reportJetpack(player, EnumKeybind.JETPACK_HOVER, hover, lastJetpackHover);
        reportJetpack(player, EnumKeybind.JETPACK_HUD, hud, lastJetpackHud);
        reportJetpack(player, EnumKeybind.TOGGLE_JETPACK, toggleJetpack, lastToggleJetpack);
        reportJetpack(player, EnumKeybind.TOGGLE_HEAD, toggleHead, lastToggleHead);
        lastJetpack = jetpack;
        lastJetpackHover = hover;
        lastJetpackHud = hud;
        lastToggleJetpack = toggleJetpack;
        lastToggleHead = toggleHead;
        report(EnumKeybind.CYCLE_JETPACK, mc.screen == null && cycleJetpackKey.isHeld());
        report(EnumKeybind.THROTTLE_UP_JETPACK, mc.screen == null && jetpackThrottleUpKey.isHeld());
        report(EnumKeybind.THROTTLE_DOWN_JETPACK, mc.screen == null && jetpackThrottleDownKey.isHeld());
        // 1.7 binds the jetpack guns to the left mouse button without a Controls entry: the attack key
        report(EnumKeybind.GUN_JETPACK, mc.screen == null && KeyMappings.isHeld(mc.options.keyAttack));

        boolean holdingGun = holdingGun(player);
        // A screen is open: report everything released, so opening the inventory mid-burst stops it.
        boolean suppressed = mc.screen != null || !holdingGun;

        // The vanilla attack mapping is drained below, so poll its physical mouse button.
        // Keyboard rebindings retain their ordinary mapping state.
        boolean primary = !suppressed && KeyMappings.isHeld(mc.options.keyAttack);
        // The sword beam reads the attack key from any weapon, not only guns.
        if (!holdingGun && mc.screen == null && ItemStacks.hasAttackDamageModifier(player.getMainHandItem())) {
            primary = KeyMappings.isHeld(mc.options.keyAttack);
        }
        report(EnumKeybind.GUN_PRIMARY, primary);
        // isHeld, not isDown: on 1.20.1 vanilla tracks only one binding per key, so a bind sharing
        // a mouse button with Use or Pick Block never receives state at all (see KeyMappings.Mapping).
        report(EnumKeybind.GUN_SECONDARY, !suppressed && gunSecondaryKey.isHeld());
        report(EnumKeybind.GUN_TERTIARY, !suppressed && gunTertiaryKey.isHeld());
        // the modular jetpack reloads its wing pods with this key too, gun or not
        report(EnumKeybind.RELOAD, mc.screen == null && reloadKey.isHeld());

        if (holdingGun && mc.screen == null) {
            suppressAttack(mc);
            updateAiming(player);
            ItemGunBaseNT.clientHeldTick(player);
            if (player.getMainHandItem().getItem() instanceof ItemGunChargeThrower) {
                Entity hook = null;
                UUID hookId = ItemGunChargeThrower.getLastHook(player.getMainHandItem());
                if (hookId != null) {
                    for (Entity e : mc.level.entitiesForRendering()) {
                        if (hookId.equals(e.getUUID())) { hook = e; break; }
                    }
                }
                ItemGunChargeThrower.clientGrappleTick(player, hook,
                        primary, !suppressed && gunSecondaryKey.isHeld());
            }
        }
    }

    /**
     * Stops the attack button from also mining, swinging and cracking blocks while a gun is held.
     *
     * <p>Upstream does this by reflecting into {@code KeyMapping}'s private static binding map and
     * unregistering the conflicting key. That reflection is not portable, so the key is
     * cleared every tick and its buffered clicks are drained instead, with the same visible result. The item's own {@code compatCanDestroyBlock} is the server-side backstop.
     */
    private static void suppressAttack(Minecraft mc) {
        drain(mc.options.keyAttack);
        // Clear other vanilla actions only while they actually overlap a gun binding. This preserves
        // user rebindings while retaining the old mod's "gun action wins" behavior.
        // 1.7 1.34_enableKeybindOverlap gates the overlap handling
        if (!GeneralConfig.enableKeybindOverlap) return;
        if (overlapsGunBinding(mc.options.keyUse, mc)) drain(mc.options.keyUse);
        if (overlapsGunBinding(mc.options.keyPickItem, mc)) drain(mc.options.keyPickItem);
    }

    /** Drains overlaps immediately after mappings update, before vanilla handles the buffered click. */
    private static void onMouseButton(int button, boolean pressed) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.screen != null
                || !holdingGun(player)) {
            return;
        }

        boolean primary = KeyMappings.matchesMouse(mc.options.keyAttack, button);
        boolean secondary = KeyMappings.matchesMouse(gunSecondaryKey, button);
        boolean tertiary = KeyMappings.matchesMouse(gunTertiaryKey, button);
        boolean reload = KeyMappings.matchesMouse(reloadKey, button);
        if (!primary && !secondary && !tertiary && !reload) return;

        if (KeyMappings.matchesMouse(mc.options.keyAttack, button)) drain(mc.options.keyAttack);
        if (KeyMappings.matchesMouse(mc.options.keyUse, button)) drain(mc.options.keyUse);
        if (KeyMappings.matchesMouse(mc.options.keyPickItem, button)) drain(mc.options.keyPickItem);

        if (primary) report(EnumKeybind.GUN_PRIMARY, pressed);
        if (secondary) report(EnumKeybind.GUN_SECONDARY, pressed);
        if (tertiary) report(EnumKeybind.GUN_TERTIARY, pressed);
        if (reload) report(EnumKeybind.RELOAD, pressed);
    }

    /** Clears a vanilla bind's held state and any clicks it buffered this tick. */
    private static void drain(KeyMapping mapping) {
        mapping.setDown(false);
        while (mapping.consumeClick()) {
            // A click buffered this tick would otherwise still fire on the next one.
        }
    }

    private static boolean overlapsGunBinding(KeyMapping mapping, Minecraft mc) {
        return mapping.same(mc.options.keyAttack)
                || mapping.same(gunSecondaryKey)
                || mapping.same(gunTertiaryKey)
                || mapping.same(reloadKey);
    }

    /** Advances the aim transition. Upstream runs this from the item's client-side update. */
    private static void updateAiming(LocalPlayer player) {
        ItemStack held = player.getMainHandItem();
        if (!isGun(held)) held = player.getOffhandItem();
        if (!isGun(held)) return;

        ItemGunBaseNT.prevAimingProgress = ItemGunBaseNT.aimingProgress;
        boolean aiming = ItemGunBaseNT.getIsAiming(held);
        float aimSpeed = 0.25F;
        if (aiming && ItemGunBaseNT.aimingProgress < 1F) ItemGunBaseNT.aimingProgress += aimSpeed;
        if (!aiming && ItemGunBaseNT.aimingProgress > 0F) ItemGunBaseNT.aimingProgress -= aimSpeed;
        ItemGunBaseNT.aimingProgress = Math.max(0F, Math.min(1F, ItemGunBaseNT.aimingProgress));
    }

    /** The state last reported to the server for {@code keybind}: what the client holds right now. */
    public static boolean isHeld(EnumKeybind keybind) {
        return LAST_STATE[keybind.ordinal()];
    }

    private static void report(EnumKeybind keybind, boolean state) {
        if (LAST_STATE[keybind.ordinal()] == state) return;
        LAST_STATE[keybind.ordinal()] = state;
        GolemNetwork.sendToServer(KeybindPayload.CODEC, new KeybindPayload(keybind.ordinal(), state));
    }

    private static void reportJetpack(LocalPlayer player, EnumKeybind keybind, boolean state, boolean previous) {
        if (state == previous) return;
        // Predict the edge locally; the glider's normal armor tick remains the single local movement tick.
        JetpackHandler.handleKeybind(player, keybind, state);
        GolemNetwork.sendToServer(KeybindPayload.CODEC, new KeybindPayload(keybind.ordinal(), state));
    }

    @FunctionalInterface
    public interface GunInputVeto {
        /** True when another mod's weapon owns attack/use input for {@code player}, so NTM must leave the keys alone. */
        boolean owns(LocalPlayer player);
    }

    /** Stops NTM treating the player as gun-holding (no reporting, no draining of attack/use); any true answer wins. */
    public static final Hook<GunInputVeto> GUN_INPUT_VETO = Hook.of(listeners -> player -> {
        for (GunInputVeto listener : listeners) {
            if (listener.owns(player)) return true;
        }
        return false;
    });

    private static boolean holdingGun(LocalPlayer player) {
        if (!isGun(player.getMainHandItem()) && !isGun(player.getOffhandItem())) return false;
        return GUN_INPUT_VETO.isEmpty() || !GUN_INPUT_VETO.invoker().owns(player);
    }

    private static boolean isGun(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof ItemGunBaseNT;
    }
}
