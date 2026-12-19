package com.hbm.lib;

import com.hbm.Constants;
import com.hbm.util.BobMathUtil;
import dev.golem.core.Ids;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.Identifier;
import java.text.DecimalFormat;
import net.minecraft.world.phys.Vec3;

/**
 * HBM utility constants/helpers: the directional aliases used by the energy/fluid networks, and the
 * ported 1.12.2 {@code Library} methods.
 */
public final class Library {

    /** {@code hbm:<path>}; the ntm-next spelling kept by the copied entity classes. */
    public static Identifier id(String path) {
        return Ids.of(Constants.MOD_ID, path);
    }

    /**
     * A reference an addon may write with its own namespace: {@code "ns:path"} as given, a bare {@code "path"} in
     * {@code hbm} (the form every HBM table already uses). {@link dev.golem.core.Ids#parse} would put a bare path in
     * {@code minecraft} instead, which is why HBM's lookups that also take addon ids go through this.
     */
    public static Identifier parseId(String ref) {
        return parseId(ref, "", "");
    }

    /** {@link #parseId(String)} with {@code prefix} and {@code suffix} around the path (asset paths, e.g. textures). */
    public static Identifier parseId(String ref, String prefix, String suffix) {
        int colon = ref.indexOf(':');
        String namespace = colon < 0 ? Constants.MOD_ID : ref.substring(0, colon);
        String path = colon < 0 ? ref : ref.substring(colon + 1);
        return Ids.of(namespace, prefix + path + suffix);
    }


    private Library() {}

    /**
     * Abbreviated number for GUIs. 1.7 has no {@code Library.getShortNumber}; every 1.7 GUI calls
     * {@code BobMathUtil.getShortNumber} ({@code 1500000 -> "1.5M"}), so this delegates to it. The former body was
     * 1.12.2's two-decimal {@code DecimalFormat} ({@code "1.50M"}).
     */
    public static String getShortNumber(long value) {
        return BobMathUtil.getShortNumber(value);
    }

    private static final DecimalFormat PERCENT_FORMAT = new DecimalFormat("0.##");

    /** A red to green progress colour (RGB int, no blue), ported from 1.12.2 {@code Library.getColorProgress}. */
    public static int getColorProgress(double fraction) {
        int r = (int) (255 * Math.min(1, fraction * -2 + 2));
        int g = (int) (255 * Math.min(1, fraction * 2));
        return 65536 * r + 256 * g;
    }

    /** A 2-decimal percentage string for a 0..1 fraction (e.g. {@code 0.5 -> "50"}). */
    public static String getPercentage(double fraction) {
        return PERCENT_FORMAT.format(fraction * 100D);
    }

    public static final ForgeDirection POS_X = ForgeDirection.EAST;
    public static final ForgeDirection NEG_X = ForgeDirection.WEST;
    public static final ForgeDirection POS_Y = ForgeDirection.UP;
    public static final ForgeDirection NEG_Y = ForgeDirection.DOWN;
    public static final ForgeDirection POS_Z = ForgeDirection.SOUTH;
    public static final ForgeDirection NEG_Z = ForgeDirection.NORTH;

    /** FNV-1a 64-bit hash over a byte array; used to dedupe identical per-tick sync packets. */
    public static long fnv1a64(byte[] data) {
        long hash = 0xcbf29ce484222325L;
        for (byte b : data) {
            hash ^= (b & 0xFFL);
            hash *= 0x100000001b3L;
        }
        return hash;
    }
    /** ntm-next: the integer block columns along {@code vec0} from (x,y,z), with the step index as the 4th slot. */
    public static List<int[]> getBlockPosInPath(int x, int y, int z, int length, Vec3 vec0) {
        List<int[]> list = new ArrayList<>();
        for (int i = 0; i <= length; i++) {
            list.add(new int[]{(int) (x + (vec0.x * i)), y, (int) (z + (vec0.z * i)), i});
        }
        return list;
    }
}
