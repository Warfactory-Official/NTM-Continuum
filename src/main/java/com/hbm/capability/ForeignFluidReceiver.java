package com.hbm.capability;

import com.hbm.api.fluidmk2.IFluidReceiverMK2;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import dev.golem.core.fluid.FluidCompat;
import dev.golem.core.fluid.FluidView;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/**
 * Another mod's tank on an HBM duct net, at pressure 0. port: 1.7 ducts reach only HBM machines; this is the fluid twin
 * of cables serving FE/NeoForge/Team Reborn machines. A handler that never gives is a machine's input, an ordinary
 * receiver; one that gives is a store, which acts as an HBM tank in buffer mode ({@code ForeignStores}), since the
 * capability does not tell which way its owner set it to work.
 */
public final class ForeignFluidReceiver implements IFluidReceiverMK2 {

    /** Asked of a foreign handler as "how much would you take", the same cap HBM receivers default to. */
    private static final long PROBE = 1_000_000_000L;
    private static final FluidTankNTM[] NO_TANKS = new FluidTankNTM[0];

    private FluidView view;
    private @Nullable Block block;
    /** Seen giving; kept over rounds, as an emptied tank looks like a machine's input. */
    private boolean store;
    private long held;
    private long room;
    /** Fluid drawn for a receiver that then refused it, where the tank did not take it back. Offered again next round. */
    private long kept;
    private FluidType keptType = Fluids.NONE;

    private ForeignFluidReceiver(FluidView view) {
        this.view = view;
    }

    /** The foreign handler at {@code pos} on its {@code side}; null on HBM's and its addons' blocks, which the net reaches natively. */
    public static @Nullable FluidView viewAt(Level level, BlockPos pos, Direction side) {
        if (ForeignFluids.isMachine(level, pos)) return null;
        return FluidCompat.find(level, pos, side);
    }

    /** Whether a duct should draw an arm to {@code pos}: outside a full level (worldgen, a chunk render cache) no. */
    public static boolean exposes(BlockGetter level, BlockPos pos, Direction side) {
        return level instanceof Level full && viewAt(full, pos, side) != null;
    }

    public static ForeignFluidReceiver of(FluidView view) {
        return new ForeignFluidReceiver(view);
    }

    /** Points this at the handler {@code block} answers with now, many mods making one per query. */
    public void look(Block block, FluidView view) {
        if (this.block != block) store = false;
        this.block = block;
        this.view = view;
    }

    /** Reads what the handler would give and take of {@code type} this round; true for a store. */
    public boolean refresh(FluidType type) {
        held = view.extract(Fluids.toOtherMods(type), PROBE, true) + kept(type);
        room = getDemand(type, 0);
        if (held > 0L) store = true;
        return store;
    }

    public long held() { return held; }

    public long room() { return room; }

    private long kept(FluidType type) {
        return type == keptType ? kept : 0L;
    }

    /** Takes up to {@code amount} out; returns what came. */
    public long draw(FluidType type, long amount) {
        long again = Math.min(kept(type), amount);
        kept -= again;
        return again + view.extract(Fluids.toOtherMods(type), amount - again, false);
    }

    /** Returns fluid {@link #draw} took. A handler that only gives refuses it, so it waits here. */
    public void giveBack(FluidType type, long amount) {
        long refused = transferFluid(type, 0, amount);
        if (refused <= 0L) return;
        kept = kept(type) + refused;
        keptType = type;
    }

    @Override
    public long transferFluid(FluidType type, int pressure, long amount) {
        if (pressure != 0 || amount <= 0L) return amount;
        return amount - view.insert(Fluids.toOtherMods(type), amount, false);
    }

    @Override
    public long getDemand(FluidType type, int pressure) {
        return pressure == 0 ? view.insert(Fluids.toOtherMods(type), PROBE, true) : 0L;
    }

    @Override
    public FluidTankNTM[] getAllTanks() {
        return NO_TANKS;
    }

    @Override
    public boolean isLoaded() {
        return true;
    }
}
