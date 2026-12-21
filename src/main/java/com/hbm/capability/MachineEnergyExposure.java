package com.hbm.capability;

import com.google.common.collect.MapMaker;
import com.hbm.Constants;
import com.hbm.api.energymk2.EnergyConversion;
import com.hbm.api.energymk2.EnergyLocks;
import com.hbm.api.energymk2.ForeignEnergyBridge;
import com.hbm.api.energymk2.IEnergyConnectorBlock;
import com.hbm.api.energymk2.IEnergyHandlerMK2;
import com.hbm.api.energymk2.IEnergyProviderMK2;
import com.hbm.api.energymk2.IEnergyReceiverMK2;
import com.hbm.api.energymk2.PowerNetwork;
import com.hbm.blocks.multiblock.BlockMultiblockCell;
import com.hbm.blocks.multiblock.BlockMultiblockCore;
import com.hbm.blocks.multiblock.MultiblockCoreIndex;
import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.lib.ForgeDirection;
import com.hbm.tileentity.MachineCore;
import com.hbm.uninos.PortNodes;
import com.hbm.uninos.networkproviders.PowerNetProvider;
import dev.golem.core.info.BlockInfo;
import dev.golem.core.world.EnergyExposure;
import dev.golem.core.world.EnergySource;
import java.lang.ref.WeakReference;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

/**
 * HBM's and its addons' machines on the loaders' energy capabilities: a ported machine is open at its power ports in
 * their role ({@link PortNodes#allows}), any other machine exactly where an HBM cable connects
 * ({@link PowerNetwork#handlerAtFace}). All accesses are on the owning server thread.
 */
public final class MachineEnergyExposure implements EnergySource {
    private static final MachineEnergyExposure INSTANCE = new MachineEnergyExposure();
    private static final ConcurrentMap<BlockEntity, WeakReference<MachineEnergyStaging>> STAGING = new MapMaker().weakKeys().makeMap();
    /** Game time each machine last committed FE pushed into one of its faces. */
    private static final Map<BlockEntity, Long> FOREIGN_INPUT = new MapMaker().weakKeys().makeMap();
    private static boolean started;
    private static volatile @Nullable Set<Block> carrierSet;
    private MachineEnergyExposure() {}

    public static void init() {
        if (started) return;
        started = true;
        EnergyExposure.expose(INSTANCE, MachineEnergyExposure::carriers);
        // the side-less view is for Energy Control; overlays keep showing only HBM's own readout
        BlockInfo.ownEnergy(BlockEntity.class, be -> isCarrier(be.getBlockState().getBlock()));
    }

    private static boolean isCarrier(Block block) {
        var set = carrierSet;
        if (set == null) carrierSet = set = Set.of(carriers());
        return set.contains(block);
    }

    /**
     * Blocks that can be or front an energy machine (block entities, folded cells, connector footprints) of HBM and of
     * every addon built on it: a namespace counts once any of its blocks is one of HBM's machine block types.
     */
    private static Block[] carriers() {
        Set<String> namespaces = machineNamespaces();
        return BuiltInRegistries.BLOCK.stream()
                .filter(block -> namespaces.contains(BuiltInRegistries.BLOCK.getKey(block).getNamespace()))
                .filter(block -> block instanceof EntityBlock || block instanceof BlockMultiblockCell
                        || block instanceof IEnergyConnectorBlock)
                .toArray(Block[]::new);
    }

