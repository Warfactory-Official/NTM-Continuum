package com.hbm.blocks.generic;

import com.hbm.blocks.machine.storage.BlockCrateSupply;
import com.hbm.itempool.ItemPool;
import com.hbm.itempool.ItemPools;
import com.hbm.sound.ModSounds;
import dev.golem.core.world.CompatBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayList;

/**
 * 1.7 {@code BlockAmmoCrate} ("Starmetal Crate"): a crowbar spills four to six draws from {@code POOL_CRATE_AMMO} and
 * breaks the crate.
 */
public class BlockAmmoCrate extends CompatBlock {

    public BlockAmmoCrate(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult onUseItem(BlockState state, Level level, BlockPos pos, Player player,
                                          InteractionHand hand, ItemStack held, BlockHitResult hit) {
        if (!held.is(BlockCrateSupply.CROWBAR)) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (!level.isClientSide()) {
            for (ItemStack stack : getContents(level.getRandom())) {
                if (!stack.isEmpty()) Block.popResource(level, pos, stack);
            }
            level.destroyBlock(pos, false);
            level.playSound(null, pos, ModSounds.CRATE_BREAK.get(), SoundSource.BLOCKS, 0.5F, 1.0F);
        }
        return InteractionResult.SUCCESS;
    }

    public ArrayList<ItemStack> getContents(RandomSource rand) {
        ArrayList<ItemStack> ret = new ArrayList<>();
        int num = 4 + rand.nextInt(3);
        for (int i = 0; i < num; i++) ret.add(ItemPool.getStack(ItemPools.POOL_CRATE_AMMO, rand));
        return ret;
    }
}
