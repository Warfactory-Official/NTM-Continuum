package com.hbm.entity;

import com.hbm.Constants;
import com.hbm.entity.effect.EntityCloudFleija;
import com.hbm.entity.effect.EntityCloudFleijaRainbow;
import com.hbm.entity.effect.EntityCloudSolinium;
import com.hbm.entity.logic.EntityBalefire;
import com.hbm.entity.logic.EntityNukeExplosionMK3;
import com.hbm.entity.projectile.EntityFallingNuke;
import com.hbm.registration.Reg;
import dev.golem.core.registry.DeferredRegister;
import dev.golem.core.registry.Entities;
import dev.golem.core.registry.RegistryObject;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModNtmEntities {

    private ModNtmEntities() {}

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.createEntityTypes(Constants.MOD_ID);
    private static final Reg REG = Reg.of(ENTITY_TYPES);

    public static final RegistryObject<EntityType<EntityNukeExplosionMK3>> NUKE_EXPLOSION_MK3 =
            REG.entity("nuke_mk3", key -> Entities.build(
                    Entities.noLoot(EntityType.Builder.<EntityNukeExplosionMK3>of(EntityNukeExplosionMK3::new, MobCategory.MISC))
                            .fireImmune().sized(1.0F, 1.0F).clientTrackingRange(0).updateInterval(Integer.MAX_VALUE), key));

    public static final RegistryObject<EntityType<EntityCloudFleija>> CLOUD_FLEIJA =
            REG.entity("cloud_fleija", key -> Entities.build(
                    Entities.noLoot(EntityType.Builder.<EntityCloudFleija>of(EntityCloudFleija::new, MobCategory.MISC))
                            .fireImmune().sized(20.0F, 40.0F).clientTrackingRange(32).updateInterval(1), key));

    public static final RegistryObject<EntityType<EntityCloudSolinium>> CLOUD_SOLINIUM =
            REG.entity("cloud_solinium", key -> Entities.build(
                    Entities.noLoot(EntityType.Builder.<EntityCloudSolinium>of(EntityCloudSolinium::new, MobCategory.MISC))
                            .fireImmune().sized(20.0F, 40.0F).clientTrackingRange(63).updateInterval(1), key));

    public static final RegistryObject<EntityType<EntityCloudFleijaRainbow>> CLOUD_RAINBOW =
            REG.entity("cloud_rainbow", key -> Entities.build(
                    Entities.noLoot(EntityType.Builder.<EntityCloudFleijaRainbow>of(EntityCloudFleijaRainbow::new, MobCategory.MISC))
                            .fireImmune().sized(20.0F, 40.0F).clientTrackingRange(63).updateInterval(1), key));

    public static final RegistryObject<EntityType<EntityBalefire>> BALEFIRE =
            REG.entity("entity_balefire", key -> Entities.build(
                    Entities.noLoot(EntityType.Builder.<EntityBalefire>of(EntityBalefire::new, MobCategory.MISC))
                            .sized(0.6F, 1.8F).clientTrackingRange(63).updateInterval(1), key));

    public static final RegistryObject<EntityType<EntityFallingNuke>> FALLING_BOMB =
            REG.entity("entity_falling_bomb", key -> Entities.build(
                    Entities.noLoot(EntityType.Builder.<EntityFallingNuke>of(EntityFallingNuke::new, MobCategory.MISC))
                            .sized(0.98F, 0.98F).clientTrackingRange(63).updateInterval(1), key));

    public static void init() {}
}
