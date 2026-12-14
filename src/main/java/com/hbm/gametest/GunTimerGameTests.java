package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.items.ModGunItems;
import com.hbm.items.weapon.sedna.GunTimers;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.factory.NtmEnergyGunCatalog;
import com.hbm.items.weapon.sedna.impl.ItemGunNI4NI;
import dev.golem.core.gametest.GameTestHelpers;
import dev.golem.core.gametest.GameTests;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** A gun's animation clock ticks outside its components; a copy keeps its own and a world save stores it. */
public final class GunTimerGameTests {

    private GunTimerGameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function SAVED =
            TESTS.function("gun_timers_copy_and_save", 20, () -> GunTimerGameTests::saved);

    public static void init() {}

    private static void saved(GameTestHelper helper) {
        ItemStack gun = new ItemStack(ModGunItems.gun_pepperbox.get());
        ItemGunBaseNT.setAnimTimer(gun, 0, 37);
        helper.assertTrue(ItemGunBaseNT.getValueInt(gun, ItemGunBaseNT.KEY_ANIMTIMER + 0) == 0,
                "the animation clock was written to the gun's components");

        ItemStack copy = gun.copy();
        helper.assertTrue(GunTimers.of(copy) != null && ItemGunBaseNT.getAnimTimer(copy, 0) == 37, "a copy did not carry the clock");
        ItemGunBaseNT.setAnimTimer(copy, 0, 5);
        helper.assertTrue(ItemGunBaseNT.getAnimTimer(gun, 0) == 37, "a copy shares the original's clock");

        GunTimers.open(gun).setTimer(0, 11);
        ItemStack loaded = saved(helper, gun);
        helper.assertTrue(GunTimers.of(loaded) == null && ItemGunBaseNT.getAnimTimer(loaded, 0) == 37
                        && ItemGunBaseNT.getValueInt(loaded, ItemGunBaseNT.KEY_TIMER + 0) == 11,
                "the save did not store the clocks: " + ItemGunBaseNT.getAnimTimer(loaded, 0) + ", "
                        + ItemGunBaseNT.getValueInt(loaded, ItemGunBaseNT.KEY_TIMER + 0));

        ItemStack coil = new ItemStack(NtmEnergyGunCatalog.gun_n_i_4_n_i.get());
        ItemGunNI4NI.setCoinCharge(coil, 23);
        helper.assertTrue(ItemGunNI4NI.getCoinCharge(saved(helper, coil)) == 23, "the save did not store the coin charge");
        helper.succeed();
    }

    /** {@code stack} after a world save and load of the item entity holding it. */
    private static ItemStack saved(GameTestHelper helper, ItemStack stack) {
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 2, 1.5));
        ItemEntity source = new ItemEntity(helper.getLevel(), at.x, at.y, at.z, stack);
        ItemEntity target = new ItemEntity(helper.getLevel(), at.x, at.y, at.z, ItemStack.EMPTY);
        GameTestHelpers.copyPersistentData(source, target);
        return target.getItem();
    }
}
