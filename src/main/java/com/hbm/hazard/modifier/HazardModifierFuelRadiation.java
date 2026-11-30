package com.hbm.hazard.modifier;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Interpolates a fuel item's radiation from fresh to depleted by its damage bar, as in 1.7 ({@code hbm:fuel_radiation}). */
public record HazardModifierFuelRadiation(double target) implements IHazardModifier {

    @Override
    public double modify(ItemStack stack, LivingEntity entity, double level) {
        double used = stack.isDamageableItem() ? (double) stack.getDamageValue() / stack.getMaxDamage() : 0D;
        double depletion = Math.pow(used, 0.4D);
        return level + (target - level) * depletion;
    }
}
