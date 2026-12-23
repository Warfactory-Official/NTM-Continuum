package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.blocks.machine.ModMachineBlocks;
import com.hbm.packet.BlockEntitySyncPayload;
import com.hbm.packet.NetworkProbePayload;
import com.hbm.tileentity.TileEntityLoadedBase;
import dev.golem.core.gametest.GameTestHelpers;
import dev.golem.core.gametest.GameTests;
import dev.golem.core.net.GolemSync;
import dev.golem.core.net.GolemNetwork;
import dev.golem.core.net.GolemTransport;
import dev.golem.core.net.GolemWire;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;

/**
 * Contracts for the block-entity replication engine.
 *
 * <p>The engine has two halves that are only correct together: a sender asks whether anyone is
 * watching before it serialises anything, and the table replays the last wire to whoever arrives
 * afterwards. Each half alone is a defect: the gate alone desynchronises a player who arrives after
 * the last change, the table alone keeps paying to serialise state nobody reads. So both directions are
 * asserted, not merely that a packet goes out.
 *
 * <p>Live chunk tracking cannot be produced on a headless test server: a mock player is in the level
 * but never passes through the chunk map, so {@code getPlayers} never names it. The watcher set is
 * therefore stated for the replication cases and checked against the real chunk map on its own in
 * {@link #machineWiring}. That puts the logic with the subtle failure modes under a deterministic test
 * on all six nodes and leaves the one non-deterministic line asserting an invariant.
 *
 * <p>The two functions do not share a chunk. {@link #replicationContract} works on a position far
 * outside any plot and places no block, so its statements cannot collide with a concurrently running
 * test's.
 */
public final class NetworkSyncGameTests {

    private NetworkSyncGameTests() {}

