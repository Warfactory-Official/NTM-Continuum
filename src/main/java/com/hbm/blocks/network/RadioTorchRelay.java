package com.hbm.blocks.network;

import com.hbm.interfaces.ILookOverlay;
import com.hbm.tileentity.network.TileEntityRadioTorchRelay;
import dev.golem.core.world.Compat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/** 1.7 {@code RadioTorchRelay}: the calculation relay, placeable on solid faces and full blocks only. */
public final class RadioTorchRelay extends RadioTorchBase {

    public RadioTorchRelay(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TileEntityRadioTorchRelay(pos, state);
    }

    @Override
    protected boolean canAttachTo(LevelReader level, BlockPos supportPos, BlockState support, Direction facing) {
        return support.isFaceSturdy(level, supportPos, facing)
                || (Compat.isSolidRender(support, level, supportPos) && !support.isAir());
    }

    @Override
    public ILookOverlay.Data getLookOverlay(Level level, BlockPos pos, Player player) {
        if (!(level.getBlockEntity(pos) instanceof TileEntityRadioTorchRelay radio)) return null;

        List<String> lines = new ArrayList<>();
        if (radio.channel != null && !radio.channel.isEmpty()) lines.add("&[5636095&]Freq: " + radio.channel);
        lines.add("&[16733525&]Signal: " + radio.lastState);
        return new ILookOverlay.Data(getName().getString(), 0xffff00, 0x404000, lines);
    }
}
