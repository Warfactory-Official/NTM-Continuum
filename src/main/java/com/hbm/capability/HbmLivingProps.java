package com.hbm.capability;

import com.hbm.util.ContaminationUtil;
import com.hbm.advancement.HbmCriteria;
import com.hbm.config.ServerConfig;
import com.hbm.packet.PlayerInformPayload;
import com.hbm.particle.helper.LivingEffects;
import dev.golem.core.Ids;
import dev.golem.core.data.EntityData;
import dev.golem.core.hook.Hook;
import dev.golem.core.net.GolemNetwork;
import dev.golem.core.world.Compat;
import java.util.List;
import java.util.Objects;
import net.minecraft.ChatFormatting;

import com.hbm.Constants;
import com.hbm.config.RadiationConfig;
import com.hbm.entity.EntityHbmProps;
import com.hbm.entity.EntityHbmProps.ContaminationEffect;
import com.hbm.lib.ModDamageSources;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

/**
 * Static facade over each living entity's {@link EntityHbmProps}, ported ~1:1 from 1.12.2's
 * {@code HbmLivingProps}. All gameplay code goes through here: the setters carry the old clamps and
 * side effects (digamma max-health modifier + death, asbestos/blacklung kill at max).
 */
public class HbmLivingProps {

    /** Identifier-keyed replacement for the old digamma AttributeModifier UUID. */
    public static final Identifier DIGAMMA_ID = Ids.of(Constants.MOD_ID, "digamma");
    public static final int maxAsbestos = 60 * 60 * 20;
    public static final int maxBlacklung = EntityHbmProps.MAX_BLACKLUNG;

    /**
     * Every living entity's HBM state, in the loader's own per-entity storage (NeoForge/Fabric data attachment,
     * Forge capability) through Golem Core, saved as {@code hbm:living_props}. An entity saved in the earlier
     * {@code HbmLivingProps} child-tag format is read once on load. Not copied on respawn:
     * {@code HbmPlayerProps.init} copies the player half, as 1.7's {@code onPlayerClone} did.
     */
    public static final EntityData<EntityHbmProps> DATA = EntityData.of(Constants.MOD_ID, "living_props",
            LivingEntity.class, EntityHbmProps::new, EntityHbmProps::save, EntityHbmProps::load)
            .migrateFrom("HbmLivingProps");

    /** Declares {@link #DATA}; must run before the loader flushes registrations (NeoForge registers it). */
    public static void init() {}

    public static EntityHbmProps getData(LivingEntity entity) {
        return DATA.get(entity);
    }

    private static volatile LivingDoseStore doseStore = LivingDoseStore.HBM;

    /** Replaces where rads, radEnv, radBuf, digamma, asbestos, blacklung and contamination live. */
    public static void installDoseStore(LivingDoseStore store) {
        if (doseStore != LivingDoseStore.HBM) throw new IllegalStateException("A dose store is already installed");
        doseStore = Objects.requireNonNull(store);
    }

    /// RADIATION ///
    public static double getRadiation(LivingEntity entity) {
        if (!RadiationConfig.enableContamination) return 0;
        return doseStore.rads(entity);
    }

    public static void setRadiation(LivingEntity entity, double rad) {
        if (RadiationConfig.enableContamination) doseStore.setRads(entity, rad);
    }

    public static void incrementRadiation(LivingEntity entity, double rad) {
        if (!RadiationConfig.enableContamination) return;
        double radiation = getRadiation(entity) + rad;

        // 1.7 HbmLivingProps.incrementRadiation caps at 2500 (the 25,000,000 here came from the 1.12.2 fork).
        if (radiation > 2500)
            radiation = 2500;
        if (radiation < 0)
            radiation = 0;

        setRadiation(entity, radiation);
    }

    // Neutron Radiation
    public static double getNeutron(LivingEntity entity) {
        var system = ContaminationUtil.neutronSystem();
        if (system != null && !system.enabled()) return 0D;
        return getData(entity).getNeutrons();
    }

    public static void setNeutron(LivingEntity entity, double rad) {
        var system = ContaminationUtil.neutronSystem();
        if (system != null && !system.enabled()) return;
        getData(entity).setNeutrons(rad);
    }

    /// RAD ENV ///
    public static double getRadEnv(LivingEntity entity) {
        return doseStore.radEnv(entity);
    }

    public static void setRadEnv(LivingEntity entity, double rad) {
        doseStore.setRadEnv(entity, rad);
    }

    /// RAD BUF ///
    public static double getRadBuf(LivingEntity entity) {
        return doseStore.radBuf(entity);
    }

    public static void setRadBuf(LivingEntity entity, double rad) {
        doseStore.setRadBuf(entity, rad);
    }

    /// DIGAMMA ///
    public static double getDigamma(LivingEntity entity) {
        return doseStore.digamma(entity);
    }

