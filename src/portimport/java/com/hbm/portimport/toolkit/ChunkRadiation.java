package com.hbm.portimport.toolkit;

import com.hbm.handler.radiation.RadiationSystemNT;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * A port's one radiation value per chunk or section, written into every pocket Continuum keeps there. Setting each block
 * reaches every pocket a rad-resistant wall splits off; walls themselves hold none.
 */
public final class ChunkRadiation {
    private ChunkRadiation() {}

    /** Every section of the chunk, loading it first. {@code atLeast} keeps a pocket that already holds more. */
    public static void chunk(ServerLevel level, int cx, int cz, double value, boolean atLeast) {
        level.getChunk(cx, cz);
        for (int s = level.getMinSection(); s < level.getMaxSection(); s++) section(level, cx, s, cz, value, atLeast);
    }

    /** One section; the chunk must be loaded. */
    public static void section(ServerLevel level, int cx, int sy, int cz, double value, boolean atLeast) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    pos.set((cx << 4) + x, (sy << 4) + y, (cz << 4) + z);
                    if (atLeast && RadiationSystemNT.getRadForCoord(level, pos) >= value) continue;
                    RadiationSystemNT.setRadForCoord(level, pos, value);
                }
            }
        }
    }
}
