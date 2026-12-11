package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.entity.ModEntities;
import com.hbm.entity.effect.EntityVortex;
import dev.golem.core.gametest.GameTests;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;

/** GitHub issue 278: the canned black hole's vortex shrinks by its own rate, 50 ticks at 0.5 and 0.01 as in 1.7. */
public final class Gh278GameTests {

    private Gh278GameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function SHRINK =
            TESTS.function("gh278_vortex_uses_its_shrink_rate", 80, 8, () -> Gh278GameTests::shrink);

    public static void init() {}

    private static void shrink(GameTestHelper helper) {
        Vec3 pos = helper.absoluteVec(new Vec3(4.5, 5, 4.5));
        EntityVortex vortex = new EntityVortex(ModEntities.VORTEX.get(), helper.getLevel(), 0.5F).setShrinkRate(0.01F);
        vortex.noBreak();
        vortex.setPos(pos.x, pos.y, pos.z);
        helper.getLevel().addFreshEntity(vortex);
        helper.runAfterDelay(45, () -> helper.assertFalse(vortex.isRemoved(), "the vortex is gone before tick 45"));
        helper.runAfterDelay(55, () -> {
            helper.assertTrue(vortex.isRemoved(), "the vortex outlived 50 ticks");
            helper.succeed();
        });
    }
}
