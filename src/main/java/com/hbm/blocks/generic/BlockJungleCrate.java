package com.hbm.blocks.generic;

import com.hbm.itempool.ItemPool;
import com.hbm.itempool.ItemPools;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;

import java.util.ArrayList;
import java.util.List;

/** 1.7 {@code BlockJungleCrate} ("Enargite Crate"): breaks into two or more draws from {@code POOL_CRATE_JUNGLE}. */
public class BlockJungleCrate extends Block {

    public BlockJungleCrate(Properties properties) {
        super(properties);
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        // 1.7 harvestBlock checks silk touch before getDrops, and this is a plain cube without a tile entity, so silk touch keeps the crate.
        if (OreDrops.silkTouch(params)) return List.of(new ItemStack(this));
        RandomSource rand = params.getLevel().getRandom();
        List<ItemStack> ret = new ArrayList<>();
        int num = 2 + rand.nextInt(3 + OreDrops.fortune(params));
        for (int i = 0; i < num; i++) ret.add(ItemPool.getStack(ItemPools.POOL_CRATE_JUNGLE, rand));
        ret.removeIf(ItemStack::isEmpty);
        return ret;
    }
}
