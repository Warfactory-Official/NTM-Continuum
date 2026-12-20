package com.hbm.util;

import dev.golem.core.world.SubLevels;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * What 1.7's radiation rays add up on their way to an entity: the blast resistance of the block at every whole step.
 * Both ends are world points ({@link SubLevels#toWorld}); a structure on a moving sub-level shields as the world does.
 */
public final class Shielding {

    private Shielding() {}

    /** The summed resistance from {@code from} to {@code to}, both ends left out. An unloaded chunk shields nothing. */
    public static float between(Level level, Vec3 from, Vec3 to) {
        double length = to.distanceTo(from);
        Vec3 step = to.subtract(from).normalize();
        float resistance = along(level, from, step, length);
        for (SubLevels.Local local : SubLevels.intoSubLevels(level, from, length)) {
            Vec3 localStep = SubLevels.toLocalDirection(level, BlockPos.containing(local.anchor()), step);
            resistance += along(level, local.point(), localStep, length);
        }
        return resistance;
    }

    /** 1.7's dose at {@code to} from a point source: over the shielding, at least 1, and the squared distance. */
    public static float dose(Level level, Vec3 from, Vec3 to, float rads) {
        return rads / Math.max(between(level, from, to), 1F) / (float) to.distanceToSqr(from);
    }

    private static float along(Level level, Vec3 from, Vec3 step, double length) {
        float resistance = 0F;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 1; i < length; i++) {
            pos.set(Mth.floor(from.x + step.x * i), Mth.floor(from.y + step.y * i), Mth.floor(from.z + step.z * i));
            if (level.isLoaded(pos)) resistance += level.getBlockState(pos).getBlock().getExplosionResistance();
        }
        return resistance;
    }
}
