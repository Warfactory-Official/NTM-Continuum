package com.hbm.uninos.networkproviders;

import com.hbm.blocks.ModPneumaticContent;
import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.capability.ForeignItems;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.machine.TileEntityMachineAutocrafter;
import com.hbm.uninos.graph.EdgeFaces;
import com.hbm.uninos.graph.GraphNode;
import com.hbm.uninos.graph.LevelNodeGraph;
import com.hbm.uninos.graph.NodeNetwork;
import com.hbm.util.BobMathUtil;
import dev.golem.core.world.ItemStacks;
import dev.golem.core.world.ItemExposure;
import net.minecraft.world.SimpleContainer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import com.hbm.inventory.ISlotMonitorProvider;
import com.hbm.inventory.StackCache;
import com.hbm.tileentity.network.pneumatic.TileEntityPneumoTube;
import com.hbm.uninos.PneumaticData;
import com.hbm.uninos.NetInbox;
import com.hbm.uninos.PneumaticGraph;
import com.hbm.uninos.WeakIdentitySet;

/**
 * 1.7 {@code com.hbm.uninos.networkproviders.PneumaticNetwork}. Transfer is source-initiated by the compressor
 * tube; this object is the graph net's attachment, minted on demand and dropped by the kernel on every
 * membership edit (1.7 {@code joinNetworks}/{@code destroy}), after which the members re-register themselves
 * on their next tick exactly as they did every tick in 1.7.
 */
public final class PneumaticNetwork {

    public static final byte SEND_FIRST = 0;
    public static final byte SEND_LAST = 1;
    public static final byte SEND_RANDOM = 2;
    public static final byte RECEIVE_ROBIN = 0;
    public static final byte RECEIVE_RANDOM = 1;
    public static final int ITEMS_PER_TRANSFER = 64;

    public final RandomSource rand = RandomSource.create();

    public final Set<StackCache> accessors = new WeakIdentitySet<>();
    public final Set<ISlotMonitorProvider> storages = new WeakIdentitySet<>();

    private static boolean initialised;

    public static void init() {
        if (initialised) return;
        initialised = true;
        NetInbox.install();
        NetInbox.exclusive(PneumaticNetwork::onServerTick, PneumaticNetwork::due, server -> {});
    }

    /** The net at pos and its derived index, minted on demand into the kernel attachment slot. */
    public static @Nullable PneumaticNetwork at(ServerLevel level, BlockPos pos) {
        NodeNetwork<PneumaticData> net = PneumaticGraph.netAt(level, pos);
        if (net == null) return null;
        if (net.attachment instanceof PneumaticNetwork state) return state;
        return (PneumaticNetwork) net.attachIfAbsent(new PneumaticNetwork());
    }

