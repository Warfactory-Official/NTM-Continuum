package com.hbm.lib;

import com.hbm.Constants;
import dev.golem.core.Ids;
import dev.golem.core.hook.Hook;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/**
 * HBM damage sources, ported from 1.12.2's {@code ModDamageSource}. Damage types are data-driven in
 * 26.1: each key here has a matching {@code data/hbm/damage_type/<id>.json}, and the old builder flags
 * ({@code setDamageBypassesArmor()} / {@code setDamageIsAbsolute()} / creative) are vanilla damage-type
 * <b>tags</b> ({@code minecraft:bypasses_armor}, {@code bypasses_effects}, {@code bypasses_invulnerability})
 * in {@code data/minecraft/tags/damage_type/}. Death messages: {@code death.attack.<message_id>} lang keys.
 *
 * <p>{@code DamageSources.source(...)} is private in 26.1, so sources are built from the public
 * {@link DamageSource} constructor via the registry holder.
 */
public final class ModDamageSources {

    private ModDamageSources() {}

    /** bypasses armor (old: {@code setDamageBypassesArmor()}) */
    public static final ResourceKey<DamageType> RADIATION = key("radiation");
    /** absolute + bypasses armor + hits creative (old digamma) */
    public static final ResourceKey<DamageType> DIGAMMA = key("digamma");
    /** absolute + bypasses armor */
    public static final ResourceKey<DamageType> MONOXIDE = key("monoxide");
    /** absolute + bypasses armor */
    public static final ResourceKey<DamageType> ASBESTOS = key("asbestos");
    /** absolute + bypasses armor */
    public static final ResourceKey<DamageType> BLACKLUNG = key("blacklung");
    /** The BJ helmet's self-ejection failure (old {@code ModDamageSource.lunar}). */
    public static final ResourceKey<DamageType> LUNAR = key("lunar");
    /** The dark fusion core's radiation field: absolute, armour-bypassing, and reaches creative. */
    public static final ResourceKey<DamageType> AMS = key("ams");
    /** Standing inside the core, or in an emitter beam: absolute and armour-bypassing. */
    public static final ResourceKey<DamageType> AMS_CORE = key("ams_core");
    /** Absolute, armour-bypassing pull damage from an active black hole. */
    public static final ResourceKey<DamageType> BLACKHOLE = key("blackhole");
    /** Projectile damage from a tumbling block fragment. */
    public static final ResourceKey<DamageType> RUBBLE = key("rubble");
    /** Projectile damage from the old shrapnel entity. */
    public static final ResourceKey<DamageType> SHRAPNEL = key("shrapnel");
    /** Impaled on spikes (old {@code ModDamageSource.spikes}: bypasses armour). */
    public static final ResourceKey<DamageType> SPIKES = key("spikes");
    /** The sawmill's operating blade: absolute and bypasses armor (old damage id: {@code blender}). */
    public static final ResourceKey<DamageType> TURBOFAN = key("blender");
    /**
     * The shockwave a power-armour wearer makes on landing hard (old {@code ArmorFSB.handleFall}).
     * Upstream built this as {@code causePlayerDamage(player).setDamageBypassesArmor()}, so it is
     * attributed to the wearer and carries the {@code bypasses_armor} tag.
     */
    public static final ResourceKey<DamageType> HARD_LANDING = key("hard_landing");
    public static final ResourceKey<DamageType> TAINT = key("taint");
    /** Absolute, bypasses armor. 1.7 {@code ModDamageSource.mku}, the MKU contagion */
    public static final ResourceKey<DamageType> MKU = key("mku");
    public static final ResourceKey<DamageType> BANG = key("bang");
    /** absolute + bypasses armor (old: {@code setDamageIsAbsolute().setDamageBypassesArmor()}) */
    public static final ResourceKey<DamageType> ELECTRICITY = key("electricity");
    /** Absolute, bypasses armor: the MASER turret's emitter */
    public static final ResourceKey<DamageType> MICROWAVE = key("microwave");
    public static final ResourceKey<DamageType> LEAD = key("lead");
    public static final ResourceKey<DamageType> EUTHANIZED_SELF = key("euthanized_self");
    public static final ResourceKey<DamageType> EUTHANIZED_SELF2 = key("euthanized_self2");
    public static final ResourceKey<DamageType> OVERDOSE = key("overdose");
    /** Scalded by a hot fluid: a mist cloud above 100 °C. Carries {@code is_fire}. */
    public static final ResourceKey<DamageType> BOIL = key("boil");
    /** Frozen by a cryogenic fluid: a mist cloud below −20 °C. */
    public static final ResourceKey<DamageType> ICE = key("ice");
    /** Eaten by a corrosive fluid. Absolute, and it damages the whole suit on the way through. */
    public static final ResourceKey<DamageType> ACID = key("acid");
    /** 1.7 {@code ModDamageSource.s_flamethrower}: the chemical thrower's burning-liquid and burning-gas sprays. */
    public static final ResourceKey<DamageType> FLAMETHROWER = key("flamethrower");
    /** The corrupted broadcaster (old {@code ModDamageSource.broadcast}): absolute + bypasses armor. */
    public static final ResourceKey<DamageType> BROADCAST = key("broadcast");
    /** The vampire weapon ability: absolute, bypasses armor and the hit cooldown. */
    public static final ResourceKey<DamageType> VAMPIRE = key("vampire");
    /** The pest control box (old {@code ModDamageSource.enervation}): absolute + bypasses armor. */
    public static final ResourceKey<DamageType> ENERVATION = key("enervation");
    /** 1.12.2 {@code ModDamageSource.crucible}: the crucible's cut. Absolute, ignores armour. */
    public static final ResourceKey<DamageType> CRUCIBLE = key("crucible");
    /** 1.12.2 {@code ModDamageSource.slicer}: a plain cutter's cut. Absolute, ignores armour. */
    public static final ResourceKey<DamageType> SLICER = key("slicer");
    /** 1.12.2 {@code ModDamageSource.gluon}: the gluon gun's beam. Absolute, ignores armour, hits creative players. */
    public static final ResourceKey<DamageType> GLUON = key("gluon");

