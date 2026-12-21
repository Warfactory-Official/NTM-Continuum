package com.hbm.handler.neutron;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Per-world queued streams and cached nodes. Rod/pile ticks on region workers register; interaction pass runs in the exclusive window. */
public final class NeutronNodeWorld {
    private NeutronNodeWorld() {}
    public static final ConcurrentHashMap<Level, StreamWorld> streamWorlds = new ConcurrentHashMap<>();
    public static NeutronNode getNode(Level world, BlockPos pos) { StreamWorld state = streamWorlds.get(world); return state == null ? null : state.nodeCache.get(pos); }
    public static void removeNode(Level world, BlockPos pos) { StreamWorld state = streamWorlds.get(world); if (state != null) state.removeNode(pos); }
    public static StreamWorld getOrAddWorld(Level world) { return streamWorlds.computeIfAbsent(world, ignored -> new StreamWorld()); }
    public static void removeAllWorlds() { streamWorlds.clear(); }
    public static void removeEmptyWorlds() { streamWorlds.values().removeIf(state -> state.streams.isEmpty()); }
    public static class StreamWorld {
        protected final ConcurrentLinkedQueue<NeutronStream> streams = new ConcurrentLinkedQueue<>();
        protected final ConcurrentHashMap<BlockPos, NeutronNode> nodeCache = new ConcurrentHashMap<>();
        public void runStreamInteractions(Level world) { for (NeutronStream stream : streams) stream.runStreamInteraction(world, this); }
        public void addStream(NeutronStream stream) { streams.add(stream); }
        public void removeAllStreams() { streams.clear(); }
        public void cleanNodes() { List<BlockPos> remove = new ArrayList<>(); for (NeutronNode node : nodeCache.values()) if (node.type == NeutronStream.NeutronType.RBMK) remove.addAll(((RBMKNeutronHandler.RBMKNeutronNode) node).checkNode(this)); for (BlockPos pos : remove) nodeCache.remove(pos); }
        public NeutronNode getNode(BlockPos pos) { return nodeCache.get(pos); }
        public void addNode(NeutronNode node) { nodeCache.put(node.pos, node); }
        public void removeNode(BlockPos pos) { nodeCache.remove(pos); }
    }
}
