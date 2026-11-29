package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.entity.logic.EntityNukeExplosionMK5;
import com.hbm.interfaces.IExplosionRay;
import com.hbm.particle.helper.ExplosionCreator;
import dev.golem.core.gametest.GameTests;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;

/** The hooks other mods answer in place of HBM's own behaviour: nuclear crater rays and explosion effects. */
public final class AddonHookGameTests {

    private AddonHookGameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);

    public static final GameTests.Function RAY =
            TESTS.function("addon_hook_nuke_ray", 20, () -> AddonHookGameTests::ray);
    public static final GameTests.Function EXPLOSION_EFFECTS =
            TESTS.function("addon_hook_explosion_effects", 20, () -> AddonHookGameTests::explosionEffects);

    public static void init() {}

    private static final class StubRay implements IExplosionRay {
        int updates;
        UUID detonator;

        @Override public void update(int processTimeMs) { updates++; }
        @Override public void cancel() {}
        @Override public boolean isComplete() { return updates > 0; }
        @Override public boolean isContained() { return true; }
        @Override public void setDetonator(UUID detonator) { this.detonator = detonator; }
    }

    /** A listener's ray replaces the batched one, is told the blast's strength and radius, and runs. */
    public static void ray(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        StubRay stub = new StubRay();
        int[] asked = new int[2];
        EntityNukeExplosionMK5.RayFactory factory = (level, x, y, z, strength, radius) -> {
            if (Math.abs(x - pos.getX()) > 1 || Math.abs(z - pos.getZ()) > 1) return null;
            asked[0] = strength;
            asked[1] = radius;
            return stub;
        };
        EntityNukeExplosionMK5.RAY.register(factory);
        EntityNukeExplosionMK5 blast = EntityNukeExplosionMK5.statFacNoRad(
                helper.getLevel(), 20, pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
        helper.getLevel().addFreshEntity(blast);
        helper.runAfterDelay(4, () -> {
            EntityNukeExplosionMK5.RAY.remove(factory);
            blast.discard();
            helper.assertTrue(stub.updates > 0, "the listener's ray was never run");
            helper.assertTrue(asked[0] > 0 && asked[1] > 0, "the listener was not told the blast's size");
            helper.succeed();
        });
    }

    /** A listener that draws an effect stops HBM's own; one that passes leaves it alone. */
    public static void explosionEffects(GameTestHelper helper) {
        List<ExplosionCreator.Size> drawn = new ArrayList<>();
        ExplosionCreator.Interceptor listener = (level, x, y, z, size) -> {
            drawn.add(size);
            return size == ExplosionCreator.Size.STANDARD;
        };
        ExplosionCreator.INTERCEPT.register(listener);
        try {
            BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
            ExplosionCreator.composeEffectStandard(helper.getLevel(), pos.getX(), pos.getY(), pos.getZ());
            ExplosionCreator.composeEffectSmall(helper.getLevel(), pos.getX(), pos.getY(), pos.getZ());
        } finally {
            ExplosionCreator.INTERCEPT.remove(listener);
        }
        helper.assertTrue(drawn.equals(List.of(ExplosionCreator.Size.STANDARD, ExplosionCreator.Size.SMALL)),
                "each size must reach the listener once, got " + drawn);
        helper.succeed();
    }
}
