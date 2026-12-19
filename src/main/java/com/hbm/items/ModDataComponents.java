package com.hbm.items;

import com.hbm.Constants;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import dev.golem.core.data.GolemComponent;
import dev.golem.core.world.HeldItems;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

/** Typed item components used by nuclear bomb cells, detonators, and radiation hazards. */
public final class ModDataComponents {

    private ModDataComponents() {}

    public static final GolemComponent<FluidType> FLUID =
            GolemComponent.of(Constants.MOD_ID, "fluid", () -> Fluids.EXACT_CODEC);
    public static final GolemComponent<Integer> FLUID_AMOUNT = GolemComponent.integer(Constants.MOD_ID, "fluid_amount");
    public static final GolemComponent<Float> HAZARD_RADIATION = GolemComponent.floatValue(Constants.MOD_ID, "hazard_radiation");
    public static final GolemComponent<Float> NEUTRON_ACTIVATION = GolemComponent.floatValue(Constants.MOD_ID, "neutron_activation");
    public static final GolemComponent<BlockPos> DETONATOR_TARGET =
            GolemComponent.of(Constants.MOD_ID, "detonator_target", BlockPos.CODEC);

    public static FluidType fluid(ItemStack stack) { return FLUID.getOr(stack, Fluids.NONE); }
    public static void fluid(ItemStack stack, FluidType value) { FLUID.set(stack, value); }
    public static void removeFluid(ItemStack stack) { FLUID.remove(stack); }
    public static int fluidAmount(ItemStack stack) { return FLUID_AMOUNT.getOr(stack, 0); }
    public static void fluidAmount(ItemStack stack, int value) { FLUID_AMOUNT.set(stack, value); }
    public static void removeFluidAmount(ItemStack stack) { FLUID_AMOUNT.remove(stack); }
    public static Float hazardRadiation(ItemStack stack) { return HAZARD_RADIATION.get(stack).orElse(null); }

    public static void init() {
        HeldItems.ignoreComponent(NEUTRON_ACTIVATION);
    }
}
