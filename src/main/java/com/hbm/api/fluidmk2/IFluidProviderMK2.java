package com.hbm.api.fluidmk2;

import com.hbm.inventory.fluid.FluidType;
import org.jetbrains.annotations.Contract;

/** A tile that supplies fluid into a network. */
public interface IFluidProviderMK2 extends IFluidUserMK2 {

    @Contract(mutates = "this")
    void useUpFluid(FluidType type, int pressure, long amount);

    default long getProviderSpeed(FluidType type, int pressure) { return 1_000_000_000; }

    @Contract(pure = true)
    long getFluidAvailable(FluidType type, int pressure);

    default int[] getProvidingPressureRange(FluidType type) { return DEFAULT_PRESSURE_RANGE; }

    /**
     * Port-only, for addons: whether fluid held at one pressure may also feed receivers at every lower pressure. The
     * network then re-reads {@link #getFluidAvailable} before each pressure round, so one stock is never served twice.
     */
    default boolean providesToLowerPressure(FluidType type) { return false; }
}
