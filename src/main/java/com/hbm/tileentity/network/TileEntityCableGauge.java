package com.hbm.tileentity.network;

import com.hbm.api.energymk2.CableData;
import com.hbm.api.energymk2.IEnergyConductorMK2;
import com.hbm.api.energymk2.PowerGraph;
import com.hbm.api.energymk2.PowerGraphProvider;
import com.hbm.api.redstoneoverradio.IRORValueProvider;
import com.hbm.capability.MachineCaps;
import com.hbm.tileentity.TileEntityLoadedBase;
import com.hbm.uninos.graph.FlowMeter;
import com.hbm.uninos.graph.LevelNodeGraph;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import com.hbm.blocks.network.BlockCableGauge;
import com.hbm.tileentity.ModEnergyNetBlockEntities;

/**
 * 1.7's {@code BlockCableGauge.TileEntityCableGauge}: a cable that reads its net's energy tracker -- the
 * HE the last round delivered -- and keeps a one-second total for the look overlay and Redstone-over-Radio.
 */
public class TileEntityCableGauge extends TileEntityLoadedBase implements IEnergyConductorMK2, IRORValueProvider, FlowMeter {

    public long deltaTick = 0;
    protected long deltaSecond = 0;
    public long deltaLastSecond = 0;

    public TileEntityCableGauge(BlockPos pos, BlockState state) {
        super(ModEnergyNetBlockEntities.CABLE_GAUGE.get(), pos, state);
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        if (level instanceof ServerLevel server) {
            LevelNodeGraph<CableData> graph = PowerGraph.get(server);
            long key = getBlockPos().asLong();
            graph.addMeter(key, this);
            if (!graph.containsCell(key)) {
                graph.addNode(key, PowerGraphProvider.INSTANCE.createData(getBlockState()), MachineCaps.FACE_MASK_ALL);
            }
        }
    }

    @Override
    public void metered(long moved, long gameTime) {
        deltaTick = moved;
        if (gameTime % 20 == 0) {
            deltaLastSecond = deltaSecond;
            deltaSecond = 0;
        }
        deltaSecond += moved;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, TileEntityCableGauge gauge) {
        if (level.isClientSide()) return;
        gauge.networkPackNT();
    }

    @Override
    public void serialize(RegistryFriendlyByteBuf buf) {
        buf.writeLong(deltaTick);
        buf.writeLong(deltaLastSecond);
    }

    @Override
    public void deserialize(RegistryFriendlyByteBuf buf) {
        deltaTick = Math.max(buf.readLong(), 0);
        deltaLastSecond = Math.max(buf.readLong(), 0);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level instanceof ServerLevel server) PowerGraph.get(server).removeMeter(getBlockPos().asLong(), this);
        PowerGraph.dropCells(this, getBlockPos());
    }

    @Override
    public String[] getFunctionInfo() {
        return new String[]{PREFIX_VALUE + "deltatick", PREFIX_VALUE + "deltasecond"};
    }

    @Override
    public String provideRORValue(String name) {
        if ((PREFIX_VALUE + "deltatick").equals(name)) return "" + deltaTick;
        if ((PREFIX_VALUE + "deltasecond").equals(name)) return "" + deltaLastSecond;
        return null;
    }
}