    private static boolean due(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            if (PneumaticGraph.get(level).nodeCount() != 0) return true;
        }
        return false;
    }

    /** 1.7 {@code UniNodespace.updateNodespace}: every net's {@code update()} once per server tick. */
    private static void onServerTick(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            LevelNodeGraph<PneumaticData> graph = PneumaticGraph.get(level);
            graph.applyCompiledSwaps();
            for (NodeNetwork<PneumaticData> net : graph.networks()) {
                if (net.attachment instanceof PneumaticNetwork state) state.update();
            }
        }
    }

    /** The tube's own cell carries the destination, not one of its faces: {@link PneumaticGraph#setEndpoint}. */
    private static LevelNodeGraph.Probe isDestination(ServerLevel level, long nodeKey, int face) {
        if (face != EdgeFaces.SELF) return LevelNodeGraph.Probe.ABSENT;
        BlockPos pos = BlockPos.of(nodeKey);
        if (!(level.getBlockEntity(pos) instanceof TileEntityPneumoTube tube)) return LevelNodeGraph.Probe.ABSENT;
        if (tube.ejectionDir == null) return LevelNodeGraph.Probe.ABSENT;
        BlockPos target = pos.relative(tube.ejectionDir);
        if (!LevelNodeGraph.resident(level, target.asLong())) return LevelNodeGraph.Probe.UNKNOWN;
        return containerAt(level, target, tube.ejectionDir.getOpposite(), false) != null ? LevelNodeGraph.Probe.PRESENT : LevelNodeGraph.Probe.ABSENT;
    }

    /** Every live destination on {@code net}, read off the active-endpoint set. */
    public static List<Destination> destinations(ServerLevel level, LevelNodeGraph<PneumaticData> graph,
                                                 NodeNetwork<PneumaticData> net) {
        List<Destination> out = new ArrayList<>();
        for (GraphNode<PneumaticData> member : graph.drainProbes(net, level,
                (lvl, g, cellPos, faces, face) -> isDestination(lvl, cellPos, face))) {
            EdgeFaces ef = member.ef;
            if (ef == null || (ef.activeMask & (1 << EdgeFaces.SELF)) == 0) continue;
            BlockPos node = BlockPos.of(member.posKey);
            if (!(level.getBlockEntity(node) instanceof TileEntityPneumoTube tube)) continue;
            if (tube.ejectionDir == null) continue;
            BlockPos at = node.relative(tube.ejectionDir);
            Container dest = containerAt(level, at, tube.ejectionDir.getOpposite(), false);
            if (dest != null) out.add(new Destination(dest, at, tube.ejectionDir, tube));
        }
        return out;
    }

    /**
     * 1.7 {@code Compat.getTileStandard}: the container at pos, never force-loading a chunk to answer. A multiblock's
     * proxy cell, an {@code ISidedInventory} tile in 1.7, is its block's {@code WorldlyContainerHolder} here. A holder
     * may answer for every cell, as hoppers expect; tubes take only {@link MultiblockSurface#itemProxyAt} cells.
     */
    public static @Nullable Container containerAt(ServerLevel level, BlockPos pos) {
        return containerAt(level, pos, null, false);
    }

    public static @Nullable Container containerAt(ServerLevel level, BlockPos pos, @Nullable Direction face, boolean source) {
        if (level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()),
                SectionPos.blockToSectionCoord(pos.getZ())) == null) return null;
        if (!MultiblockSurface.itemProxyAt(level, pos)) return null;
        Container nativeContainer = ForeignItems.hopperContainerAt(level, pos, level.getBlockState(pos), level.getBlockEntity(pos));
        if (nativeContainer != null || face == null) return nativeContainer;
        List<ItemStack> stacks = ItemExposure.extract(level, pos, face, source ? Integer.MAX_VALUE : 0, ItemStack.EMPTY, true);
        return stacks == null ? null : new HandlerInventory(stacks);
    }

    private static final class HandlerInventory extends SimpleContainer {
        HandlerInventory(List<ItemStack> stacks) {
            super(stacks.toArray(ItemStack[]::new));
        }
    }

    private static int take(ServerLevel level, Container source, BlockPos pos, Direction side,
                            int slot, ItemStack stack, int amount) {
        if (source instanceof HandlerInventory) {
            List<ItemStack> extracted = ItemExposure.extract(level, pos, side, amount, stack, false);
            if (extracted == null) return 0;
            amount = extracted.stream().mapToInt(ItemStack::getCount).sum();
        }
        stack.shrink(amount);
        if (stack.isEmpty()) source.setItem(slot, ItemStack.EMPTY);
        return amount;
    }

    /** 1.7 {@code NodeNet.isBadLink}: a container whose block entity has since been unloaded or destroyed. */
    public static boolean isBadLink(Container inventory) {
        return inventory instanceof BlockEntity be && (be.isRemoved() || be.getLevel() == null);
    }

    /**
     * Returns an array of accessible slots from the given side of a Container. If it's a WorldlyContainer, uses
     * the sided restrictions instead. A copy: the order is shuffled by the caller.
     */
    public static int[] getSlotAccess(Container inventory, Direction dir) {
        if (inventory instanceof WorldlyContainer sided) {
            return sided.getSlotsForFace(dir).clone();
        }
        // the port's machine base states its sided access without being a WorldlyContainer; 1.7's was one.
        // Its empty default is what every crate answers here, so an empty answer means "undeclared", not "none".
        if (inventory instanceof TileEntityMachineBase machine) {
            int[] slotAccess = machine.getAccessibleSlotsFromSide(dir.ordinal());
            if (slotAccess != null && slotAccess.length > 0) return slotAccess.clone();
        }
        int[] slotAccess = new int[inventory.getContainerSize()];
        for (int i = 0; i < slotAccess.length; i++) slotAccess[i] = i;
        return slotAccess;
    }

    /** Pairing touches caches of other regions, so a region worker's join waits for the window. */
    public void addStackCache(StackCache accessor) {
        if (NetInbox.deferring()) {
            if (!accessors.contains(accessor)) NetInbox.defer(() -> addStackCache(accessor));
            return;
        }
        if (accessors.add(accessor)) {
            for (ISlotMonitorProvider storage : List.copyOf(storages)) storage.onNewCacheHasJoined(accessor, this);
        }
    }

    public void addStorage(ISlotMonitorProvider storage) {
        if (NetInbox.deferring()) {
            if (!storages.contains(storage)) NetInbox.defer(() -> addStorage(storage));
            return;
        }
        if (storages.add(storage)) {
            for (StackCache accessor : List.copyOf(accessors)) storage.onNewCacheHasJoined(accessor, this);
        }
    }

    /** Only the accessor caches need reaping now; destinations are derived per send, never accumulated. */
    public void update() {
        accessors.removeIf(x -> x.hasExpired);
    }

    /** {@code sourcePos} is where {@code source} was looked up: a holder's wrapper has no position of its own. */
    public boolean send(ServerLevel level, Container source, BlockPos sourcePos, TileEntityPneumoTube tube,
                        Direction accessDir, int sendOrder, int receiveOrder, int maxRange, int nextReceiver) {
        if (NetInbox.deferring()) {
            NetInbox.defer(() -> {
                if (tube.isRemoved() || isBadLink(source)) return;
                if (send(level, source, sourcePos, tube, accessDir, sendOrder, receiveOrder, maxRange, nextReceiver)) {
                    chargeSend(level, tube);
                }
            });
            return false;
        }
        LevelNodeGraph<PneumaticData> graph = PneumaticGraph.get(level);
        NodeNetwork<PneumaticData> net = graph.networkAt(tube.getBlockPos().asLong());
        if (net == null) return false;
        List<Destination> receiverList = destinations(level, graph, net);
        if (receiverList.isEmpty()) return false;

        int[] sourceSlotAccess = getSlotAccess(source, accessDir);

        if (sendOrder == SEND_LAST) BobMathUtil.reverseIntArray(sourceSlotAccess);
        if (sendOrder == SEND_RANDOM) BobMathUtil.shuffleIntArray(sourceSlotAccess, rand);

        WorldlyContainer sidedSource = source instanceof WorldlyContainer w ? w : null;
        boolean hasItem = false;

        for (int i : sourceSlotAccess) {
            ItemStack stack = source.getItem(i);
            if (!stack.isEmpty()) {
                if (sidedSource != null && !sidedSource.canTakeItemThroughFace(i, stack, accessDir)) continue;
                boolean match = tube.matchesFilter(stack);
                if ((match && !tube.whitelist) || (!match && tube.whitelist)) continue;
                hasItem = true;
                break;
            }
        }

        // return early if there aren't any items in the source inventory, saves on some cpu usage for idle networks
        if (!hasItem) return false;

        // for round robin, receivers are ordered by proximity to the source
        if (receiveOrder == RECEIVE_ROBIN) receiverList.sort(new ReceiverComparator(tube.getBlockPos()));
        if (receiveOrder == RECEIVE_RANDOM) Collections.shuffle(receiverList);

        int attempts = 0;
        int maxAttempts = Math.min(receiverList.size(), 5);

        // try all receivers for both modes, in an attempts based system.
        // instead of bailing out after the first failure (which means a 0.25 second wait), we just try the next one.
        while (attempts < maxAttempts) {
            int index = (receiveOrder == RECEIVE_ROBIN)
                    ? Math.floorMod(nextReceiver + attempts, receiverList.size()) : attempts;

            Destination candidate = receiverList.get(index);

            // skip sending to self; a holder hands out a new wrapper per lookup, so the cell decides
            if (candidate.container() == source || candidate.pos().equals(sourcePos)) {
                attempts++;
                continue;
            }

            if (isBadLink(candidate.container())) {
                attempts++;
                continue;
            }

            Container dest = candidate.container();
            TileEntityPneumoTube endpointTile = candidate.tube();

            // range check for our compression level; 1.7 measured between the proxy tiles, the cells looked up here
            int sq = (int) sourcePos.distSqr(candidate.pos());
            if (sq > maxRange * maxRange) {
                attempts++;
                continue;
            }

            WorldlyContainer sidedDest = dest instanceof WorldlyContainer w ? w : null;
            Direction destSide = candidate.pipeDir().getOpposite();
            int[] destSlotAccess = getSlotAccess(dest, destSide);
            int itemsLeftToSend = ITEMS_PER_TRANSFER; // not individual items but the total "mass", based on max stack size
            // 1.7 PneumaticNetwork line 169: the autocrafter takes one item per transfer, everything else 64
            int itemHardCap = dest instanceof TileEntityMachineAutocrafter ? 1 : ITEMS_PER_TRANSFER;
            boolean didSomething = false;

            for (int sourceIndex : sourceSlotAccess) {
                ItemStack sourceStack = source.getItem(sourceIndex);
                if (sourceStack.isEmpty()) continue;
                if (sidedSource != null && !sidedSource.canTakeItemThroughFace(sourceIndex, sourceStack, accessDir))
                    continue;
                // filter of the source
                boolean match = tube.matchesFilter(sourceStack);
                if ((match && !tube.whitelist) || (!match && tube.whitelist)) continue;
                // filter of the receiver, only if the sender and receiver aren't the same block
                if (endpointTile != null && endpointTile != tube) {
                    match = endpointTile.matchesFilter(sourceStack);
                    if ((match && !endpointTile.whitelist) || (!match && endpointTile.whitelist)) continue;
                }
                // the "mass" of an item. something that only stacks to 4 has a "mass" of 16.
                int proportionalValue = Mth.clamp(64 / sourceStack.getMaxStackSize(), 1, 64);

                if (dest instanceof HandlerInventory) {
                    int limit = Math.min(sourceStack.getCount(), itemsLeftToSend / proportionalValue);
                    if (limit <= 0) continue;
                    ItemStack offer = sourceStack.copyWithCount(limit);
                    int accepted = ItemExposure.insert(level, candidate.pos(), destSide, offer, true);
                    if (accepted <= 0) continue;
                    int taken = take(level, source, sourcePos, accessDir, sourceIndex, sourceStack, accepted);
                    if (taken == 0) continue;
                    offer.setCount(taken);
                    int moved = Math.max(0, ItemExposure.insert(level, candidate.pos(), destSide, offer, false));
                    if (moved < taken) {
                        offer.shrink(moved);
                        if (source instanceof HandlerInventory) {
                            offer.shrink(Math.max(0, ItemExposure.insert(level, sourcePos, accessDir, offer, false)));
                            if (!offer.isEmpty()) Block.popResource(level, sourcePos, offer);
                        } else {
                            offer.grow(sourceStack.getCount());
                            source.setItem(sourceIndex, offer);
                        }
                    }
                    didSomething |= moved > 0;
                    itemsLeftToSend -= moved * proportionalValue;
                    if (itemsLeftToSend <= 0) break;
                    continue;
                }

                // try to fill partial stacks first
                for (int destIndex : destSlotAccess) {
                    ItemStack destStack = dest.getItem(destIndex);
                    if (destStack.isEmpty()) continue;
                    if (!ItemStacks.sameItemAndData(sourceStack, destStack)) continue;
                    int toMove = BobMathUtil.min(sourceStack.getCount(),
                            destStack.getMaxStackSize() - destStack.getCount(),
                            dest.getMaxStackSize() - destStack.getCount(),
                            itemsLeftToSend / proportionalValue, itemHardCap);
                    if (toMove <= 0) continue;

                    ItemStack checkStack = destStack.copy();
                    checkStack.grow(toMove);
                    if (!dest.canPlaceItem(destIndex, checkStack)) continue;
                    if (sidedDest != null && !sidedDest.canPlaceItemThroughFace(destIndex, checkStack, destSide))
                        continue;

                    toMove = take(level, source, sourcePos, accessDir, sourceIndex, sourceStack, toMove);
                    if (toMove == 0) continue;
                    destStack.grow(toMove);
                    itemsLeftToSend -= toMove * proportionalValue;
                    didSomething = true;
                    if (itemsLeftToSend <= 0) break;
                }

                // if there's stuff left to send, occupy empty slots
                if (itemsLeftToSend > 0 && !sourceStack.isEmpty()) for (int destIndex : destSlotAccess) {
                    if (!dest.getItem(destIndex).isEmpty()) continue;
                    int toMove = BobMathUtil.min(sourceStack.getCount(), dest.getMaxStackSize(),
                            itemsLeftToSend / proportionalValue, itemHardCap);
                    if (toMove <= 0) continue;

                    ItemStack checkStack = sourceStack.copyWithCount(toMove);
                    if (!dest.canPlaceItem(destIndex, checkStack)) continue;
                    if (sidedDest != null && !sidedDest.canPlaceItemThroughFace(destIndex, checkStack, destSide))
                        continue;

                    ItemStack newStack = sourceStack.copyWithCount(toMove);
                    toMove = take(level, source, sourcePos, accessDir, sourceIndex, sourceStack, toMove);
                    if (toMove == 0) continue;
                    newStack.setCount(toMove);
                    dest.setItem(destIndex, newStack);
                    itemsLeftToSend -= toMove * proportionalValue;
                    didSomething = true;
                    if (itemsLeftToSend <= 0) break;
                }

                if (itemsLeftToSend <= 0) break;
            }

            // make sure both parties are saved to disk and increment the counter for round robin
            if (didSomething) {
                source.setChanged();
                dest.setChanged();
                return true;
            }

            attempts++;
        }
        return false;
    }

    /** The tube's own success branch, which cannot see a send that completed in the window. */
    private static void chargeSend(ServerLevel level, TileEntityPneumoTube tube) {
        tube.compair.setFill(tube.compair.getFill() - 50);
        if (tube.soundDelay <= 0 && !tube.muffled) {
            level.playSound(null, tube.getBlockPos(), ModPneumaticContent.TUBE_FWOOMP.get(), SoundSource.BLOCKS,
                    0.25F, 0.9F + level.getRandom().nextFloat() * 0.2F);
            tube.soundDelay = 20;
        }
    }

    /**
     * One live destination, derived fresh from the active-endpoint set rather than remembered: 1.7's timestamped
     * subscription table existed because it had no way to notice an owner dying.
     */
    public record Destination(Container container, BlockPos pos, Direction pipeDir, TileEntityPneumoTube tube) {
    }

    /**
     * Compares containers by distance from their looked-up cells (1.7's proxy tiles). Uses positional data for
     * tie-breaking if the distance is the same.
     */
    public record ReceiverComparator(BlockPos origin) implements Comparator<Destination> {

        @Override
        public int compare(Destination o1, Destination o2) {
            int dist1 = (int) o1.pos().distSqr(origin);
            int dist2 = (int) o2.pos().distSqr(origin);

            // tie-breaker: use hash value instead
            if (dist1 == dist2) {
                return TileEntityPneumoTube.getIdentifier(o1.pos()) - TileEntityPneumoTube.getIdentifier(o2.pos());
            }

            return dist1 - dist2;
        }
    }
}
