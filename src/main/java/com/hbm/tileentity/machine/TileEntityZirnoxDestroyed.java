package com.hbm.tileentity.machine;

import dev.golem.core.world.Compat;
import dev.golem.core.data.CompatBlockEntity;
import com.hbm.particle.helper.HbmEffectNT;
import com.hbm.tileentity.ModBlockEntities;
import com.hbm.util.ContaminationUtil;
import com.hbm.util.TickPhase;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import dev.golem.core.data.DataIn;
import dev.golem.core.data.DataOut;
import net.minecraft.world.phys.AABB;

/** Persistent accident aftermath: an initially burning, highly radioactive reactor wreck. */
public class TileEntityZirnoxDestroyed extends CompatBlockEntity {

    protected static final double RADIATION_RANGE = 100.0D;
    protected static final float BURNING_RADIATION = 500_000.0F;
    protected static final float COOL_RADIATION = 75_000.0F;

    protected boolean onFire = true;

    public TileEntityZirnoxDestroyed(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ZIRNOX_DESTROYED.get(), pos, state);
    }

    public boolean isOnFire() {
        return onFire;
    }

    public void extinguish() {
        if (!onFire) return;
        onFire = false;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, TileEntityZirnoxDestroyed wreck) {
        float radiation = wreck.onFire ? BURNING_RADIATION : COOL_RADIATION;
        ContaminationUtil.radiate(level, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                RADIATION_RANGE, radiation, 0.0F, 0.0F, 0.0F, 0.0D);

        if (wreck.onFire) {
            for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class,
                    new AABB(pos).inflate(5.0D))) {
                if (living.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) < 25.0D) {
                    Compat.hurt(living, (ServerLevel) level, level.damageSources().onFire(), 2.0F);
                }
            }
            if (TickPhase.every(level, pos, 50L)) {
                CompoundTag data = new CompoundTag();
                data.putInt("maxAge", 90);
                HbmEffectNT.RBMKFlame.send(level, pos.getX() + 0.25D + level.getRandom().nextDouble() * 0.5D, pos.getY() + 1.75D,
                        pos.getZ() + 0.25D + level.getRandom().nextDouble() * 0.5D, data, 75D);
                level.playSound(null, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                        SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 1.0F + level.getRandom().nextFloat(),
                        0.3F + level.getRandom().nextFloat() * 0.7F);
            }
        }

        if (wreck.onFire && level.getRandom().nextInt(5_000) == 0) {
            wreck.extinguish();
        }
    }

    @Override
    protected void saveData(DataOut output) {
        super.saveData(output);
        output.putBoolean("onFire", onFire);
    }

    @Override
    protected void loadData(DataIn input) {
        super.loadData(input);
        onFire = input.getBooleanOr("onFire", true);
    }
}