    public static void setDigamma(LivingEntity entity, double digamma) {

        doseStore.setDigamma(entity, digamma);

        // max health *= 0.5^digamma (the modifier value is the delta, ADD_MULTIPLIED_TOTAL)
        double healthMod = Math.pow(0.5, digamma) - 1D;

        AttributeInstance attribute = entity.getAttribute(Attributes.MAX_HEALTH);
        if (attribute != null) {
            dev.golem.core.world.Attributes.replacePermanent(attribute, DIGAMMA_ID.toString(), healthMod);
        }

        if (entity.getHealth() > entity.getMaxHealth()) {
            entity.setHealth(entity.getMaxHealth());
        }

        if ((entity.getMaxHealth() <= 0 || digamma >= 10.0D) && entity.isAlive()
                && entity.level() instanceof ServerLevel serverLevel) {
            DamageSource source = ModDamageSources.digamma(serverLevel);
            entity.setAbsorptionAmount(0);
            Compat.hurt(entity, serverLevel, source, 5000000F);
            if (entity.isAlive()) {
                entity.setHealth(0);
                entity.die(source);
            }
            // 1.7 setDigamma: a 50-particle soul-sand sweat burst on the digamma death, sent 50 blocks
            LivingEffects.sweat(entity, 50, Blocks.SOUL_SAND, 50D);
        }
        // 1.7 setDigamma: digammaSee above 0, digammaFeel from 2, digammaKnow from 10
        if (entity instanceof ServerPlayer player) {
            double di = getDigamma(entity);
            if (di > 0D) HbmCriteria.DIGAMMA.fire(player, "see", ItemStack.EMPTY, di);
            if (di >= 2D) HbmCriteria.DIGAMMA.fire(player, "feel", ItemStack.EMPTY, di);
            if (di >= 10D) HbmCriteria.DIGAMMA.fire(player, "know", ItemStack.EMPTY, di);
        }
    }

    public static void incrementDigamma(LivingEntity entity, double digamma) {
        double dRad = getDigamma(entity) + digamma;

        if (dRad > 10)
            dRad = 10;
        if (dRad < 0)
            dRad = 0;

        setDigamma(entity, dRad);
    }

    /// ASBESTOS ///
    public static int getAsbestos(LivingEntity entity) {
        if (RadiationConfig.disableAsbestos) return 0;
        return doseStore.asbestos(entity);
    }

    public static void setAsbestos(LivingEntity entity, int asbestos) {
        if (RadiationConfig.disableAsbestos) return;
        doseStore.setAsbestos(entity, asbestos);

        if (asbestos >= EntityHbmProps.MAX_ASBESTOS && entity.level() instanceof ServerLevel serverLevel) {
            doseStore.setAsbestos(entity, 0);
            Compat.hurt(entity, serverLevel, ModDamageSources.asbestos(serverLevel), 1000);
        }
    }

    public static void incrementAsbestos(LivingEntity entity, int asbestos) {
        if (RadiationConfig.disableAsbestos) return;
        setAsbestos(entity, getAsbestos(entity) + asbestos);
        informGasHazard(entity, "info.asbestos");
    }

    /** 1.7 {@code ServerProxy.ID_GAS_HAZARD}. */
    public static final int ID_GAS_HAZARD = 12;

    /** The red three-second lung warning 1.7 sends on every asbestos or coal dust increment. */
    private static void informGasHazard(LivingEntity entity, String key) {
        if (entity instanceof ServerPlayer player)
            GolemNetwork.sendToPlayer(player, PlayerInformPayload.CODEC, PlayerInformPayload.of(ID_GAS_HAZARD, 3000,
                    ChatFormatting.RED, new PlayerInformPayload.Translated(key)));
    }

    public enum Burn { FIRE, PHOSPHORUS, BALEFIRE, BLACK }

    /** Where burn counters live. */
    public interface FireStore {
        int get(LivingEntity entity, Burn burn);

        void set(LivingEntity entity, Burn burn, int ticks);
    }

    private static final FireStore PROPS_FIRE = new FireStore() {
        @Override
        public int get(LivingEntity entity, Burn burn) {
            EntityHbmProps props = getData(entity);
            return switch (burn) {
                case FIRE -> props.getFire();
                case PHOSPHORUS -> props.getPhosphorus();
                case BALEFIRE -> props.getBalefire();
                case BLACK -> props.getBlackFire();
            };
        }

        @Override
        public void set(LivingEntity entity, Burn burn, int ticks) {
            EntityHbmProps props = getData(entity);
            switch (burn) {
                case FIRE -> props.setFire(ticks);
                case PHOSPHORUS -> props.setPhosphorus(ticks);
                case BALEFIRE -> props.setBalefire(ticks);
                case BLACK -> props.setBlackFire(ticks);
            }
        }
    };

    /** First listener replaces the {@link EntityHbmProps} counters ({@code EntityEffectHandler} then burns nothing). */
    public static final Hook<FireStore> FIRE_STORE = Hook.of(listeners -> listeners.isEmpty() ? PROPS_FIRE
            : listeners.get(0));

    private static int burn(LivingEntity entity, Burn burn) {
        return FIRE_STORE.invoker().get(entity, burn);
    }