    // ntm-next entity port (gen_entity_damage_types.py)
    /** ntm-next cloud: bypasses_armor, bypasses_effects. */
    public static final ResourceKey<DamageType> CLOUD = key("cloud");
    /** ntm-next pink_cloud: bypasses_armor, bypasses_effects. */
    public static final ResourceKey<DamageType> PINK_CLOUD = key("pink_cloud");

    // ntm-next entity port (gen_entity_damage_types.py)
    /** ntm-next acid_player: no tags. */
    public static final ResourceKey<DamageType> ACID_PLAYER = key("acid_player");
    /** ntm-next boat: bypasses_armor, bypasses_effects. */
    public static final ResourceKey<DamageType> BOAT = key("boat");
    /** ntm-next boxcar: bypasses_armor, bypasses_effects. */
    public static final ResourceKey<DamageType> BOXCAR = key("boxcar");
    /** ntm-next building: bypasses_armor, bypasses_effects. */
    public static final ResourceKey<DamageType> BUILDING = key("building");
    /** ntm-next combine: bypasses_armor, is_projectile. */
    public static final ResourceKey<DamageType> COMBINE = key("combine");
    /** ntm-next electric: no tags. */
    public static final ResourceKey<DamageType> ELECTRIC = key("electric");
    /** ntm-next emplacer: is_projectile. */
    public static final ResourceKey<DamageType> EMPLACER = key("emplacer");
    /** ntm-next exhaust: bypasses_armor, bypasses_effects. */
    public static final ResourceKey<DamageType> EXHAUST = key("exhaust");
    /** ntm-next explosive: is_explosion. */
    public static final ResourceKey<DamageType> EXPLOSIVE = key("explosive");
    /** ntm-next fire: is_fire. */
    public static final ResourceKey<DamageType> FIRE = key("fire");
    /** ntm-next laser: no tags. */
    public static final ResourceKey<DamageType> LASER = key("laser");
    /** ntm-next meteorite: bypasses_armor, bypasses_effects. */
    public static final ResourceKey<DamageType> METEORITE = key("meteorite");
    /** ntm-next mud_poisoning: bypasses_armor. */
    public static final ResourceKey<DamageType> MUD_POISONING = key("mud_poisoning");
    /** ntm-next nuclear_blast: is_explosion. */
    public static final ResourceKey<DamageType> NUCLEAR_BLAST = key("nuclear_blast");
    /** ntm-next revolver_bullet: is_projectile. */
    public static final ResourceKey<DamageType> REVOLVER_BULLET = key("revolver_bullet");
    /** ntm-next subatomic: no tags. */
    public static final ResourceKey<DamageType> SUBATOMIC = key("subatomic");
    /** ntm-next tau: bypasses_armor, is_projectile. */
    public static final ResourceKey<DamageType> TAU = key("tau");
    /** 1.7 {@code ModDamageSource.euthanized}: a poison syringe used on someone else. */
    public static final ResourceKey<DamageType> EUTHANIZED = key("euthanized");
    /** 1.7 {@code ModDamageSource.tauBlast}: the tau cannon charged too long. */
    public static final ResourceKey<DamageType> TAU_BLAST = key("tau_blast");
    public static final ResourceKey<DamageType> ELECTRIFIED = key("electrified");
    public static final ResourceKey<DamageType> PLASMA = key("plasma");
    public static final ResourceKey<DamageType> SUICIDE = key("suicide");
    public static final ResourceKey<DamageType> TELEPORTER = key("teleporter");
    public static final ResourceKey<DamageType> SUBATOMIC_1 = key("subatomic_1");
    public static final ResourceKey<DamageType> SUBATOMIC_2 = key("subatomic_2");
    public static final ResourceKey<DamageType> SUBATOMIC_3 = key("subatomic_3");
    public static final ResourceKey<DamageType> SUBATOMIC_4 = key("subatomic_4");
    public static final ResourceKey<DamageType> SUBATOMIC_5 = key("subatomic_5");
    private static final List<ResourceKey<DamageType>> SUBATOMIC_VARIANTS =
            List.of(SUBATOMIC_1, SUBATOMIC_2, SUBATOMIC_3, SUBATOMIC_4, SUBATOMIC_5);

