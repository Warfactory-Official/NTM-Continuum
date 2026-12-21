package com.hbm.client;

import com.hbm.client.anim.HbmAnimations;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.GunAnimation;
import com.hbm.items.weapon.sedna.impl.ItemGunChemthrower;
import com.hbm.items.weapon.sedna.impl.ItemGunDrill;
import com.hbm.items.weapon.sedna.impl.ItemGunStinger;
import com.hbm.packet.CasingEjectPayload;
import com.hbm.packet.GunCasingEjectPayload;
import com.hbm.packet.MuzzleFlashPayload;
import com.hbm.sound.ModGunSounds;
import com.hbm.sound.ModSounds;
import com.hbm.util.GameTime;
import dev.golem.core.client.ClientTicks;
import dev.golem.core.world.Compat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Client-owned muzzle, casing and gun-loop state shared by packet handlers and weapon renderers. */
public final class GunEffectState {
    /** Each observed entity's last flash per hand, by {@link InteractionHand} ordinal. */
    private static final Map<LivingEntity, long[]> FLASHES = new HashMap<>();
    // The local player's held gun: each configuration's last animation cue and the client tick it arrived. The
    // server's animation clock is not synced (GunTimers), so client effects time themselves from the cues.
    private static final GunAnimation[] CUES = new GunAnimation[8];
    private static final long[] CUE_TICKS = new long[8];
    private static @Nullable Player heldPlayer;
    private static @Nullable Item heldItem;
    private static int heldSlot;
    private static final Map<LivingEntity, GunLoopSound> LOOPS = new HashMap<>();
    private static Consumer<CasingEjectPayload> casingHandler;
    private static Consumer<GunCasingEjectPayload> gunCasingHandler;
    private static boolean installed;

    private GunEffectState() {}

    public static void install() {
        if (installed) return;
        installed = true;
        ClientTicks.onEndTick(GunEffectState::tick);
    }

    public static void setCasingHandler(Consumer<CasingEjectPayload> handler) {
        casingHandler = handler;
    }

    public static void setGunCasingHandler(Consumer<GunCasingEjectPayload> handler) {
        gunCasingHandler = handler;
    }

    public static void handleCasing(CasingEjectPayload payload) {
        Consumer<CasingEjectPayload> handler = casingHandler;
        if (handler != null) handler.accept(payload);
    }

    public static void handleGunCasing(GunCasingEjectPayload payload) {
        Consumer<GunCasingEjectPayload> handler = gunCasingHandler;
        if (handler != null) handler.accept(payload);
    }