    /** Raises the burn to {@code ticks} without ever shortening one already running. */
    private static void burnAtLeast(LivingEntity entity, Burn burn, int ticks) {
        if (burn(entity, burn) < ticks) FIRE_STORE.invoker().set(entity, burn, ticks);
    }

    public static int getFire(LivingEntity entity) {
        return burn(entity, Burn.FIRE);
    }

    public static void setFireAtLeast(LivingEntity entity, int ticks) {
        burnAtLeast(entity, Burn.FIRE, ticks);
    }

    public static int getPhosphorus(LivingEntity entity) {
        return burn(entity, Burn.PHOSPHORUS);
    }

    public static void setPhosphorusAtLeast(LivingEntity entity, int ticks) {
        burnAtLeast(entity, Burn.PHOSPHORUS, ticks);
    }

    public static int getBalefire(LivingEntity entity) {
        return burn(entity, Burn.BALEFIRE);
    }

    public static void setBalefireAtLeast(LivingEntity entity, int ticks) {
        burnAtLeast(entity, Burn.BALEFIRE, ticks);
    }

    public static int getBlackFire(LivingEntity entity) {
        return burn(entity, Burn.BLACK);
    }

    /**
     * 1.7 {@code EntityFireLingering} TYPE_BLACK: a fresh burn starts at 200 ticks, an existing one of at least 200
     * is extended by 5 (bullets of the 358.00 BL add 200 directly through {@link #addBlackFire}).
     */
    public static void igniteBlackFire(LivingEntity entity) {
        int black = burn(entity, Burn.BLACK);
        FIRE_STORE.invoker().set(entity, Burn.BLACK, black < 200 ? 200 : black + 5);
    }

    /** 1.7 {@code XFactory35800}: {@code blackFire += ticks}. */
    public static void addBlackFire(LivingEntity entity, int ticks) {
        FIRE_STORE.invoker().set(entity, Burn.BLACK, burn(entity, Burn.BLACK) + ticks);
    }

    public static void addCont(LivingEntity entity, ContaminationEffect cont) {
        doseStore.contamination(entity).add(cont);
    }

    /// BLACK LUNG DISEASE ///
    public static int getBlackLung(LivingEntity entity) {
        if (RadiationConfig.disableCoal) return 0;
        return doseStore.blackLung(entity);
    }

    public static void setBlackLung(LivingEntity entity, int blacklung) {
        if (RadiationConfig.disableCoal) return;
        doseStore.setBlackLung(entity, blacklung);

        if (blacklung >= EntityHbmProps.MAX_BLACKLUNG && entity.level() instanceof ServerLevel serverLevel) {
            doseStore.setBlackLung(entity, 0);
            Compat.hurt(entity, serverLevel, ModDamageSources.blacklung(serverLevel), 1000);
        }
    }

    public static void incrementBlackLung(LivingEntity entity, int blacklung) {
        if (RadiationConfig.disableCoal) return;
        setBlackLung(entity, getBlackLung(entity) + blacklung);
        informGasHazard(entity, "info.coaldust");
    }

    /// CONTAGION ///
    public static int getContagion(LivingEntity entity) {
        if (!ServerConfig.ENABLE_MKU.get()) return 0; // 1.7: no MKU, no infection
        return getData(entity).getContagion();
    }

    public static void setContagion(LivingEntity entity, int contagion) {
        getData(entity).setContagion(contagion);
    }

    public static List<ContaminationEffect> getCont(LivingEntity e) {
        return doseStore.contamination(e);
    }

    /// OIL ///
    public static int getOil(LivingEntity entity) {
        return getData(entity).getOil();
    }

    public static void setOil(LivingEntity entity, int oil) {
        getData(entity).setOil(oil);
    }

    /// ANTHRAX ///
    /** At least 300 ticks without regeneration, clamped from the current health. */
    public static void applyAnthrax(LivingEntity entity) {
        EntityHbmProps data = getData(entity);
        if (data.anthraxTimer < 300) data.anthraxTimer = 300;
        data.anthraxLastHealth = entity.getHealth();
    }

    public static void decrementAnthrax(LivingEntity entity) {
        EntityHbmProps data = getData(entity);
        if (data.anthraxTimer > 0) data.anthraxTimer--;
    }

    public static boolean hasAnthrax(LivingEntity entity) {
        return getData(entity).anthraxTimer > 0;
    }

    public static float getAnthraxLastHealth(LivingEntity entity) {
        return getData(entity).anthraxLastHealth;
    }

    public static void setAnthraxLastHealth(LivingEntity entity, float health) {
        getData(entity).anthraxLastHealth = health;
    }

    public static boolean getEnableBackpack(LivingEntity entity) {
        return getData(entity).getEnableBackpack();
    }

    public static void setEnableBackpack(LivingEntity entity, boolean enabled) {
        getData(entity).setEnableBackpack(enabled);
    }

    public static boolean getEnableHUD(LivingEntity entity) {
        return getData(entity).getEnableHUD();
    }

    public static void setEnableHUD(LivingEntity entity, boolean enabled) {
        getData(entity).setEnableHUD(enabled);
    }
}
