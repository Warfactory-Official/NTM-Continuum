package com.hbm.gametest;

import com.hbm.Constants;
import net.minecraft.core.BlockPos;
import com.hbm.items.weapon.sedna.factory.XFactory44;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.blocks.generic.BlockRedBrick;
import com.hbm.blocks.ModDecoContent;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.recipes.AmmoPressRecipes;
import com.hbm.items.ModAmmoItems;
import com.hbm.items.ModArmorItems;
import com.hbm.items.ModArmorSetBItems;
import com.hbm.items.ModGunItems;
import com.hbm.items.armor.jetpack.JetpackPart.EnumJetpackPart;
import com.hbm.items.armor.jetpack.JetpackModular;
import com.hbm.items.armor.jetpack.JetpackModular.JetpackMode;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.factory.XFactory12ga;
import com.hbm.items.weapon.sedna.impl.ItemGunCounter;
import com.hbm.potion.ModEffects;
import com.hbm.util.DamageResistanceHandler;
import dev.golem.core.gametest.GameTestHelpers;
import dev.golem.core.gametest.GameTests;
import dev.golem.core.world.Effects;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

/** 1.7 X5894: held flamer protection, reinforced chests, the anthrax shell, corrupted guns and the modular jetpack. */
public final class X5894GameTests {

    private X5894GameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function FLAMER_RESISTANCE =
            TESTS.function("x5894_held_flamer_resistance", 20, () -> X5894GameTests::flamerResistance);
    public static final GameTests.Function REINFORCED_CHEST =
            TESTS.function("x5894_reinforced_chest_under_estradiol", 20, () -> X5894GameTests::reinforcedChest);
    public static final GameTests.Function ANTHRAX_SHELL =
            TESTS.function("x5894_anthrax_shell", 20, () -> X5894GameTests::anthraxShell);
    public static final GameTests.Function CORRUPTED_GUNS =
            TESTS.function("x5894_corrupted_guns_locked_until_granted", 20, () -> X5894GameTests::corruptedGuns);
    public static final GameTests.Function CORRUPTED_SHAFT =
            TESTS.function("x5894_corrupted_round_opens_shaft", 60, () -> X5894GameTests::corruptedShaft);
    public static final GameTests.Function MODULAR_JETPACK =
            TESTS.function("x5894_modular_jetpack_parts", 20, () -> X5894GameTests::modularJetpack);

    public static void init() {}

    private static float[] delta(Player player, DamageSource source, float[] base) {
        float[] now = DamageResistanceHandler.getDTDR(player, source, 10F, 0F, 0F);
        return new float[] {now[0] - base[0], now[1] - base[1]};
    }

    private static boolean is(float[] values, float dt, float dr) {
        return Math.abs(values[0] - dt) < 1E-5 && Math.abs(values[1] - dr) < 1E-5;
    }

