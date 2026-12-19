package com.hbm.tileentity;

import com.hbm.lib.Library;
import com.hbm.packet.BlockEntitySyncPayload;
import com.hbm.packet.HbmPackets;
import com.hbm.packet.PendingBlockEntitySync;
import com.hbm.util.Owners;
import dev.golem.core.data.CompatBlockEntity;
import dev.golem.core.data.DataIn;
import dev.golem.core.data.DataOut;
import dev.golem.core.net.GolemBuffers;
import dev.golem.core.net.GolemSync;
import dev.golem.core.world.Protection;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

public class TileEntityLoadedBase extends CompatBlockEntity implements IBufPacketReceiver, Owners.Placed {

    public boolean isLoaded = true;
    public boolean muffled = false;
    private @Nullable UUID placerId;
    private Protection.Source placerSource = Protection.Source.NONE;
    protected boolean hasDataChanged = true;
    private long lastPackedBufHash = 0L;

    private static final int SAVE_INTERVAL = 100;

    public TileEntityLoadedBase(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        if (level != null && level.isClientSide()) {
            byte[] held = PendingBlockEntitySync.take(level, worldPosition, getType());
            if (held != null) HbmPackets.applySync(level, worldPosition, this, held);
        }
    }

    public boolean isLoaded() {
        return isLoaded && !isRemoved();
    }

    public void markChanged() {
        setChanged();
    }

    public void dataChanged() {
        this.hasDataChanged = true;
    }

    public float getVolume(float baseVolume) {
        return muffled ? baseVolume * 0.1F : baseVolume;
    }

    public void setMuffled(boolean muffled) {
        this.muffled = muffled;
        dataChanged();
    }

    @Override
    public @Nullable UUID placer() {
        return placerId;
    }

    @Override
    public void setPlacer(@Nullable UUID placer) {
        this.placerId = placer;
        this.placerSource = Protection.Source.ofPlayer(placer);
        setChanged();
    }

    @Override
    public Protection.Source placerSource() {
        return placerSource;
    }

    @Override
    protected void saveData(DataOut output) {
        super.saveData(output);
        output.putBoolean("muffled", muffled);
        if (placerId != null) output.store("placer", UUIDUtil.CODEC, placerId);
    }

    @Override
    protected void loadData(DataIn input) {
        super.loadData(input);
        muffled = input.getBooleanOr("muffled", false);
        placerId = input.read("placer", UUIDUtil.CODEC).orElse(null);
        placerSource = Protection.Source.ofPlayer(placerId);
        hasDataChanged = true;
    }

    @Override
    protected boolean syncFullTagOnChunkLoad() {
        return true;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    public void networkPackNT() {
        networkPackNT(true);
    }

    protected void networkPackNT(boolean periodicSave) {
        if (level == null || level.isClientSide() || !(level instanceof ServerLevel serverLevel)) return;
        if (periodicSave && Math.floorMod(serverLevel.getGameTime() + worldPosition.hashCode(), SAVE_INTERVAL) == 0)
            setChanged();
        if (!GolemSync.isWatched(serverLevel, worldPosition)) return;

        byte[] data = compilePayload();
        long hash = Library.fnv1a64(data);
        if (hash == lastPackedBufHash) return;
        lastPackedBufHash = hash;

        GolemSync.publish(serverLevel, worldPosition, BlockEntitySyncPayload.CODEC,
                new BlockEntitySyncPayload(worldPosition, getType(), data));
    }

    public void networkPackMK2() {
        if (level == null || level.isClientSide() || !(level instanceof ServerLevel serverLevel)) return;
        if (!hasDataChanged) return;
        setChanged();
        if (!GolemSync.isWatched(serverLevel, worldPosition)) return;

        byte[] data = compilePayload();
        GolemSync.publish(serverLevel, worldPosition, BlockEntitySyncPayload.CODEC,
                new BlockEntitySyncPayload(worldPosition, getType(), data));
        hasDataChanged = false;
    }

    @Override
    public void setRemoved() {
        releaseSync();
        super.setRemoved();
    }

    public void releaseSync() {
        if (level instanceof ServerLevel serverLevel) GolemSync.retract(serverLevel, worldPosition);
    }

    protected void writeMuffled(ByteBuf output) { output.writeBoolean(muffled); }
    protected void readMuffled(ByteBuf input) { muffled = input.readBoolean(); }

    private byte[] compilePayload() {
        var buf = GolemBuffers.wrap(Unpooled.buffer(), level);
        try {
            serialize(buf);
            byte[] data = new byte[buf.readableBytes()];
            buf.readBytes(data);
            return data;
        } finally {
            buf.release();
        }
    }

    @Override
    public void serialize(RegistryFriendlyByteBuf buf) {
        writeMuffled(buf);
    }

    @Override
    public void deserialize(RegistryFriendlyByteBuf buf) {
        readMuffled(buf);
    }
}
