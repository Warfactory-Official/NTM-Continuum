package com.hbm.blocks.generic;

import com.hbm.blocks.machine.storage.BlockCrateSupply;
import com.hbm.itempool.ItemPool;
import com.hbm.itempool.ItemPools;
import com.hbm.sound.ModSounds;
import dev.golem.core.world.CompatBlock;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.7 {@code BlockCrate}: the supply, weapon, hazmat (lead), machine (metal) and red loot crates. A gravity
 * block (the old class extended {@code BlockFalling}); a crowbar spills its loot and breaks it with the
 * crate-break sound; mining it just drops the crate.
 *
 * <p>Each kind draws from its {@code POOL_CRATE_*} item pool.
 */
public class BlockCrate extends CompatBlock {

    public enum Kind { SUPPLY, WEAPON, LEAD, METAL, RED }

    protected final Kind kind;

    public BlockCrate(Properties properties, Kind kind) {
        super(properties);
        this.kind = kind;
    }

    // BlockFalling, spelt out: vanilla's FallingBlock has no interaction hook this port can reach

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        level.scheduleTick(pos, this, 2);
    }

    @Override
    protected void onNeighborChanged(BlockState state, Level level, BlockPos pos, Block neighbourBlock, boolean movedByPiston) {
        level.scheduleTick(pos, this, 2);
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (FallingBlock.isFree(level.getBlockState(pos.below())) && pos.getY() > level.getMinY()) {
            FallingBlockEntity.fall(level, pos, state);
        }
    }

    @Override
    protected InteractionResult onUseItem(BlockState state, Level level, BlockPos pos, Player player,
                                          InteractionHand hand, ItemStack held, BlockHitResult hit) {
        if (!held.is(BlockCrateSupply.CROWBAR)) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (!level.isClientSide()) {
            dropItems(level, pos);
            level.destroyBlock(pos, false);
            level.playSound(null, pos, ModSounds.CRATE_BREAK.get(), SoundSource.BLOCKS, 0.5F, 1.0F);
        }
        return InteractionResult.SUCCESS;
    }

    protected String pool() {
        return switch (kind) {
            case SUPPLY -> ItemPools.POOL_CRATE_SUPPLY;
            case WEAPON -> ItemPools.POOL_CRATE_WEAPON;
            case LEAD -> ItemPools.POOL_CRATE_HAZARD;
            case METAL -> ItemPools.POOL_CRATE_MACHINE;
            case RED -> ItemPools.POOL_CRATE_RED;
        };
    }

    public void dropItems(Level level, BlockPos pos) {
        RandomSource rand = level.getRandom();
        int num = rand.nextInt(3) + 3;
        if (kind == Kind.WEAPON) {
            num = 1 + rand.nextInt(2);
            if (rand.nextInt(100) == 34) num = 25;
        }
        if (kind == Kind.RED) num = 3;
        List<ItemStack> list = new ArrayList<>();
        for (int i = 0; i < num; i++) list.add(ItemPool.getStack(pool(), rand));
        for (ItemStack item : list) {
            if (!item.isEmpty()) Block.popResource(level, pos, item);
        }
    }
}
