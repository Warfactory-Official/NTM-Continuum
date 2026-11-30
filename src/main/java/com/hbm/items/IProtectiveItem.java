package com.hbm.items;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** A held item that adds {@code [threshold, resistance]} to its holder's damage resistance. */
public interface IProtectiveItem {

    float[] getCurrentDTDR(ItemStack stack, LivingEntity entity, DamageSource damage, float amount, float pierceDT, float pierce);
}