    /** HBM's namespace and every addon's with a block of one of HBM's machine block types. Read once blocks are registered. */
    public static Set<String> machineNamespaces() {
        Set<String> namespaces = new HashSet<>();
        namespaces.add(Constants.MOD_ID);
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block instanceof BlockMultiblockCore || block instanceof BlockMultiblockCell
                    || block instanceof IEnergyConnectorBlock || block instanceof ICapabilityBlock) {
                namespaces.add(BuiltInRegistries.BLOCK.getKey(block).getNamespace());
            }
        }
        return namespaces;
    }

    private static boolean resident(ServerLevel level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
    }

    /** Whether pos holds or fronts one of our energy machines: HBM's own net and pushes never treat it as foreign. */
    public static boolean isMachine(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof IEnergyHandlerMK2
                || MachineCore.at(level, pos, level.getBlockState(pos)) instanceof IEnergyHandlerMK2;
    }

    private static @Nullable IEnergyHandlerMK2 at(ServerLevel level, BlockPos pos, Direction side, CapRole role) {
        if (!resident(level, pos)) return null;
        var handler = machineAt(level, pos, side, role);
        if (handler == null) return null;
        // a port block (custom machine) stages into the machine it fronts
        handler = (IEnergyHandlerMK2) staged(handler);
        // a relay without a buffer (the charger) can only take; a bufferless source (creative generator) stays closed
        if (!handler.ownsEnergyBuffer()) return role == CapRole.POWER_IN && handler instanceof IEnergyReceiverMK2 ? handler : null;
        // a buffer outside its own capacity cannot be staged
        var power = handler.getPower();
        return power >= 0 && power <= handler.getMaxPower() ? handler : null;
    }

    /** The machine {@code handler} stands for: a port block fronting a buffered machine stages into that machine. */
    private static @Nullable Object staged(@Nullable Object handler) {
        return handler instanceof PortNodes.Delegate delegate && delegate.portOwner() instanceof IEnergyHandlerMK2 owner
                && owner.ownsEnergyBuffer() ? owner : handler;
    }

    /**
     * Whether {@code pos} through {@code side} still leads to {@code machine}, whatever its role gates say now: the
     * block entity there or the core of its cell, or what an HBM cable would find at that face.
     */
    private static boolean leadsTo(ServerLevel level, BlockPos pos, Direction side, IEnergyHandlerMK2 machine) {
        if (!resident(level, pos)) return false;
        Object owner = level.getBlockEntity(pos) instanceof IEnergyHandlerMK2 own ? own
                : MachineCore.at(level, pos, level.getBlockState(pos));
        return staged(owner) == machine || staged(PowerNetwork.handlerAtFace(level, pos, side)) == machine;
    }

    /** A ported machine answers at its power ports in their role, any other where an HBM cable connects. */
    private static @Nullable IEnergyHandlerMK2 machineAt(ServerLevel level, BlockPos pos, Direction side, CapRole role) {
        var owner = level.getBlockEntity(pos) instanceof IEnergyHandlerMK2 own ? (BlockEntity) own
                : MachineCore.at(level, pos, level.getBlockState(pos));
        boolean receive = role == CapRole.POWER_IN;
        if (owner instanceof IEnergyHandlerMK2 machine && PortNodes.isPorted(level, machine, true)) {
            if (receive ? !(machine instanceof IEnergyReceiverMK2) : !(machine instanceof IEnergyProviderMK2)) return null;
            return PortNodes.allows(level, pos.relative(side).asLong(), ForgeDirection.getOrientation(side), machine,
                    PowerNetProvider.THE_PROVIDER, receive) ? machine : null;
        }
        if (!(PowerNetwork.handlerAtFace(level, pos, side) instanceof IEnergyHandlerMK2 machine)) return null;
        boolean plays = receive ? machine instanceof IEnergyReceiverMK2 : machine instanceof IEnergyProviderMK2;
        return plays && MachineCaps.accepts((BlockEntity) machine, side, role) ? machine : null;
    }

    @Override
    public @Nullable EnergySource forFace(ServerLevel level, BlockPos pos, @Nullable Direction side) {
        if (side == null) return reading(level, pos);
        var receiver = at(level, pos, side, CapRole.POWER_IN);
        var provider = at(level, pos, side, CapRole.POWER_OUT);
        var machine = receiver != null ? receiver : provider;
        if (machine == null) return null;
        if (receiver != null && provider != null && receiver != provider)
            throw new IllegalStateException("One FE face resolves different HE owners");
        var owner = (BlockEntity) machine;
        var reference = STAGING.get(owner);
        var staging = reference == null ? null : reference.get();
        if (staging == null) {
            var held = new MachineEnergyStaging[1];
            STAGING.compute(owner, (k, current) -> {
                var existing = current == null ? null : current.get();
                if (existing == null) current = new WeakReference<>(existing = new MachineEnergyStaging(machine));
                held[0] = existing;
                return current;
            });
            staging = held[0];
        }
        return new Face(owner, machine, staging, level, pos.immutable(), side);
    }

    /** A side-less query (Energy Control's cards, Jade) reads the machine's buffer; nothing moves through it. */
    private static @Nullable EnergySource reading(ServerLevel level, BlockPos pos) {
        if (!resident(level, pos)) return null;
        var found = level.getBlockEntity(pos);
        if (!(found instanceof IEnergyHandlerMK2)) {
            // readers poll every tick: a cell answers only while its core's chunk is loaded, never loading it
            var state = level.getBlockState(pos);
            long core = MultiblockSurface.isFoldedCell(state) ? MultiblockCoreIndex.lookup(level, pos) : Long.MIN_VALUE;
            if (core == Long.MIN_VALUE || !resident(level, BlockPos.of(core))) return null;
            found = MachineCore.at(level, pos, state);
        }
        if (!(found instanceof IEnergyHandlerMK2 machine)) return null;
        if (machine instanceof PortNodes.Delegate delegate && delegate.portOwner() instanceof IEnergyHandlerMK2 owner
                && owner.ownsEnergyBuffer()) machine = owner;
        return machine.ownsEnergyBuffer() ? new Reading((BlockEntity) machine, machine, level) : null;
    }

    /**
     * Whether another mod pushed energy into this machine's faces in the last few ticks. Such a buffer keeps its own
     * supply, as 1.7's does, rather than paying it to foreign receivers that may be the same mod's other end.
     */
    public static boolean takesForeignInput(IEnergyHandlerMK2 machine, long gameTime) {
        Long stamp = machine instanceof BlockEntity owner ? FOREIGN_INPUT.get(owner) : null;
        return stamp != null && gameTime - stamp <= ForeignEnergyBridge.RECEIVE_LATCH_TICKS;
    }

    private static final class Face implements EnergySource {
        private final BlockEntity owner;
        private final IEnergyHandlerMK2 machine;
        private final MachineEnergyStaging staging;
        private final ServerLevel level;
        private final BlockPos pos;
        private final Direction side;
        Face(BlockEntity owner, IEnergyHandlerMK2 machine, MachineEnergyStaging staging,
             ServerLevel level, BlockPos pos, Direction side) {
            this.owner = owner; this.machine = machine; this.staging = staging;
            this.level = level; this.pos = pos; this.side = side;
        }
        /** The owner is still there and this face still leads to it: a reassembled or retired machine refuses held faces. */
        @Override public boolean valid() {
            return !owner.isRemoved() && machine.isLoaded() && owner.getLevel() == level && resident(level, owner.getBlockPos())
                    && leadsTo(level, pos, side, machine);
        }
        private boolean receives() { return valid() && at(level, pos, side, CapRole.POWER_IN) == machine && !EnergyLocks.locked(machine); }
        private boolean provides() { return valid() && at(level, pos, side, CapRole.POWER_OUT) == machine && !EnergyLocks.locked(machine); }
        private boolean active() { return receives() || provides(); }
        private MachineEnergyStaging tick() { staging.at(level.getGameTime()); return staging; }
        @Override public Object transactionKey() { return staging; }
        @Override public long amountFe(ServerLevel level, BlockPos pos) { return active() ? staging.amountFe() : 0; }
        @Override public long capacityFe(ServerLevel level, BlockPos pos) { return active() ? staging.capacityFe() : 0; }
        @Override public long insertableFe(ServerLevel level, BlockPos pos) { return receives() ? tick().insertableFe(Long.MAX_VALUE, machine) : 0; }
        @Override public long extractableFe(ServerLevel level, BlockPos pos) { return provides() ? tick().extractableFe(Long.MAX_VALUE, machine) : 0; }
        @Override public long insertableFe(ServerLevel level, BlockPos pos, long maximumFe) { return receives() ? tick().insertableFe(maximumFe, machine) : 0; }
        @Override public long extractableFe(ServerLevel level, BlockPos pos, long maximumFe) { return provides() ? tick().extractableFe(maximumFe, machine) : 0; }
        @Override public long insertFe(ServerLevel level, BlockPos pos, @Nullable BlockPos from, long fe) { return receives() ? tick().insert(fe, machine) : 0; }
        @Override public long extractFe(ServerLevel level, BlockPos pos, long fe) { return provides() ? tick().extract(fe, machine) : 0; }
        @Override public Object snapshot(ServerLevel level, BlockPos pos) { return staging.save(); }
        @Override public void restore(ServerLevel level, BlockPos pos, Object state) { staging.restore((long[]) state); }
        @Override public void commit(ServerLevel level, BlockPos pos) {
            var input = staging.pendingInsertedHe();
            if (tick().commit()) {
                if (input > 0) FOREIGN_INPUT.put(owner, level.getGameTime());
                owner.setChanged();
            }
        }
    }

    private static final class Reading implements EnergySource {
        private final BlockEntity owner;
        private final IEnergyHandlerMK2 machine;
        private final ServerLevel level;
        Reading(BlockEntity owner, IEnergyHandlerMK2 machine, ServerLevel level) {
            this.owner = owner; this.machine = machine; this.level = level;
        }
        private boolean readable() { return !owner.isRemoved() && machine.isLoaded() && owner.getLevel() == level && resident(level, owner.getBlockPos()); }
        @Override public long amountFe(ServerLevel level, BlockPos pos) {
            return readable() ? EnergyConversion.feFromHe(Math.max(0, Math.min(machine.getPower(), machine.getMaxPower()))) : 0;
        }
        @Override public long capacityFe(ServerLevel level, BlockPos pos) { return readable() ? EnergyConversion.feFromHe(machine.getMaxPower()) : 0; }
        @Override public long insertableFe(ServerLevel level, BlockPos pos) { return 0; }
        @Override public long extractableFe(ServerLevel level, BlockPos pos) { return 0; }
        @Override public long insertFe(ServerLevel level, BlockPos pos, @Nullable BlockPos from, long fe) { return 0; }
        @Override public long extractFe(ServerLevel level, BlockPos pos, long fe) { return 0; }
        @Override public Object snapshot(ServerLevel level, BlockPos pos) { return this; }
        @Override public void restore(ServerLevel level, BlockPos pos, Object state) {}
    }

    // The registration source is bound before the loader calls any storage operation.
    private static UnsupportedOperationException unbound() { return new UnsupportedOperationException("Bind a machine FE face first"); }
    @Override public long amountFe(ServerLevel level, BlockPos pos) { throw unbound(); }
    @Override public long capacityFe(ServerLevel level, BlockPos pos) { throw unbound(); }
    @Override public long insertableFe(ServerLevel level, BlockPos pos) { throw unbound(); }
    @Override public long extractableFe(ServerLevel level, BlockPos pos) { throw unbound(); }
    @Override public long insertFe(ServerLevel level, BlockPos pos, @Nullable BlockPos from, long fe) { throw unbound(); }
    @Override public long extractFe(ServerLevel level, BlockPos pos, long fe) { throw unbound(); }
    @Override public Object snapshot(ServerLevel level, BlockPos pos) { throw unbound(); }
    @Override public void restore(ServerLevel level, BlockPos pos, Object state) { throw unbound(); }
}
