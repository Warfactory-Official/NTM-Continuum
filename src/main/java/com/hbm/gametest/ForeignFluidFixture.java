package com.hbm.gametest;

import com.hbm.capability.ForeignFluids;
import dev.golem.core.fluid.FluidExposure;
import dev.golem.core.fluid.FluidMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Jukeboxes that a test turns into another mod's fluid tank, on each loader's own fluid lookup. A vanilla block, because
 * HBM's nets never treat an HBM block as foreign.
 */
public final class ForeignFluidFixture {

    private static final Map<GlobalPos, Supplier<FluidMachine>> TANKS = new ConcurrentHashMap<>();

    private ForeignFluidFixture() {}

    public static void init() {
        FluidExposure.exposeBlocks((level, pos, side) -> {
            Supplier<FluidMachine> tank = TANKS.get(at(level, pos));
            return side == null || tank == null ? null : tank.get();
        }, block -> block == Blocks.JUKEBOX);
    }

    /** Places a tank holding {@code amount} mB of water that other mods may fill, drain, or both. */
    static Tank place(ServerLevel level, BlockPos pos, long capacity, long amount, boolean takes, boolean gives) {
        Tank tank = new Tank(takes, gives);
        tank.capacity = capacity;
        tank.amount = amount;
        place(level, pos, () -> tank);
        return tank;
    }

    /** Places a tunnel: a block whose handler is that of the HBM machine at {@code target}, on its {@code face}. */
    static void tunnel(ServerLevel level, BlockPos pos, BlockPos target, Direction face) {
        place(level, pos, () -> ForeignFluids.machineAt(level, target, face));
    }

    private static void place(ServerLevel level, BlockPos pos, Supplier<FluidMachine> tank) {
        TANKS.put(at(level, pos), tank);
        level.setBlock(pos, Blocks.JUKEBOX.defaultBlockState(), 3);
    }

    private static GlobalPos at(ServerLevel level, BlockPos pos) {
        return GlobalPos.of(level.dimension(), pos.immutable());
    }

    static final class Tank implements FluidMachine {

        private final boolean takes, gives;
        long capacity;
        long amount;
        /** Committed moves in and out. */
        int moves;
        private Fluid fluid = Fluids.WATER;

        private Tank(boolean takes, boolean gives) {
            this.takes = takes;
            this.gives = gives;
        }

        @Override public Object owner() { return this; }
        @Override public boolean valid() { return true; }
        @Override public int tanks() { return 1; }
        @Override public Fluid fluid(int tank) { return amount > 0L ? fluid : Fluids.EMPTY; }
        @Override public long amount(int tank) { return amount; }
        @Override public long capacity(int tank) { return capacity; }
        @Override public boolean accepts(int tank, Fluid in) { return takes && (amount == 0L || in == fluid); }
        @Override public boolean provides(int tank, Fluid out) { return gives && amount > 0L && out == fluid; }
        @Override public long demand(Fluid in) { return accepts(0, in) ? capacity - amount : 0L; }
        @Override public long available(Fluid out) { return provides(0, out) ? amount : 0L; }

        @Override
        public long receive(Fluid in, long mb) {
            long taken = Math.min(mb, demand(in));
            if (taken <= 0L) return 0L;
            fluid = in;
            amount += taken;
            moves++;
            return taken;
        }

        @Override
        public long give(Fluid out, long mb) {
            long given = Math.min(mb, available(out));
            if (given <= 0L) return 0L;
            amount -= given;
            moves++;
            return given;
        }
    }
}
