package com.hbm.sound;

import com.hbm.Constants;
import com.hbm.registration.Reg;
import dev.golem.core.registry.DeferredRegister;
import dev.golem.core.registry.RegistryObject;
import net.minecraft.sounds.SoundEvent;

/**
 * Sound events for nuclear detonations, detonators, and radiation sickness.
 */
public final class ModSounds {

    private ModSounds() {}

    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.createSounds(Constants.MOD_ID);
    private static final Reg REG = Reg.of(SOUNDS);

    public static final RegistryObject<SoundEvent> TECH_BLEEP = register("item.tech_bleep");
    public static final RegistryObject<SoundEvent> TECH_BOOP = register("item.tech_boop");
    public static final RegistryObject<SoundEvent> VOMIT = register("entity.vomit");
    public static final RegistryObject<SoundEvent> COUGH = register("player.cough");

    public static final RegistryObject<SoundEvent> NUCLEAR_EXPLOSION = register("weapon.nuclear_explosion");
    public static final RegistryObject<SoundEvent> MUKE_EXPLOSION = register("weapon.muke_explosion");
    public static final RegistryObject<SoundEvent> EXPLOSION_SMALL_NEAR = register("weapon.explosion_small_near");
    public static final RegistryObject<SoundEvent> EXPLOSION_SMALL_FAR = register("weapon.explosion_small_far");
    public static final RegistryObject<SoundEvent> EXPLOSION_LARGE_NEAR = register("weapon.explosion_large_near");
    public static final RegistryObject<SoundEvent> EXPLOSION_LARGE_FAR = register("weapon.explosion_large_far");
    public static final RegistryObject<SoundEvent> EXPLOSION_TINY = register("weapon.explosion_tiny");
    public static final RegistryObject<SoundEvent> LASER_BANG = register("weapon.laser_bang");
    public static final RegistryObject<SoundEvent> FSTBMB_PING = register("weapon.fstbmb_ping");
    public static final RegistryObject<SoundEvent> FSTBMB_START = register("weapon.fstbmb_start");
    public static final RegistryObject<SoundEvent> UFO_BLAST = register("ufo_blast");

    private static RegistryObject<SoundEvent> register(String name) {
        return REG.sound(name);
    }

    public static void init() {}
}