    private static final String SYNC_CHANNEL = "hbm:be_sync";

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);

    public static final GameTests.Function REPLICATION = TESTS.function(
            "sync_replication_contract", 20, () -> NetworkSyncGameTests::replicationContract);
    public static final GameTests.Function RESPAWN = TESTS.function(
            "sync_respawned_player_is_sent_state_again", 20, () -> NetworkSyncGameTests::respawnedPlayer);
    public static final GameTests.Function WIRING = TESTS.function(
            "sync_machine_wiring", 20, () -> NetworkSyncGameTests::machineWiring);
    public static final GameTests.Function BACKENDS_AGREE = TESTS.function(
            "sync_backends_deliver_the_same_payload", 20,
            () -> NetworkSyncGameTests::backendsDeliverTheSamePayload);
    public static final GameTests.Function ACCELERATION_AVAILABLE = TESTS.function(
            "sync_acceleration_is_available", 20, () -> NetworkSyncGameTests::accelerationIsAvailable);
    public static final GameTests.Function BATCH_WAITS = TESTS.function(
            "sync_batched_send_waits_for_tick_end", 20,
            () -> NetworkSyncGameTests::batchedSendWaitsForTickEnd);
    public static final GameTests.Function FALLS_BACK = TESTS.function(
            "sync_falls_back_when_unaccelerated", 20,
            () -> NetworkSyncGameTests::fallsBackWhenUnaccelerated);
    public static final GameTests.Function OFF_THREAD = TESTS.function(
            "net_off_thread_handler_contract", 20, () -> NetworkSyncGameTests::offThreadHandlerContract);
    public static final GameTests.Function OFF_THREAD_PAIRING = TESTS.function(
            "net_off_thread_pairing_is_enforced", 20,
            () -> NetworkSyncGameTests::offThreadPairingIsEnforced);

    public static void init() {}

    /**
     * Runs a body once per backend. Every behavioural assertion goes through this: acceleration is a
     * change of transport, not of contract, so a test that passes on one backend and not the other is
     * the failure this whole arrangement exists to catch.
     */
    private static void onEachBackend(Consumer<GolemTransport.Backend> body) {
        GolemTransport.Backend before = GolemTransport.requested();
        try {
            for (GolemTransport.Backend backend : GolemTransport.Backend.values()) {
                GolemTransport.requested(backend);
                body.accept(backend);
            }
        } finally {
            GolemTransport.requested(before);
        }
    }

    /**
     * A respawn hands the connection to a new player object with the same UUID, and the client rebuilds the block
     * entities of the chunks it is sent again, so the new object must be sent the held wire.
     */
    public static void respawnedPlayer(GameTestHelper helper) {
        onEachBackend(backend -> respawnedPlayer(helper, backend));
        helper.succeed();
    }

    private static void respawnedPlayer(GameTestHelper helper, GolemTransport.Backend backend) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(BlockPos.ZERO).offset(1 << 16, 0, -(1 << 16));
        try (GameTestHelpers.MockServerPlayer first = GameTestHelpers.mockServerPlayer(helper)) {
            GolemSync.stateWatchers(level, pos, List.of(first.player()));
            drain(first);
            publish(level, pos, (byte) 1);
            helper.assertTrue(sent(first) == 1, "The watcher present at publish must be sent to" + on(backend));

            ServerPlayer respawned = GameTestHelpers.detachedServerPlayer(helper, first.player().getGameProfile());
            respawned.connection = first.player().connection;
            GolemSync.stateWatchers(level, pos, List.of(respawned));
            GolemSync.pumpNow();
            helper.assertTrue(sent(first) == 1,
                    "A respawned player (same UUID, new player object) must be sent the state again" + on(backend));
            GolemSync.pumpNow();
            helper.assertTrue(sent(first) == 0, "and only once" + on(backend));
        } finally {
            GolemSync.clearStatedWatchers(level, pos);
            GolemSync.retract(level, pos);
        }
    }

    /**
     * Healing, reconciliation and eviction, driven from a stated watcher set. No block is placed: the
     * table is keyed by position and does not care whether one is there, and staying out of the plot
     * grid keeps the stated chunk private to this test.
     */
    public static void replicationContract(GameTestHelper helper) {
        onEachBackend(backend -> replicationContract(helper, backend));
        helper.succeed();
    }

    private static void replicationContract(GameTestHelper helper, GolemTransport.Backend backend) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(BlockPos.ZERO).offset(1 << 16, 0, 1 << 16);
        try (GameTestHelpers.MockServerPlayer first = GameTestHelpers.mockServerPlayer(helper);
                GameTestHelpers.MockServerPlayer second = GameTestHelpers.mockServerPlayer(helper)) {

            GolemSync.stateWatchers(level, pos, List.of(first.player()));
            drain(first, second);

            publish(level, pos, (byte) 1);
            helper.assertTrue(GolemSync.isPublished(level, pos), "A publish must be recorded" + on(backend));
            helper.assertTrue(sent(first) == 1, "The watcher present at publish must be sent to" + on(backend));
            helper.assertTrue(sent(second) == 0, "A player who is not watching must not be sent to" + on(backend));

            GolemSync.stateWatchers(level, pos, List.of(first.player(), second.player()));
            GolemSync.pumpNow();
            helper.assertTrue(sent(second) == 1,
                    "A player arriving after the publish must be healed with the last wire" + on(backend));
            helper.assertTrue(sent(first) == 0,
                    "A player already holding the state must not be sent it again" + on(backend));

            GolemSync.pumpNow();
            GolemSync.pumpNow();
            helper.assertTrue(sent(first) == 0 && sent(second) == 0,
                    "A steady watcher set must produce no further traffic" + on(backend));

            GolemSync.stateWatchers(level, pos, List.of(first.player()));
            GolemSync.pumpNow();
            helper.assertTrue(GolemSync.markedCount(level, pos) == 1,
                    "A departed player's mark must be dropped, or the mark set grows without bound" + on(backend));

            GolemSync.stateWatchers(level, pos, List.of(first.player(), second.player()));
            GolemSync.pumpNow();
            helper.assertTrue(sent(second) == 1,
                    "A player who left and came back must be sent the state again" + on(backend));

            GolemSync.stateWatchers(level, pos, List.of());
            GolemSync.pumpNow();
            helper.assertTrue(GolemSync.markedCount(level, pos) == 0,
                    "An unwatched entry must hold no marks" + on(backend));

            GolemSync.retract(level, pos);
            helper.assertFalse(GolemSync.isPublished(level, pos),
                    "Retraction must drop the entry, or the table grows for the server's life" + on(backend));
        } finally {
            GolemSync.clearStatedWatchers(level, pos);
            GolemSync.retract(level, pos);
        }
    }

    /**
     * That {@code networkPackNT} is actually on the engine: shut gate means nothing serialised, open
     * gate means one packet on the wire, and an unchanged payload still reaches a newcomer.
     */
    public static void machineWiring(GameTestHelper helper) {
        onEachBackend(backend -> machineWiring(helper, backend));
        helper.succeed();
    }

    private static void machineWiring(GameTestHelper helper, GolemTransport.Backend backend) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        try (GameTestHelpers.MockServerPlayer watcher = GameTestHelpers.mockServerPlayer(helper);
                GameTestHelpers.MockServerPlayer newcomer = GameTestHelpers.mockServerPlayer(helper)) {

            boolean tracked = !level.getChunkSource().chunkMap
                    .getPlayers(level.getChunkAt(pos).getPos(), false).isEmpty();
            helper.assertTrue(GolemSync.isWatched(level, pos) == tracked,
                    "With nothing stated, the gate must answer exactly what the chunk map answers" + on(backend));
            helper.assertTrue(GolemSync.isWatched(level, pos) == tracked,
                    "The per-tick memo must not change the answer on a second ask" + on(backend));

            TileEntityLoadedBase machine = placeBattery(helper, pos);

            GolemSync.stateWatchers(level, pos, List.of());
            machine.networkPackNT();
            helper.assertFalse(GolemSync.isPublished(level, pos),
                    "An unwatched machine must not publish, so it never serialised either" + on(backend));

            GolemSync.stateWatchers(level, pos, List.of(watcher.player()));
            drain(watcher, newcomer);
            machine.networkPackNT();
            helper.assertTrue(GolemSync.isPublished(level, pos),
                    "A watched machine must leave its wire in the table" + on(backend));
            helper.assertTrue(sent(watcher) == 1,
                    "One publish must put exactly one sync packet on the watcher's wire" + on(backend));

            machine.networkPackNT();
            helper.assertTrue(sent(watcher) == 0, "An unchanged payload must not go out twice" + on(backend));

            GolemSync.stateWatchers(level, pos, List.of(watcher.player(), newcomer.player()));
            machine.networkPackNT();
            GolemSync.pumpNow();
            helper.assertTrue(sent(newcomer) == 1,
                    "State that stopped changing must still reach a player who arrives later" + on(backend));

            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            helper.assertFalse(GolemSync.isPublished(level, pos),
                    "Breaking the block must drop its entry" + on(backend));
        } finally {
            GolemSync.clearStatedWatchers(level, pos);
            GolemSync.retract(level, pos);
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
    }

    /**
     * The two backends must be indistinguishable from the client's side. The safe one hands the
     * channel an encoded packet and the accelerated one hands it finished bytes, so the assertion is
     * that both carry a payload equal to the one sent (decoded, for the accelerated case, by the
     * same codec the client decodes with).
     */
    public static void backendsDeliverTheSamePayload(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(BlockPos.ZERO).offset(3 << 16, 0, 3 << 16);
        BlockEntitySyncPayload sent = new BlockEntitySyncPayload(pos, BlockEntityType.CHEST, new byte[] {7, 11, -3, 0, 42});
        GolemTransport.Backend before = GolemTransport.requested();
        try (GameTestHelpers.MockServerPlayer watcher = GameTestHelpers.mockServerPlayer(helper)) {
            GolemSync.stateWatchers(level, pos, List.of(watcher.player()));

            GolemTransport.requested(GolemTransport.Backend.SAFE);
            drain(watcher);
            GolemSync.publish(level, pos, BlockEntitySyncPayload.CODEC, sent);
            GameTestHelpers.Outbound safe = watcher.drainOutbound();
            helper.assertTrue(GameTestHelpers.golemPayloads(safe, SYNC_CHANNEL) == 1,
                    "The safe backend must put exactly one payload on the wire");

            GolemSync.retract(level, pos);
            GolemTransport.requested(GolemTransport.Backend.ACCELERATED);
            helper.assertTrue(GolemTransport.effective() == GolemTransport.Backend.ACCELERATED,
                    "This node must be able to accelerate, or this comparison proves nothing");
            drain(watcher);
            GolemSync.publish(level, pos, BlockEntitySyncPayload.CODEC, sent);
            GameTestHelpers.Outbound fast = watcher.drainOutbound();
            helper.assertTrue(GameTestHelpers.golemPayloads(fast, SYNC_CHANNEL) == 1,
                    "The accelerated backend must put exactly one payload on the wire");
            helper.assertTrue(fast.wires().size() == 1,
                    "The accelerated backend must write finished bytes, not an encoded packet");

            BlockEntitySyncPayload decoded =
                    GameTestHelpers.decodeWire(fast.wires().get(0), BlockEntitySyncPayload.CODEC);
            helper.assertTrue(decoded.pos().equals(sent.pos()),
                    "The accelerated frame must decode to the position that was sent");
            helper.assertTrue(decoded.blockEntityType() == sent.blockEntityType(),
                    "The accelerated frame must decode to the block entity type that was sent");
            helper.assertTrue(Arrays.equals(decoded.data(), sent.data()),
                    "The accelerated frame must decode to the bytes that were sent");
            helper.succeed();
        } finally {
            GolemTransport.requested(before);
            GolemSync.clearStatedWatchers(level, pos);
            GolemSync.retract(level, pos);
        }
    }

    /**
     * Acceleration is optional, but on these nodes it is meant to be on. If the packet id cannot be
     * read or a mixin did not land, everything still works by the safe path and every other test here
     * still passes, which is exactly why this has to be asserted separately rather than inferred.
     */
    public static void accelerationIsAvailable(GameTestHelper helper) {
        helper.assertTrue(GolemWire.available(),
                "The custom-payload packet id must be readable on this node");
        helper.assertTrue(GolemWire.packetId() >= 0, "The probed packet id must be a real id");
        helper.assertTrue(GolemTransport.requested() == GolemTransport.Backend.ACCELERATED,
                "Acceleration must be the default");
        helper.assertTrue(GolemTransport.effective() == GolemTransport.Backend.ACCELERATED,
                "The default must actually be in force, not silently degraded");
        try (GameTestHelpers.MockServerPlayer player = GameTestHelpers.mockServerPlayer(helper)) {
            helper.assertTrue(GolemWire.channelOf(player.player()) != null,
                    "The channel mixins must resolve a player's channel, or nothing can be accelerated");
        }
        helper.succeed();
    }

    /**
     * A replay to someone who has just come into view may wait for the end of the tick; a state change
     * may not. Batching is what turns one player's arrival into one wake-up instead of one per sender,
     * so it matters that the batched write really is still queued when the pump returns.
     */
    public static void batchedSendWaitsForTickEnd(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(BlockPos.ZERO).offset(5 << 16, 0, 5 << 16);
        GolemTransport.Backend before = GolemTransport.requested();
        try (GameTestHelpers.MockServerPlayer first = GameTestHelpers.mockServerPlayer(helper);
                GameTestHelpers.MockServerPlayer second = GameTestHelpers.mockServerPlayer(helper)) {
            GolemTransport.requested(GolemTransport.Backend.ACCELERATED);
            GolemSync.stateWatchers(level, pos, List.of(first.player()));
            drain(first, second);

            publish(level, pos, (byte) 9);
            helper.assertTrue(sent(first) == 1,
                    "A state change must go out at once, not wait for the end of the tick");

            GolemSync.stateWatchers(level, pos, List.of(first.player(), second.player()));
            GolemSync.pumpHealOnly();
            helper.assertTrue(sent(second) == 0, "A heal must still be queued before the tick ends");

            GolemTransport.endTick();
            helper.assertTrue(sent(second) == 1, "The end of the tick must flush what was queued");
            helper.succeed();
        } finally {
            GolemTransport.requested(before);
            GolemSync.clearStatedWatchers(level, pos);
            GolemSync.retract(level, pos);
        }
    }

    /**
     * Turning acceleration off must change nothing a player can see. This is the whole basis for
     * shipping a bytecode-assisted transport on by default: the fallback is a supported path, not a
     * theoretical one.
     */
    public static void fallsBackWhenUnaccelerated(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(BlockPos.ZERO).offset(7 << 16, 0, 7 << 16);
        GolemTransport.Backend before = GolemTransport.requested();
        try (GameTestHelpers.MockServerPlayer watcher = GameTestHelpers.mockServerPlayer(helper)) {
            GolemTransport.requested(GolemTransport.Backend.SAFE);
            helper.assertTrue(GolemTransport.effective() == GolemTransport.Backend.SAFE,
                    "Asking for the safe backend must get the safe backend");

            GolemSync.stateWatchers(level, pos, List.of(watcher.player()));
            drain(watcher);
            publish(level, pos, (byte) 4);
            GameTestHelpers.Outbound outbound = watcher.drainOutbound();
            helper.assertTrue(GameTestHelpers.golemPayloads(outbound, SYNC_CHANNEL) == 1,
                    "The safe backend must still deliver");
            helper.assertTrue(outbound.wires().isEmpty(),
                    "The safe backend must not be writing raw wire buffers");
            helper.succeed();
        } finally {
            GolemTransport.requested(before);
            GolemSync.clearStatedWatchers(level, pos);
            GolemSync.retract(level, pos);
        }
    }

    /**
     * An off-thread handler must run wherever it is called, at once, and must need nothing from the
     * game thread. Driving it from a foreign thread proves the second half: a handler that
     * depended on the server thread would pass when tested from the server thread and fail in
     * production, where it runs on Netty's.
     */
    public static void offThreadHandlerContract(GameTestHelper helper) {
        helper.assertTrue(GolemNetwork.offThread(NetworkProbePayload.CODEC),
                "The probe channel must be marked off-thread");
        helper.assertFalse(GolemNetwork.offThread(BlockEntitySyncPayload.CODEC),
                "Block entity sync touches the level and must stay on the game thread");

        long nonce = System.nanoTime();
        UUID sender = UUID.randomUUID();
        long before = NetworkProbePayload.receivedCount();
        Thread caller = new Thread(() ->
                NetworkProbePayload.received(new NetworkProbePayload(nonce, 0L), sender), "golem-probe-test");
        try {
            caller.start();
            caller.join(5_000);
            helper.assertFalse(caller.isAlive(),
                    "An off-thread handler must complete without the game thread ever ticking");
            helper.assertTrue(sender.equals(NetworkProbePayload.senderOf(nonce)),
                    "The handler must have recorded the sender it was given");
            helper.assertTrue(NetworkProbePayload.receivedCount() > before,
                    "The handler must actually have run");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        } finally {
            NetworkProbePayload.forget(nonce);
        }
        helper.succeed();
    }

    /**
     * Pairing a channel with the wrong kind of handler is refused at registration. An off-thread dispatch
     * has no context to give, so a handler expecting one would be called with null and dropped silently
     * by the null guard.
     */
    public static void offThreadPairingIsEnforced(GameTestHelper helper) {
        boolean refused = false;
        try {
            GolemNetwork.registerPlayToServer(NetworkProbePayload.CODEC, (payload, player) -> {});
        } catch (IllegalArgumentException expected) {
            refused = true;
        }
        helper.assertTrue(refused,
                "A channel declared off-thread must refuse a game-thread handler");

        boolean refusedTheOtherWay = false;
        try {
            GolemNetwork.registerPlayToClientOffThread(BlockEntitySyncPayload.CODEC, payload -> {});
        } catch (IllegalArgumentException expected) {
            refusedTheOtherWay = true;
        }
        helper.assertTrue(refusedTheOtherWay,
                "A channel not declared off-thread must refuse an off-thread handler");
        helper.succeed();
    }

    private static String on(GolemTransport.Backend backend) {
        return " [" + backend + " backend]";
    }

    private static void publish(ServerLevel level, BlockPos pos, byte marker) {
        GolemSync.publish(level, pos, BlockEntitySyncPayload.CODEC,
                new BlockEntitySyncPayload(pos, BlockEntityType.CHEST, new byte[] {marker}));
    }

    private static TileEntityLoadedBase placeBattery(GameTestHelper helper, BlockPos pos) {
        helper.getLevel().setBlockAndUpdate(pos,
                ModMachineBlocks.machine_battery.get().defaultBlockState());
        if (!(helper.getLevel().getBlockEntity(pos) instanceof TileEntityLoadedBase machine)) {
            throw new IllegalStateException("machine_battery placed no block entity at " + pos);
        }
        return machine;
    }

    private static void drain(GameTestHelpers.MockServerPlayer... players) {
        for (GameTestHelpers.MockServerPlayer player : players) player.outboundPackets();
    }

    private static int sent(GameTestHelpers.MockServerPlayer player) {
        return GameTestHelpers.golemPayloads(player.drainOutbound(), SYNC_CHANNEL);
    }
}
