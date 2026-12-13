package com.hbm.api.fluidmk2;

import org.jspecify.annotations.Nullable;
import com.hbm.api.tile.ILoadedTile;
import com.hbm.inventory.fluid.tank.FluidTankNTM;

/** Base for any tile that participates in a fluid network (provider, receiver, or both). */
public interface IFluidUserMK2 extends IFluidConnectorMK2, ILoadedTile {

    int HIGHEST_VALID_PRESSURE = 5;
    int[] DEFAULT_PRESSURE_RANGE = new int[]{0, 0};

    FluidTankNTM[] getAllTanks();

    /**
     * The object whose tanks this user's native faces stage under, shared by every user fronting the same tanks
     * (several ports of one machine, each its own user); null stages under its port owner.
     */
    default @Nullable Object fluidStagingOwner() {
        return null;
    }
}
