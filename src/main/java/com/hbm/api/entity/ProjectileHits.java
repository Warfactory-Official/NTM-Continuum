package com.hbm.api.entity;

import dev.golem.core.hook.Hook;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class ProjectileHits {

    private ProjectileHits() {}

    /** A listener's answer: {@link #DEFAULT} defers, {@link #MISS} rejects the victim, {@link #hit} supplies the hit point. */
    public record Result(boolean deferred, @Nullable Vec3 point) {
        public static final Result DEFAULT = new Result(true, null);
        public static final Result MISS = new Result(false, null);

        public static Result hit(Vec3 point) {
            return new Result(false, point);
        }
    }

    @FunctionalInterface
    public interface HitTest {
        /** Whether the swept segment {@code from -> to} of {@code projectile} strikes {@code victim}, and where. */
        Result test(Entity projectile, Entity victim, Vec3 from, Vec3 to);
    }

    /** Replaces the per-entity bounding-box clip of NTM bullet, beam and thrown sweeps. First non-default answer wins. */
    public static final Hook<HitTest> HIT_TEST = Hook.of(listeners -> (projectile, victim, from, to) -> {
        for (HitTest listener : listeners) {
            Result result = listener.test(projectile, victim, from, to);
            if (!result.deferred()) return result;
        }
        return Result.DEFAULT;
    });

    /** Entities NTM projectile sweeps may strike although {@link Entity#isPickable} is false. */
    public static final Hook<Predicate<Entity>> SHOOTABLE = Hook.of(listeners -> entity -> {
        for (Predicate<Entity> listener : listeners) {
            if (listener.test(entity)) return true;
        }
        return false;
    });

    /** {@link Entity#isPickable} or {@link #SHOOTABLE}: the candidate test of NTM bullet, beam and thrown sweeps. */
    public static boolean shootable(Entity entity) {
        return entity.isPickable() || (!SHOOTABLE.isEmpty() && SHOOTABLE.invoker().test(entity));
    }

    /** Hit point of the segment against {@code victim}: the hook's answer, else the bounding box inflated by {@code grace}. */
    public static Optional<Vec3> clip(Entity projectile, Entity victim, double grace, Vec3 from, Vec3 to) {
        if (!HIT_TEST.isEmpty()) {
            Result result = HIT_TEST.invoker().test(projectile, victim, from, to);
            if (!result.deferred()) return Optional.ofNullable(result.point());
        }
        AABB box = victim.getBoundingBox().inflate(grace);
        // a segment starting inside the box (muzzle against the target) hits where it starts; AABB.clip misses it
        return box.contains(from) ? Optional.of(from) : box.clip(from, to);
    }
}
