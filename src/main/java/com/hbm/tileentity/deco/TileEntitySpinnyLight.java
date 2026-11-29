package com.hbm.tileentity.deco;

import com.hbm.tileentity.ModDecoBlockEntities;
import com.hbm.util.SavedIds;
import dev.golem.core.data.CompatBlockEntity;
import dev.golem.core.data.DataIn;
import dev.golem.core.data.DataOut;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** 1.12.2 {@code TileEntitySpinnyLight}: the dye colour, and the client time the light started turning from. */
public class TileEntitySpinnyLight extends CompatBlockEntity {

    /** The client's loaded lights, for the dynamic-light provider. */
    public static final Set<TileEntitySpinnyLight> CLIENT_LIGHTS = ConcurrentHashMap.newKeySet();

    public DyeColor color = DyeColor.WHITE;
    public long timeAdded;

    public TileEntitySpinnyLight(BlockPos pos, BlockState state) {
        super(ModDecoBlockEntities.SPINNY_LIGHT.get(), pos, state);
    }

    public void setColor(DyeColor color) {
        this.color = color;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2 | 4);
    }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        if (level.isClientSide()) {
            timeAdded = level.getGameTime();
            CLIENT_LIGHTS.add(this);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        CLIENT_LIGHTS.remove(this);
    }

    @Override
    protected boolean syncFullTagOnChunkLoad() {
        return true;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveData(DataOut out) {
        SavedIds.putEnum(out, "color", color);
    }

    @Override
    protected void loadData(DataIn in) {
        color = SavedIds.getEnum(in, "color", DyeColor.WHITE);
    }
}
