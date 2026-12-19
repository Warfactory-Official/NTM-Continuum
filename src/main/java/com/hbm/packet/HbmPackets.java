package com.hbm.packet;

import com.hbm.Constants;
import com.hbm.capability.HbmLivingProps;
import com.hbm.client.particle.PlasmaBlastClient;
import com.hbm.explosion.vanillant.standard.ExplosionEffectStandard;
import com.hbm.interfaces.IControlReceiver;
import com.hbm.particle.helper.HbmEffectNT;
import com.hbm.tileentity.IBufPacketReceiver;
import dev.golem.core.data.Tags;
import dev.golem.core.net.GolemBuffers;
import dev.golem.core.net.GolemNetwork;
import dev.golem.core.net.GolemSync;
import dev.golem.core.world.Interactions;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Network payload registration and handlers for bombs, explosions, particles, and radiation sync.
 */
public final class HbmPackets {

    private HbmPackets() {}

    public static void declare() {
        GolemSync.install();
        GolemNetwork.declarePlayToClient(BlockEntitySyncPayload.CODEC);
        GolemNetwork.declarePlayToClient(EntityPropsSyncPayload.CODEC);
        GolemNetwork.registerPlayToServer(ControlEventPayload.CODEC,
                (payload, player) -> handleControl(player, payload));
        GolemNetwork.declarePlayToClient(PlasmaBlastPayload.CODEC);
        GolemNetwork.declarePlayToClient(ParticlePayload.CODEC);
        GolemNetwork.declarePlayToClient(ExplosionBlocksPayload.CODEC);
    }

    public static void registerClientHandlers() {
        GolemNetwork.registerPlayToClient(BlockEntitySyncPayload.CODEC,
                (payload, context) -> handleSync(context.level(), payload));
        GolemNetwork.registerPlayToClient(EntityPropsSyncPayload.CODEC,
                (payload, context) -> handlePropsSync(context.player(), payload));
        GolemNetwork.registerPlayToClient(PlasmaBlastPayload.CODEC,
                (payload, context) -> handlePlasmaBlast(context.level(), payload));
        GolemNetwork.registerPlayToClient(ParticlePayload.CODEC,
                (payload, context) -> handleParticle(context.level(), payload));
        GolemNetwork.registerPlayToClient(ExplosionBlocksPayload.CODEC, (payload, context) ->
                ExplosionEffectStandard.performClient(
                        context.level(), payload.x(), payload.y(), payload.z(), payload.size(), payload.blocks()));
    }

    public static void handleSync(Level level, BlockEntitySyncPayload payload) {
        if (level == null) return;
        BlockEntity be = level.getBlockEntity(payload.pos());
        if (be == null || be.getType() != payload.blockEntityType())
            PendingBlockEntitySync.hold(level, payload.pos(), payload.blockEntityType(), payload.data());
        else if (be instanceof IBufPacketReceiver receiver) applySync(level, payload.pos(), receiver, payload.data());
    }

    public static void applySync(Level level, BlockPos pos, IBufPacketReceiver receiver, byte[] data) {
        var buf = GolemBuffers.wrap(Unpooled.wrappedBuffer(data), level);
        try {
            receiver.deserialize(buf);
        } catch (Exception e) {
            Constants.LOG.warn("Failed to apply BlockEntitySyncPayload at {}: {}", pos, e.toString());
        }
    }

    public static void handleParticle(Level level, ParticlePayload payload) {
        if (level == null) return;
        HbmEffectNT effect = HbmEffectNT.byName(payload.effect());
        if (effect == null) return;
        try {
            effect.summonParticle(level, payload.x(), payload.y(), payload.z(), payload.data());
        } catch (Exception e) {
            Constants.LOG.warn("Failed to play particle effect {}: {}", payload.effect(), e.toString());
        }
    }

    public static void handlePlasmaBlast(Level level, PlasmaBlastPayload payload) {
        PlasmaBlastClient.handle(level, payload);
    }

    public static void handlePropsSync(Player player, EntityPropsSyncPayload payload) {
        handlePropsSync(player, payload.data());
    }

    public static void handlePropsSync(Player player, byte[] data) {
        if (player == null) return;
        try {
            HbmLivingProps.getData(player).deserialize(Unpooled.wrappedBuffer(data));
        } catch (Exception e) {
            Constants.LOG.warn("Failed to apply EntityPropsSyncPayload: {}", e.toString());
        }
    }

    public static void handleControl(ServerPlayer player, ControlEventPayload payload) {
        handleControl(player, payload.pos(), payload.data());
    }

    public static void handleControl(ServerPlayer player, BlockPos pos, CompoundTag data) {
        if (player == null || pos == null || data == null || data.sizeInBytes() > 16 * 1024
                || containsNestedCompound(data)) return;
        if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 24D * 24D) return;
        Level level = player.level();
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof IControlReceiver receiver && receiver.hasPermission(player)) {
            if (!Interactions.allowsUse(player, pos)) return;
            try {
                receiver.receiveControl(player, data);
                be.setChanged();
            } catch (Exception e) {
                Constants.LOG.warn("Failed to apply ControlEventPayload at {}: {}", pos, e.toString());
            }
        }
    }

    private static boolean containsNestedCompound(CompoundTag data) {
        for (String key : Tags.keys(data)) {
            if (data.get(key) instanceof CompoundTag || data.get(key) instanceof ListTag) return true;
        }
        return false;
    }
}
