package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.api.item.IGasMask;
import com.hbm.handler.ArmorUtil;
import com.hbm.items.ModGearItems;
import com.hbm.util.ArmorRegistry;
import com.hbm.util.ArmorRegistry.HazardClass;
import dev.golem.core.gametest.GameTestHelpers;
import dev.golem.core.gametest.GameTests;
import java.util.List;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/** GitHub issue 244: the hazmat hoods are 1.7 {@code ArmorHazmatMask}s and take a filter from a right-clicked one. */
public final class Gh244GameTests {

    private Gh244GameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function HOODS =
            TESTS.function("gh244_hazmat_hoods_take_filters", 20, 3, () -> Gh244GameTests::hoods);

    public static void init() {}

    private static void hoods(GameTestHelper helper) {
        Player plain = GameTestHelpers.mockPlayer(helper, GameType.SURVIVAL);
        plain.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        helper.assertFalse(ArmorUtil.isWearingEmptyMask(plain), "an iron helmet is not an empty mask");

        for (Item hood : List.of(ModGearItems.hazmat_helmet.get(), ModGearItems.hazmat_helmet_red.get(),
                ModGearItems.hazmat_helmet_grey.get())) {
            helper.assertTrue(hood instanceof IGasMask, hood + " is not a gas mask");
            Player player = GameTestHelpers.mockPlayer(helper, GameType.SURVIVAL);
            ItemStack worn = new ItemStack(hood);
            player.setItemSlot(EquipmentSlot.HEAD, worn);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModGearItems.gas_mask_filter.get()));
            helper.assertTrue(ArmorUtil.isWearingEmptyMask(player), hood + " without a filter is not an empty mask");
            helper.assertFalse(ArmorRegistry.hasProtection(player, EquipmentSlot.HEAD, HazardClass.GAS_LUNG),
                    hood + " protects the lungs without a filter");

            player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);

            ItemStack filter = ((IGasMask) hood).getFilter(player.getItemBySlot(EquipmentSlot.HEAD));
            helper.assertTrue(filter.is(ModGearItems.gas_mask_filter.get()), hood + " took no filter: " + filter);
            helper.assertTrue(player.getMainHandItem().isEmpty(), hood + " left the filter in hand");
            helper.assertFalse(ArmorUtil.isWearingEmptyMask(player), hood + " with a filter is still an empty mask");
            helper.assertTrue(ArmorRegistry.hasProtection(player, EquipmentSlot.HEAD, HazardClass.GAS_LUNG),
                    hood + " with a filter does not protect the lungs");
        }
        helper.succeed();
    }
}
