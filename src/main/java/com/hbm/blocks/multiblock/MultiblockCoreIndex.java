package com.hbm.blocks.multiblock;

import com.hbm.Constants;
import com.mojang.serialization.Codec;
import dev.golem.core.world.CompatSavedData;
import dev.golem.core.platform.Lifecycle;
import dev.golem.core.world.Regions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import it.unimi.dsi.fastutil.HashCommon;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Persistent CELL -> core ownership for folded multiblocks. The original stores this beside each chunk;
 * the compatibility-safe equivalent is one level SavedData map, with the same packed-position contract.
 */
public final class MultiblockCoreIndex extends CompatSavedData<MultiblockCoreIndex> {

    private static final String ID = "hbm_multiblock_core_index";
    /** A named field keeps the pre-26.1 SavedData encoding a CompoundTag root. */
    private static final Codec<MultiblockCoreIndex> CODEC = Codec.LONG.listOf().fieldOf("entries").codec().xmap(
            MultiblockCoreIndex::fromRows, MultiblockCoreIndex::toRows);
    private static final int STRIPES = 16;
    /** Region workers read and write concurrently; each stripe is guarded by its own monitor. */
    private final Long2LongOpenHashMap[] stripes = new Long2LongOpenHashMap[STRIPES];
    /** Bumped on every change; a change landing after {@link #toRows} started keeps the index dirty. */
    private final AtomicLong mods = new AtomicLong();
    private volatile long savedMods;

    public MultiblockCoreIndex() {
        for (int i = 0; i < STRIPES; i++) {
            stripes[i] = new Long2LongOpenHashMap();
            stripes[i].defaultReturnValue(Long.MIN_VALUE);
        }
    }

    private Long2LongOpenHashMap stripe(long cell) {
        return stripes[(int) HashCommon.mix(cell) & (STRIPES - 1)];
    }

    /** Hosted: first access to the id MUST be on main, workers only hit the primed cache. */
    public static void init() {
        Lifecycle.onBeforeLevelTicks(server -> {
            if (!Regions.hosted()) return;
            for (ServerLevel level : server.getAllLevels()) get(level);
        });
    }

    public static MultiblockCoreIndex get(ServerLevel level) {
        return CompatSavedData.get(level, Constants.MOD_ID + ":" + ID, MultiblockCoreIndex::new, CODEC);
    }

    public static long lookup(ServerLevel level, BlockPos cell) {
        long key = cell.asLong();
        Long2LongOpenHashMap stripe = get(level).stripe(key);
        synchronized (stripe) {
            return stripe.get(key);
        }
    }

    public static void put(ServerLevel level, BlockPos cell, BlockPos core) {
        MultiblockCoreIndex index = get(level);
        long key = cell.asLong();
        Long2LongOpenHashMap stripe = index.stripe(key);
        synchronized (stripe) {
            stripe.put(key, core.asLong());
        }
        index.mods.incrementAndGet();
        index.setDirty();
    }

    public static void remove(ServerLevel level, BlockPos cell) {
        MultiblockCoreIndex index = get(level);
        long key = cell.asLong();
        Long2LongOpenHashMap stripe = index.stripe(key);
        long removed;
        synchronized (stripe) {
            removed = stripe.remove(key);
        }
        if (removed != Long.MIN_VALUE) {
            index.mods.incrementAndGet();
            index.setDirty();
        }
    }

    private static MultiblockCoreIndex fromRows(List<Long> rows) {
        MultiblockCoreIndex index = new MultiblockCoreIndex();
        for (int i = 0; i + 1 < rows.size(); i += 2) index.stripe(rows.get(i)).put((long) rows.get(i), (long) rows.get(i + 1));
        return index;
    }

    private List<Long> toRows() {
        savedMods = mods.get();
        List<Long> rows = new ArrayList<>();
        for (Long2LongOpenHashMap stripe : stripes) {
            synchronized (stripe) {
                stripe.long2LongEntrySet().forEach(entry -> {
                    rows.add(entry.getLongKey());
                    rows.add(entry.getLongValue());
                });
            }
        }
        return rows;
    }

    @Override
    public boolean isDirty() {
        return super.isDirty() || mods.get() != savedMods;
    }

    @Override
    protected Codec<MultiblockCoreIndex> codec() {
        return CODEC;
    }
}