    public static void markMuzzleFlash(MuzzleFlashPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) return;
        LivingEntity entity = entity(level, payload.entityId());
        if (entity == null || entity == minecraft.player
                || !(entity.getItemInHand(payload.hand()).getItem() instanceof ItemGunBaseNT)) return;
        FLASHES.computeIfAbsent(entity, key -> new long[] {-1L, -1L})[payload.hand().ordinal()] = GameTime.millis(level);
    }

    /** The last flash of {@code stack}, told apart from an identical stack in the other hand by identity. */
    public static long flashAt(LivingEntity entity, ItemStack stack) {
        long[] flashes = FLASHES.get(entity);
        if (flashes == null) return -1L;
        return flashes[(entity.getOffhandItem() == stack ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND).ordinal()];
    }

    /** A change of local player, main-hand item or selected slot re-equips every configuration as of this tick. */
    private static void updateHeldItem(Player player) {
        Item item = player.getMainHandItem().getItem();
        int slot = Compat.selectedSlot(player);
        if (player == heldPlayer && item == heldItem && slot == heldSlot) return;
        heldPlayer = player;
        heldItem = item;
        heldSlot = slot;
        Arrays.fill(CUES, GunAnimation.EQUIP);
        Arrays.fill(CUE_TICKS, player.level().getGameTime());
    }

    /** The server cued {@code cue} on the main-hand gun's configuration {@code config}, whether or not it animates. */
    public static void recordCue(Player player, GunAnimation cue, int config) {
        updateHeldItem(player);
        CUES[config] = cue;
        CUE_TICKS[config] = player.level().getGameTime();
    }

    public static GunAnimation lastCue(int config) {
        return CUES[config];
    }

    /** Client ticks since {@link #lastCue}. */
    public static int cueAge(Level level, int config) {
        return (int) (level.getGameTime() - CUE_TICKS[config]);
    }

    public static void clear() {
        FLASHES.clear();
        LOOPS.values().forEach(GunLoopSound::stopLoop);
        LOOPS.clear();
    }

    private static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null) {
            clear();
            return;
        }
        long now = GameTime.millis(level);
        if (level.getGameTime() % 30L == 0L) FLASHES.values().removeIf(stamps -> now - Math.max(stamps[0], stamps[1]) >= 150L);
        updateHeldItem(minecraft.player);
        ItemStack stack = minecraft.player.getMainHandItem();
        if (stack.getItem() instanceof ItemGunStinger
                && ItemGunStinger.getLockonProgress(stack) > 0 && !ItemGunBaseNT.getIsLockedOn(stack)) {
            updateLoop(minecraft.player, ModGunSounds.LOCKON.get(), 1F, 1F);
        } else if ((stack.getItem() instanceof ItemGunChemthrower || isFlamer(stack))
                && lastCue(0) == GunAnimation.CYCLE && cueAge(level, 0) < 5) {
            updateLoop(minecraft.player, ModGunSounds.FIRE_FLAMER_LOOP.get(), 1F, 1F);
        } else if (isTau(stack) && lastCue(0) == GunAnimation.SPINUP && cueAge(level, 0) < 300) {
            int timer = cueAge(level, 0);
            updateLoop(minecraft.player, ModGunSounds.TAU_LOOP.get(), 1F, 0.75F + timer * 0.01F);
        } else if (stack.getItem() instanceof ItemGunDrill) {
            double speed = HbmAnimations.getRelevantTransformation("SPEED")[0];
            if (speed > 0D) updateLoop(minecraft.player, ModSounds.ELECTRIC_HUM.get(),
                    (float) speed, (float) speed);
            else stopLoop(minecraft.player);
        } else {
            stopLoop(minecraft.player);
        }
    }

    private static void updateLoop(LivingEntity entity, SoundEvent event, float volume, float pitch) {
        GunLoopSound loop = LOOPS.get(entity);
        if (loop == null || loop.isStopped() || loop.event != event) {
            if (loop != null) loop.stopLoop();
            loop = new GunLoopSound(event, entity, volume, pitch);
            LOOPS.put(entity, loop);
            Minecraft.getInstance().getSoundManager().play(loop);
        } else {
            loop.update(volume, pitch);
        }
    }

    private static void stopLoop(LivingEntity entity) {
        GunLoopSound loop = LOOPS.remove(entity);
        if (loop != null) loop.stopLoop();
    }

    private static boolean isFlamer(ItemStack stack) {
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return path.equals("gun_flamer") || path.equals("gun_flamer_topaz")
                || path.equals("gun_flamer_daybreaker");
    }

    private static boolean isTau(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().equals("gun_tau");
    }

    private static LivingEntity entity(ClientLevel level, int id) {
        return level.getEntity(id) instanceof LivingEntity living ? living : null;
    }

    private static final class GunLoopSound extends AbstractTickableSoundInstance {
        private final SoundEvent event;
        private final LivingEntity entity;

        private GunLoopSound(SoundEvent event, LivingEntity entity, float volume, float pitch) {
            super(event, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.event = event;
            this.entity = entity;
            this.volume = volume;
            this.pitch = pitch;
            this.looping = true;
            this.x = entity.getX();
            this.y = entity.getY();
            this.z = entity.getZ();
        }

        private void update(float volume, float pitch) {
            this.volume = volume;
            this.pitch = pitch;
            this.x = entity.getX();
            this.y = entity.getY();
            this.z = entity.getZ();
        }

        private void stopLoop() {
            stop();
        }

        @Override
        public void tick() {
            if (entity.isRemoved()) stop();
            else {
                x = entity.getX();
                y = entity.getY();
                z = entity.getZ();
            }
        }
    }
}
