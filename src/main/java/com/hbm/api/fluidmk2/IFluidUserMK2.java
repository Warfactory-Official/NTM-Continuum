package com.hbm.api.fluidmk2;

import com.hbm.api.tile.ILoadedTile;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import org.jspecify.annotations.Nullable;

/** Base for any tile that participates in a fluid network (provider, receiver, or both). */
public interface IFluidUserMK2 extends IFluidConnectorMK2, ILoadedTile {

    int HIGHEST_VALID_PRESSURE = 5;
    int[] DEFAULT_PRESSURE_RANGE = new int[]{0, 0};

    FluidTankNTM[] getAllTanks();

    /** What this user's faces stage under, shared by every port fronting the same tanks; null uses its port owner. */
    default @Nullable Object fluidStagingOwner() {
        return null;
    }
}
