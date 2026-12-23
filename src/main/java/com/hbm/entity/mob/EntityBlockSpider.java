package com.hbm.entity.mob;

import dev.golem.core.data.SynchedData;
import dev.golem.core.data.CompatMonster;
import dev.golem.core.world.Compat;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1.7 registry id "entity_taintcrawler": a hostile block that walks.
 */
public class EntityBlockSpider extends CompatMonster {

    protected static final EntityDataAccessor<Integer> DISGUISE = SynchedEntityData.defineId(EntityBlockSpider.class,
            EntityDataSerializers.INT);

    public EntityBlockSpider(EntityType<? extends EntityBlockSpider> type, Level level) {
        super(type, level);
        Compat.avoidWater(this);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                      .add(Attributes.MAX_HEALTH, 10.0D)
                      .add(Attributes.MOVEMENT_SPEED, 1.0D);
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return EntityDimensions.fixed(0.95F, 1.25F);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new RandomStrollGoal(this, 0.5D));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, 0, true, false, null));
    }

    @Override
    protected void defineData(SynchedData builder) {
        super.defineData(builder);
        builder.define(DISGUISE, Block.getId(Blocks.STONE.defaultBlockState()));
    }

    public BlockState getDisguise() {
        return Block.stateById(entityData.get(DISGUISE));
    }

    /** 1.7 split this across dataWatcher 12 (block id) and 13 (meta); 26.1 packs both into a state id. */
    public void makeBlock(BlockState state) {
        entityData.set(DISGUISE, Block.getId(state));

        double health = Math.max(1D, state.getBlock().getExplosionResistance());
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        setHealth(getMaxHealth());
    }
}
