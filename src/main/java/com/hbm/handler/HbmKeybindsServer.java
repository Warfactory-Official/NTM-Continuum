package com.hbm.handler;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.handler.HbmKeybinds.EnumKeybind;
import com.hbm.items.IKeybindReceiver;
import com.hbm.items.armor.jetpack.JetpackModular;
import com.hbm.items.tool.ItemToolAbility;
import com.hbm.items.weapon.sedna.factory.XFactoryTurret;
import com.hbm.potion.ModEffects;
import com.hbm.sound.ModGunSounds;
import dev.golem.core.world.Effects;
import dev.golem.core.world.ItemStacks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * Server-side landing point for a reported keybind change.
 *
 * <p>Ported from 1.12.2 {@code HbmKeybindsServer}. Both hands are offered the edge, so an akimbo or
 * offhand weapon reacts too, and an item that does not claim the keybind is skipped rather than being
 * handed an event it would have to filter itself.
 */
public class HbmKeybindsServer {

    private HbmKeybindsServer() {}

    public static void onPressedServer(ServerPlayer player, EnumKeybind keybind, boolean state) {
        if (player == null || keybind == null) return;
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.isEmpty()) continue;
            if (stack.getItem() instanceof IKeybindReceiver receiver
                    && receiver.canHandleKeybind(player, stack, keybind)) {
                receiver.handleKeybind(player, stack, keybind, state);
            }
        }
        // Jetpacks are worn, not held. Keep the existing hand scan for guns and route only the
        // appended flight keys to the server-side flight state.
        if (keybind == EnumKeybind.JETPACK || keybind == EnumKeybind.JETPACK_HOVER
                || keybind == EnumKeybind.JETPACK_HUD || keybind == EnumKeybind.TOGGLE_JETPACK
                || keybind == EnumKeybind.TOGGLE_HEAD || keybind == EnumKeybind.RELOAD
                || keybind == EnumKeybind.THROTTLE_UP_JETPACK || keybind == EnumKeybind.THROTTLE_DOWN_JETPACK
                || keybind == EnumKeybind.GUN_JETPACK) {
            JetpackHandler.handleKeybind(player, keybind, state);
        }
        if (keybind == EnumKeybind.DASH) ArmorDashHandler.setKeyPressed(player, state);
        if (keybind == EnumKeybind.TOGGLE_MAGNET) MagnetToggleHandler.setKeyPressed(player, state); // G-C
        if (keybind == EnumKeybind.ABILITY_CYCLE_REBOUND) ItemToolAbility.setCycleRebound(player, state);
        if (keybind == EnumKeybind.CYCLE_JETPACK && state) JetpackModular.onCycleKeybind(player);

        // swingTime is -1 when this tick's swing packet came first; 1.7 only refuses a swing already under way.
        if (keybind == EnumKeybind.GUN_PRIMARY && state && player.swingTime <= 0 && !player.isBlocking()
                && ItemStacks.hasAttackDamageModifier(player.getMainHandItem())
                && Effects.hasRegistered(player, ModEffects.ESTRADIOL.get())) {
            swordBeam(player);
        }
    }

    public static void swordBeam(ServerPlayer player) {
        EntityBulletBaseMK4 beam = new EntityBulletBaseMK4(player, XFactoryTurret.bullet_config_swordbeam, 10F, 0F,
                -0.1875, -0.0625, 0.5);
        player.level().addFreshEntity(beam);
        beam.setDeltaMovement(beam.getDeltaMovement().add(player.getDeltaMovement().x, 0, player.getDeltaMovement().z));
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModGunSounds.FIRE_TESLA.get(),
                SoundSource.PLAYERS, 0.5F, 2F);
    }
}
