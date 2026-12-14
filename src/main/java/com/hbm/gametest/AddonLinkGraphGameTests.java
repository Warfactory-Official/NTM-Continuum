package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.api.energymk2.CableData;
import com.hbm.api.energymk2.PowerGraph;
import com.hbm.blocks.machine.ModMachineBlocks;
import com.hbm.uninos.graph.GraphNode;
import com.hbm.uninos.graph.IGraphProvider;
import com.hbm.uninos.graph.LevelNodeGraph;
import com.hbm.uninos.graph.NodeNetwork;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import dev.golem.core.data.Codecs;
import dev.golem.core.gametest.GameTests;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The wiki's "Your own network type" recipe for a link-only network: an addon graph that carries nothing. */
public final class AddonLinkGraphGameTests {

    private AddonLinkGraphGameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function LINKS =
            TESTS.function("addon_link_graph_lists_machines", 20, 8, () -> AddonLinkGraphGameTests::links);
    public static final GameTests.Function GHOSTS =
            TESTS.function("graph_drops_cells_whose_block_is_gone", 20, 8, () -> AddonLinkGraphGameTests::ghosts);
    public static final GameTests.Function CABLE_CELL =
            TESTS.function("graph_cable_mints_missing_cell_on_load", 20, 8, () -> AddonLinkGraphGameTests::cableCell);

    public static void init() {}

    record LinkData() {
        static final LinkData INSTANCE = new LinkData();
        static final Codec<LinkData> CODEC = MapCodec.unit(INSTANCE).codec();
    }

    static final class LinkProvider implements IGraphProvider<LinkData> {
        static final LinkProvider INSTANCE = new LinkProvider();
        @Override public LinkData createData(BlockState state) { return LinkData.INSTANCE; }
        @Override public boolean dataCompatible(LinkData a, LinkData b) { return true; }
        @Override public Codec<LinkData> dataCodec() { return LinkData.CODEC; }
    }

    private static void links(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        LevelNodeGraph<LinkData> graph = LevelNodeGraph.getOrCreate(level, LinkProvider.INSTANCE, "hbmtest:link_graph");
        long a = key(helper, 0), b = key(helper, 6), c = helper.absolutePos(new BlockPos(0, 2, 5)).asLong();

        // machine A, cable x1..x5, machine B; machine C stands alone
        for (int x = 0; x <= 6; x++) graph.addNode(key(helper, x), LinkData.INSTANCE, 0x3F);
        graph.addNode(c, LinkData.INSTANCE, 0x3F);
        for (long m : new long[] {a, b, c}) graph.setSelfEndpoint(m, true);

        helper.assertTrue(graph.networkAt(a) == graph.networkAt(b), "A and B are on one cable but two nets");
        helper.assertTrue(machines(graph.networkAt(a)).equals(Set.of(a, b)), "net of A lists " + machines(graph.networkAt(a)));
        helper.assertTrue(graph.networkAt(c) != graph.networkAt(a), "C joined A's net with no cable or link");

        graph.addRemoteLink(b, c);
        helper.assertTrue(machines(graph.networkAt(a)).equals(Set.of(a, b, c)), "remote link: net of A lists " + machines(graph.networkAt(a)));

        Tag saved = Codecs.orThrow(LevelNodeGraph.codec(LinkProvider.INSTANCE).encodeStart(NbtOps.INSTANCE, graph));
        LevelNodeGraph<LinkData> loaded = Codecs.orThrow(LevelNodeGraph.codec(LinkProvider.INSTANCE).parse(NbtOps.INSTANCE, saved));
        helper.assertTrue(loaded.networkAt(a) == loaded.networkAt(c), "the remote link did not survive a save");
        helper.assertTrue(machines(loaded.networkAt(a)).isEmpty(), "selfEndpoint survived a save: " + machines(loaded.networkAt(a)));

        loaded.removeNode(c);
        for (int x = 0; x <= 6; x++) loaded.removeNode(key(helper, x));
        helper.assertTrue(loaded.nodeCount() == 0 && loaded.networks().isEmpty(),
                "a loaded graph kept " + loaded.nodeCount() + " node(s) in " + loaded.networks().size() + " net(s) after every cell was removed");

        graph.removeRemoteLink(b, c);
        graph.removeNode(key(helper, 3));
        helper.assertTrue(graph.networkAt(a) != graph.networkAt(b), "removing a cable did not split the net");
        helper.assertTrue(machines(graph.networkAt(a)).equals(Set.of(a)), "after the split, net of A lists " + machines(graph.networkAt(a)));
        helper.assertTrue(machines(graph.networkAt(c)).equals(Set.of(c)), "after unlinking, net of C lists " + machines(graph.networkAt(c)));
        helper.succeed();
    }