    /**
     * The damage categories a bullet can belong to, ported from 1.7's
     * {@code DamageResistanceHandler.DamageClass}. Upstream turns the enum's name into a damage-source
     * string at hit time and then sets projectile/fire/explosion flags on it; here each class is a real
     * {@code hbm:bullet_<name>} damage type, and those three flags are the vanilla {@code is_projectile}
     * / {@code is_fire} / {@code is_explosion} type tags.
     *
     * <p>The classes feed {@code DamageResistanceHandler}'s source/category precedence. Their vanilla
     * projectile/fire/explosion tags remain authoritative for ordinary armor calculations.
     */
    public enum DamageClass {
        PHYSICAL, FIRE, EXPLOSIVE, ELECTRIC, PLASMA, LASER, MICROWAVE, SUBATOMIC, OTHER;

        private final ResourceKey<DamageType> type = key("bullet_" + name().toLowerCase(Locale.ROOT));

        public ResourceKey<DamageType> type() { return type; }

        /** 1.7 {@code damageType.equals(name)}: this class's rounds, or a non-bullet type of the same name. */
        public boolean isApplicable(DamageSource source) {
            String id = source.getMsgId().toLowerCase(Locale.ROOT);
            String name = name().toLowerCase(Locale.ROOT);
            return id.equals(name) || id.equals("bullet_" + name);
        }
    }

    /**
     * The armour-bypassing counterpart used for the armour-piercing fraction of a bullet's damage.
     * A round with {@code armorPiercingPercent} of 0.4 lands 40% of its damage through this type and the
     * rest through its own class, which is what "40% of the damage ignores armour" means once there is
     * no damage-resistance layer to express it in.
     */
    public static final ResourceKey<DamageType> BULLET_PIERCING = key("bullet_piercing");

    /** 1.7 {@code ItemBoltgun}'s armour-piercing player attack; the player is both direct and causing entity. */
    public static final ResourceKey<DamageType> BOLTGUN = key("boltgun");

    /** A bullet hit: {@code direct} is the projectile, {@code attacker} whoever fired it (may be null). */
    public static DamageSource bullet(Level level, ResourceKey<DamageType> key,
            net.minecraft.world.entity.Entity direct, net.minecraft.world.entity.Entity attacker) {
        if (!BULLET_SOURCE.isEmpty()) {
            DamageSource custom = BULLET_SOURCE.invoker().create(level, key, direct, attacker);
            if (custom != null) return custom;
        }
        return source(level, key, direct, attacker);
    }

    @FunctionalInterface
    public interface BulletSourceFactory {
        /** A replacement bullet source (e.g. a {@link DamageSource} subclass carrying hit segment), or null to defer. */
        @org.jspecify.annotations.Nullable DamageSource create(Level level, ResourceKey<DamageType> key,
                @org.jspecify.annotations.Nullable Entity direct, @org.jspecify.annotations.Nullable Entity attacker);
    }

    /** Supplies the {@link DamageSource} for {@link #bullet}; first non-null answer wins, none = {@link #source}. */
    public static final Hook<BulletSourceFactory> BULLET_SOURCE = Hook.of(listeners -> (level, key, direct, attacker) -> {
        for (BulletSourceFactory listener : listeners) {
            DamageSource result = listener.create(level, key, direct, attacker);
            if (result != null) return result;
        }
        return null;
    });

