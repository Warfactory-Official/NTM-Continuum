package com.hbm.blocks.machine;

import com.hbm.blocks.multiblock.BlockMultiblockMachine;
import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.blocks.multiblock.MultiblockHandlerXR;
import com.hbm.interfaces.ILookOverlay;
import com.hbm.items.ISatChip;
import com.hbm.lib.ForgeDirection;
import com.hbm.sound.ModSounds;
import com.hbm.tileentity.ModBlockEntities;
import com.hbm.tileentity.machine.TileEntityMachineSatLink;
import dev.golem.core.world.Compat;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** The sat link dish. A satellite chip held against it sets which frequency the dish listens on. */
public class MachineSatLink extends BlockMultiblockMachine implements ILookOverlay {

    /** Its blockstate model is a full cube, so only the renderer may draw it. */
    @Override public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    public MachineSatLink(Properties properties) {
        super(properties);
    }

    @Override
    protected BlockEntity createCoreBlockEntity(BlockPos pos, BlockState state) {
        return new TileEntityMachineSatLink(pos, state);
    }

    @Override
    public int[] getDimensions() {
        return new int[]{6, 0, 1, 0, 1, 0};
    }

    @Override
    public int getOffset() {
        return 0;
    }

    @Override
    protected InteractionResult onUseItem(BlockState state, Level level, BlockPos pos, Player player,
                                         InteractionHand hand, ItemStack stack,
                                         BlockHitResult hit) {
        if (!(stack.getItem() instanceof ISatChip)) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (player.isShiftKeyDown()) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        return tuneTo(level, pos, stack, player) ? InteractionResult.SUCCESS : InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    /** Retunes the dish to the frequency a chip carries. */
    public boolean tuneTo(Level level, BlockPos pos, ItemStack chip, @Nullable Player player) {
        BlockPos core = MultiblockSurface.coreOfAny(level, pos);
        if (core == null || !(level.getBlockEntity(core) instanceof TileEntityMachineSatLink link)) return false;

        link.freq = ISatChip.getFreqS(chip);
        link.setChanged();
        if (player != null) {
            Compat.systemMessage(player, Component.literal("Set frequency to " + link.freq)
                    .withStyle(ChatFormatting.YELLOW));
        }
        // 1.7 playSoundAtEntity(player, ...)
        if (player != null) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.TECH_BLEEP.get(),
                    SoundSource.PLAYERS, 1F, 1F);
        } else {
            level.playSound(null, pos, ModSounds.TECH_BLEEP.get(), SoundSource.BLOCKS, 1F, 1F);
        }
        return true;
    }

    @Override
    public ILookOverlay.Data getLookOverlay(Level level, BlockPos pos, Player player) {
        BlockPos core = MultiblockSurface.coreOfAny(level, pos);
        if (core == null || !(level.getBlockEntity(core) instanceof TileEntityMachineSatLink link)) return null;

        List<String> text = new ArrayList<>();
        text.add(Component.translatable("tile.machine_satlink.freq").getString() + ": " + link.freq);
        text.add(Component.translatable("tile.machine_satlink.connected").getString() + ": "
                + (link.connected ? "§a" + Component.translatable("tile.machine_satlink.yes").getString() : "§c" + Component.translatable("tile.machine_satlink.no").getString()));
        for (Component line : link.info) {
            if (line != null) text.add(line.getString());
        }
        return new ILookOverlay.Data(getName().getString(), 0xffff00, 0x404000, text);
    }

    @Override
    public int[][] getAllPorts(ForgeDirection dir) {
        return rotatePorts(new int[][] {
                {1, 0, 0, ForgeDirection.EAST.ordinal()},
                {1, 0, -1, ForgeDirection.EAST.ordinal()},
                {0, 0, 0, ForgeDirection.WEST.ordinal()},
                {0, 0, -1, ForgeDirection.WEST.ordinal()},
                {0, 0, 0, ForgeDirection.SOUTH.ordinal()},
                {1, 0, 0, ForgeDirection.SOUTH.ordinal()},
                {1, 0, -1, ForgeDirection.NORTH.ordinal()},
                {0, 0, -1, ForgeDirection.NORTH.ordinal()},
        }, dir);
    }
}