    private static void ghosts(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        LevelNodeGraph<LinkData> graph = LevelNodeGraph.getOrCreate(level, LinkProvider.INSTANCE, "hbmtest:ghost_graph");
        BlockPos held = new BlockPos(1, 2, 3), gone = new BlockPos(2, 2, 3);
        helper.setBlock(held, Blocks.STONE);
        long heldKey = helper.absolutePos(held).asLong(), goneKey = helper.absolutePos(gone).asLong();
        BlockPos farPos = helper.absolutePos(gone).offset(4096, 150, 4096);
        long farKey = farPos.asLong();
        helper.assertTrue(level.getChunkSource().getChunkNow(farPos.getX() >> 4, farPos.getZ() >> 4) == null,
                "the far chunk is loaded already");
        for (long cell : new long[] {heldKey, goneKey, farKey}) graph.addNode(cell, LinkData.INSTANCE, 0x3F);

        LevelNodeGraph.onChunkFull(level, level.getChunkAt(helper.absolutePos(gone)));
        helper.assertTrue(graph.containsCell(goneKey), "a cell in air was dropped in a session that started clean");

        graph.checkAfterUncleanEnd(level);
        helper.assertTrue(!graph.containsCell(goneKey), "a cell in air survived the check after an unclean end");
        helper.assertTrue(graph.containsCell(heldKey), "a cell inside a block was dropped");
        helper.assertTrue(graph.containsCell(farKey), "a cell in an unloaded chunk was judged before its chunk loaded");
        Tag saved = Codecs.orThrow(LevelNodeGraph.codec(LinkProvider.INSTANCE).encodeStart(NbtOps.INSTANCE, graph));
        helper.assertTrue(saved.toString().contains("unchecked"), "the chunks left to check are not saved");

        LevelNodeGraph.onChunkFull(level, level.getChunkAt(farPos));
        helper.assertTrue(!graph.containsCell(farKey), "a cell in air survived its chunk's first load after an unclean end");
        graph.removeNode(heldKey);
        helper.succeed();
    }

    private static void cableCell(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos cable = new BlockPos(1, 2, 5);
        helper.setBlock(cable, ModMachineBlocks.red_cable.get());
        long cell = helper.absolutePos(cable).asLong();
        LevelNodeGraph<CableData> graph = PowerGraph.get(level);
        helper.assertTrue(graph.containsCell(cell), "a placed cable has no cell");

        graph.removeNode(cell);
        level.getBlockEntity(helper.absolutePos(cable)).clearRemoved();
        helper.assertTrue(graph.containsCell(cell), "a cable saved without its cell did not mint it on load");
        helper.succeed();
    }

    private static long key(GameTestHelper helper, int x) {
        return helper.absolutePos(new BlockPos(x, 2, 1)).asLong();
    }

    private static Set<Long> machines(NodeNetwork<LinkData> net) {
        Set<Long> out = new HashSet<>();
        for (GraphNode<LinkData> node : net.nodes) if (node.selfEndpoint) out.add(node.posKey);
        return out;
    }
}
