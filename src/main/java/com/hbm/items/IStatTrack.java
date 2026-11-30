package com.hbm.items;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** A weapon that counts the kills made while it is held. */
public interface IStatTrack {

    void tickUp(ItemStack stack, LivingEntity target);
}