    public static void flamerResistance(GameTestHelper helper) {
        Player player = GameTestHelpers.mockPlayer(helper, GameType.SURVIVAL);
        DamageSource fire = player.damageSources().inFire();
        DamageSource blast = player.damageSources().explosion(null, null);
        float[] baseFire = DamageResistanceHandler.getDTDR(player, fire, 10F, 0F, 0F);
        float[] baseBlast = DamageResistanceHandler.getDTDR(player, blast, 10F, 0F, 0F);

        player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModGunItems.gun_flamer.get()));
        helper.assertTrue(is(delta(player, fire, baseFire), 0.5F, 0.5F), "a held flamer must give 0.5 DT and 50% DR against fire");
        helper.assertTrue(is(delta(player, blast, baseBlast), 0F, 0F), "the plain flamer has no shield");

        player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModGunItems.gun_flamer_topaz.get()));
        helper.assertTrue(is(delta(player, fire, baseFire), 0.5F, 0.5F), "Topaz keeps the fire protection");
        helper.assertTrue(is(delta(player, blast, baseBlast), 5F, 0.25F), "Topaz's shield must give 5 DT and 25% DR against explosions");

        player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModGunItems.gun_flamer.get()));
        helper.assertTrue(is(delta(player, fire, baseFire), 0F, 0F), "1.7 reads only the held (main hand) item");
        helper.succeed();
    }

    public static void reinforcedChest(GameTestHelper helper) {
        Player player = GameTestHelpers.mockPlayer(helper, GameType.SURVIVAL);
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModArmorSetBItems.dieselsuit_plate.get()));
        DamageSource physical = player.damageSources().cactus();
        DamageSource fire = player.damageSources().inFire();
        float[] basePhysical = DamageResistanceHandler.getDTDR(player, physical, 10F, 0F, 0F);
        float[] baseFire = DamageResistanceHandler.getDTDR(player, fire, 10F, 0F, 0F);

        Effects.addRegistered(player, ModEffects.ESTRADIOL.get(), 200, 0);
        helper.assertTrue(is(delta(player, physical, basePhysical), 5F, 0.05F),
                "a reinforced chestplate under estradiol must add 5 DT and 5% DR against physical damage");
        helper.assertTrue(is(delta(player, fire, baseFire), 0F, 0F), "the reinforced chest bonus is physical only");

        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModArmorSetBItems.steamsuit_plate.get()));
        float[] steam = DamageResistanceHandler.getDTDR(player, physical, 10F, 0F, 0F);
        player.removeAllEffects();
        helper.assertTrue(is(delta(player, physical, steam), 0F, 0F), "the steam suit is not reinforced");
        helper.succeed();
    }

    public static void anthraxShell(GameTestHelper helper) {
        helper.assertTrue(Math.abs(XFactory12ga.g12_anthrax.damageMult - 0.5F / 8F) < 1E-6
                        && XFactory12ga.g12_anthrax.projectilesMax == 8,
                "the anthrax shell is eight pellets at 0.5/8 damage");
        helper.assertTrue(XFactory12ga.g12_anthrax.ammoItem() == ModAmmoItems.g12_anthrax.get(),
                "the anthrax config loads from ammo_standard_g12_anthrax");
        boolean pressed = AmmoPressRecipes.getRecipes().stream()
                .anyMatch(r -> r.output.is(ModAmmoItems.g12_anthrax.get()) && r.output.getCount() == 6);
        helper.assertTrue(pressed, "the ammo press makes six anthrax shells");
        helper.succeed();
    }

    public static void corruptedGuns(GameTestHelper helper) {
        ItemStack counter = new ItemStack(ModGunItems.gun_henry_counter.get());
        ItemGunBaseNT gun = (ItemGunBaseNT) counter.getItem();
        helper.assertTrue(gun.quality == ItemGunBaseNT.WeaponQuality.CORRUPTED && !gun.isUsable(counter),
                "a corrupted gun must be inert until granted");
        ItemGunBaseNT.setCorruptedUnlocked(counter);
        helper.assertTrue(gun.isUsable(counter), "a granted corrupted gun must work");
        helper.assertTrue(ItemGunBaseNT.secrets.contains(gun), "corrupted guns are hidden like the secret ones");

        helper.assertTrue("0".equals(counter.getHoverName().getString()), "the counter is named by its kill count");
        ((ItemGunCounter) gun).tickUp(counter, null);
        helper.assertTrue("1".equals(counter.getHoverName().getString()), "a kill must raise the counter");

        Player player = GameTestHelpers.mockPlayer(helper, GameType.SURVIVAL);
        player.setItemSlot(EquipmentSlot.MAINHAND, counter);
        float[] held = DamageResistanceHandler.getDTDR(player, player.damageSources().cactus(), 10F, 0F, 0F);
        player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        float[] bare = DamageResistanceHandler.getDTDR(player, player.damageSources().cactus(), 10F, 0F, 0F);
        helper.assertTrue(Math.abs(held[0] - bare[0] - 30F) < 1E-5, "the counter is 30 DT armour in hand");
        helper.succeed();
    }

    /** A rebar round flying into the marked red brick opens the shaft, which replaces the brick with air. */
    public static void corruptedShaft(GameTestHelper helper) {
        BlockPos brick = new BlockPos(1, 2, 5);
        helper.setBlock(brick, ModDecoContent.brick_red.get().defaultBlockState().setValue(BlockRedBrick.SHAFT, true));
        BlockPos start = helper.absolutePos(new BlockPos(1, 2, 1));
        EntityBulletBaseMK4 round = new EntityBulletBaseMK4(helper.getLevel(), XFactory44.rebar, 10F, 0F, 0F, 0F);
        round.setPos(start.getX() + 0.5D, start.getY() + 0.5D, start.getZ() + 0.5D);
        helper.getLevel().addFreshEntity(round);
        helper.succeedWhen(() -> helper.assertBlockNotPresent(ModDecoContent.brick_red.get(), brick));
    }

    public static void modularJetpack(GameTestHelper helper) {
        ItemStack jetpack = new ItemStack(ModArmorItems.jetpack_modular.get());
        helper.assertTrue(JetpackModular.getMaxFuel(jetpack) == 0
                && !JetpackModular.supportsMode(jetpack, JetpackMode.TILT_CONTROLS), "an empty frame holds no fuel");
        JetpackModular.togglePart(jetpack, EnumJetpackPart.TANK_KEROSENE, true);
        JetpackModular.togglePart(jetpack, EnumJetpackPart.EXTENSION_TANKS, true);
        helper.assertTrue(JetpackModular.getMaxFuel(jetpack) == 16_000_000,
                "kerosene tank plus extension tanks is 16000 mB, kept in µB");
        JetpackModular item = (JetpackModular) jetpack.getItem();
        helper.assertTrue(item.tryFill(Fluids.KEROSENE, 20_000, jetpack) == 4_000
                        && JetpackModular.getFuel(jetpack) == 16_000_000,
                "filling stops at the tank size");
        helper.assertTrue(item.tryFill(Fluids.DIESEL, 100, jetpack) == 100, "the tank takes only its own fuel");

        helper.assertTrue(!JetpackModular.supportsMode(jetpack, JetpackMode.STABILIZER), "stabilizer modes need the stabilizer");
        JetpackModular.togglePart(jetpack, EnumJetpackPart.STABILIZER, true);
        JetpackModular.setMode(jetpack, JetpackMode.STABILIZER_HOVER);
        helper.assertTrue(JetpackModular.getMode(jetpack) == JetpackMode.STABILIZER_HOVER, "the mode is saved by name");
        JetpackModular.togglePart(jetpack, EnumJetpackPart.STABILIZER, false);
        helper.assertTrue(JetpackModular.getMode(jetpack) == JetpackMode.TILT_CONTROLS,
                "removing the flight model falls back to tilt controls");

        Player player = GameTestHelpers.mockPlayer(helper, GameType.SURVIVAL);
        player.setItemSlot(EquipmentSlot.CHEST, jetpack);
        JetpackModular.togglePart(jetpack, EnumJetpackPart.THRUSTERS, true);
        ItemStack large = new ItemStack(ModArmorItems.jetpack_part(EnumJetpackPart.THRUSTER_LARGE));
        player.setItemInHand(InteractionHand.MAIN_HAND, large);
        large.getItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        ItemStack worn = player.getItemBySlot(EquipmentSlot.CHEST);
        helper.assertTrue(JetpackModular.getInstalledThruster(worn) == EnumJetpackPart.THRUSTER_LARGE && large.isEmpty(),
                "a used part goes in and is spent");
        helper.assertTrue(player.getInventory().countItem(ModArmorItems.jetpack_part(EnumJetpackPart.THRUSTERS)) == 1,
                "the replaced thruster comes back to the player");
        helper.succeed();
    }
}
