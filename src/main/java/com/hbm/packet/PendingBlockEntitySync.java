package com.hbm.packet;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jspecify.annotations.Nullable;

/**
 * Client-side hold for {@link BlockEntitySyncPayload}s that arrive before their block entity: a payload published in
 * the tick a block is placed, or to a player whose chunk is still queued, overtakes the block update or chunk that
 * creates the block entity. The sender skips an unchanged payload afterwards, so a dropped one would leave the client
 * without that state until it changes again; the block entity takes the held payload when it is created instead.
 * Only a block entity of the writer's type takes it; entries the client never builds that block entity for expire.
 */
public final class PendingBlockEntitySync {

    /** Ticks a payload waits for its block entity, longer than any chunk send queue in practice. */
    private static final long EXPIRY = 200L;

    private record Held(BlockEntityType<?> type, byte[] data, long tick) {}

    private static final Map<Level, Long2ObjectOpenHashMap<Held>> HELD = new WeakHashMap<>();

    private PendingBlockEntitySync() {}

    static void hold(Level level, BlockPos pos, BlockEntityType<?> type, byte[] data) {
        Long2ObjectOpenHashMap<Held> held = HELD.computeIfAbsent(level, key -> new Long2ObjectOpenHashMap<>());
        long now = level.getGameTime();
        held.values().removeIf(entry -> now - entry.tick() > EXPIRY);
        held.put(pos.asLong(), new Held(type, data, now));
    }

    /** The payload held for the block entity of {@code type} created at {@code pos}, if one arrived first. */
    public static byte @Nullable [] take(Level level, BlockPos pos, BlockEntityType<?> type) {
        Long2ObjectOpenHashMap<Held> held = HELD.get(level);
        if (held == null) return null;
        Held entry = held.remove(pos.asLong());
        return entry == null || entry.type() != type || level.getGameTime() - entry.tick() > EXPIRY ? null : entry.data();
    }
}