    /** 1.7's sedna classes and the indirect sources whose 1.7 message differs once an attacker is known. */
    private static Map<ResourceKey<DamageType>, String> attackerMessages() {
        if (attackerMessages == null) {
            Map<ResourceKey<DamageType>, String> map = new HashMap<>();
            for (DamageClass damageClass : DamageClass.values()) {
                map.put(damageClass.type(), "death.sedna." + damageClass.name().toLowerCase(Locale.ROOT));
            }
            map.put(BULLET_PIERCING, "death.sedna.physical");
            map.put(BOIL, "death.attack.boil");
            map.put(ICE, "death.attack.ice");
            map.put(LASER, "death.attack.laser");
            attackerMessages = map;
        }
        return attackerMessages;
    }

    private static Map<ResourceKey<DamageType>, String> attackerMessages;

    private static ResourceKey<DamageType> key(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, Ids.of(Constants.MOD_ID, name));
    }

    public static DamageSource source(Level level, ResourceKey<DamageType> key) {
        return source(level, key, null, null);
    }

    /** A typed source with a direct (projectile/beam) and a causing entity, the 3-arg {@code DamageSources.source} shape. */
    public static DamageSource source(Level level, ResourceKey<DamageType> key,
                                      net.minecraft.world.entity.@org.jspecify.annotations.Nullable Entity direct,
                                      net.minecraft.world.entity.@org.jspecify.annotations.Nullable Entity causing) {
        Holder<DamageType> type = level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(key);
        String message = attackerMessages().get(key);
        return message == null ? new DamageSource(type, direct, causing)
                : new AttackerDamageSource(type, direct, causing, message, key == LASER);
    }

    /** The hard-landing shockwave, credited to the wearer whose suit made it. */
    public static DamageSource hardLanding(Level level, net.minecraft.world.entity.Entity wearer) {
        return new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE)
                .getOrThrow(HARD_LANDING), null, wearer);
    }

    public static DamageSource radiation(Level level) { return source(level, RADIATION); }
    public static DamageSource digamma(Level level) { return source(level, DIGAMMA); }
    public static DamageSource monoxide(Level level) { return source(level, MONOXIDE); }
    public static DamageSource asbestos(Level level) { return source(level, ASBESTOS); }
    public static DamageSource blacklung(Level level) { return source(level, BLACKLUNG); }
    public static DamageSource lunar(Level level) { return source(level, LUNAR); }
    public static DamageSource blackhole(Level level) { return source(level, BLACKHOLE); }
    public static DamageSource ams(Level level) { return source(level, AMS); }
    public static DamageSource exhaust(Level level) { return source(level, EXHAUST); }
    public static DamageSource amsCore(Level level) { return source(level, AMS_CORE); }
    public static DamageSource rubble(Level level) { return source(level, RUBBLE); }
    public static DamageSource turbofan(Level level) { return source(level, TURBOFAN); }
    public static DamageSource taint(Level level) { return source(level, TAINT); }
    public static DamageSource mku(Level level) { return source(level, MKU); }
    public static DamageSource bang(Level level) { return source(level, BANG); }
    public static DamageSource shrapnel(Level level) { return source(level, SHRAPNEL); }
    public static DamageSource electricity(Level level) { return source(level, ELECTRICITY); }
    public static DamageSource microwave(Level level) { return source(level, MICROWAVE); }
    public static DamageSource lead(Level level) { return source(level, LEAD); }
    public static DamageSource euthanizedSelf(Level level) { return source(level, EUTHANIZED_SELF); }
    public static DamageSource euthanizedSelf2(Level level) { return source(level, EUTHANIZED_SELF2); }
    public static DamageSource overdose(Level level) { return source(level, OVERDOSE); }
    public static DamageSource tauBlast(Level level) { return source(level, TAU_BLAST); }

    /** 1.7 {@code euthanized(ent, hit)}: the attacker is both direct and causing entity. */
    public static DamageSource euthanized(Level level, Entity attacker) {
        return source(level, EUTHANIZED, attacker, attacker);
    }

    /** 1.7 {@code causeSubatomicDamage}: one of five death messages, picked at random. */
    public static DamageSource subatomic(Level level, Entity direct, Entity causing) {
        return source(level, SUBATOMIC_VARIANTS.get(level.getRandom().nextInt(SUBATOMIC_VARIANTS.size())), direct, causing);
    }
}
