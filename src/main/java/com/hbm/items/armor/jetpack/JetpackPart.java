package com.hbm.items.armor.jetpack;

import com.hbm.handler.ArmorModHandler;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ModArmorItems;
import dev.golem.core.world.Compat;
import dev.golem.core.world.CompatItem;
import dev.golem.core.world.CompatTooltipContext;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** One modular jetpack part; right-clicked, it goes into the worn modular jetpack, replacing its own kind. */
public class JetpackPart extends CompatItem {

    public enum EnumJetpackPart {
        TANK_COALGAS(() -> Fluids.COALGAS, 2_000_000, 0.75F),
        TANK_KEROSENE(() -> Fluids.KEROSENE, 4_000_000, 1F),
        TANK_JETFUEL(() -> Fluids.KEROSENE_REFORM, 8_000_000, 1.25F),
        EXTENSION_TANKS(12_000_000),
        THRUSTERS(0.1, 0.5D),
        THRUSTER_LARGE(0.3, 2.5D),
        STABILIZER,
        WINGS(true),
        WINGS_LMG(true),
        WINGS_HMG(true),
        WINGS_LASER(true),
        WINGS_ROCKET(true),
        WINGS_BOMB(true);

        public static final EnumJetpackPart[] VALUES = values();

        private final Supplier<FluidType> tankType;
        /** In µB. */
        public final int tankSize;
        public final double velocity;
        public final double fuelUsageMult;
        private final boolean wings;

        EnumJetpackPart() { this(null, 0, 0D, 1D, false); }
        EnumJetpackPart(int tankSize) { this(null, tankSize, 0D, 1D, false); }
        EnumJetpackPart(boolean wings) { this(null, 0, 0D, 1D, wings); }
        EnumJetpackPart(double velocity, double fuelUsageMult) { this(null, 0, velocity, fuelUsageMult, false); }
        EnumJetpackPart(Supplier<FluidType> tankType, int tankSize, double velocity) {
            this(tankType, tankSize, velocity, 1D, false);
        }

        EnumJetpackPart(Supplier<FluidType> tankType, int tankSize, double velocity, double fuelUsageMult,
                        boolean wings) {
            this.tankType = tankType;
            this.tankSize = tankSize;
            this.velocity = velocity;
            this.fuelUsageMult = fuelUsageMult;
            this.wings = wings;
        }

        /** The fuel a tank takes, null for every other part. */
        public FluidType tankType() { return tankType == null ? null : tankType.get(); }

        public boolean isWings() { return wings; }

        public String id() { return name().toLowerCase(Locale.ROOT); }
    }

    public final EnumJetpackPart part;

    public JetpackPart(Properties properties, EnumJetpackPart part) {
        super(properties.stacksTo(1));
        this.part = part;
    }

    @Override
    protected InteractionResult compatUse(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) return InteractionResult.TRY_WITH_EMPTY_HAND;
        // port: 1.7 also edits a copy of a jetpack fitted to a chestplate, which spends the part and pays out the old one
        ItemStack jetpack = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!(jetpack.getItem() instanceof JetpackModular)) return InteractionResult.TRY_WITH_EMPTY_HAND;

        if (JetpackModular.isPartInstalled(jetpack, part)) return InteractionResult.TRY_WITH_EMPTY_HAND;

        if (part.tankType != null) {
            EnumJetpackPart existingTank = JetpackModular.getInstalledTank(jetpack);
            JetpackModular.setFuel(jetpack, 0);
            ejectAndReplace(stack, jetpack, player, existingTank, part);
            return InteractionResult.SUCCESS;
        }

        if (part == EnumJetpackPart.STABILIZER || part.isWings()) {
            ejectAndReplace(stack, jetpack, player, JetpackModular.getInstalledFlightModel(jetpack), part);
            return InteractionResult.SUCCESS;
        }

        if (part.velocity > 0) {
            ejectAndReplace(stack, jetpack, player, JetpackModular.getInstalledThruster(jetpack), part);
            return InteractionResult.SUCCESS;
        }

        // extension tanks need a tank first
        if (part == EnumJetpackPart.EXTENSION_TANKS && JetpackModular.getInstalledTank(jetpack) == null) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }

        JetpackModular.togglePart(jetpack, part, true);
        stack.shrink(1);
        return InteractionResult.SUCCESS;
    }

    /** Installs the new part, then ejects the installed part of the same kind, if any. */
    public static void ejectAndReplace(ItemStack stack, ItemStack jetpack, Player player, EnumJetpackPart existing,
                                       EnumJetpackPart newPart) {
        JetpackModular.togglePart(jetpack, newPart, true);
        if (existing != null) {
            ejectPart(player, existing);
            JetpackModular.togglePart(jetpack, existing, false);
        }
        stack.shrink(1);
    }

    /** Gives the player the part, or drops it when the inventory is full; creative players get nothing back. */
    public static void ejectPart(Player player, EnumJetpackPart part) {
        if (player.getAbilities().instabuild) return;
        ItemStack stack = new ItemStack(ModArmorItems.jetpack_part(part));
        if (!player.getInventory().add(stack) && player.level() instanceof ServerLevel level) {
            Compat.spawnAtLocation(player, level, stack);
        }
    }

    /** The modular jetpack worn as the chestplate, or a copy of the one installed in it. */
    public static ItemStack getWornJetpack(Player player) {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.isEmpty()) return ItemStack.EMPTY;
        if (chest.getItem() instanceof JetpackModular) return chest;
        ItemStack mod = ArmorModHandler.pryMod(chest, ArmorModHandler.plate_only);
        return mod.getItem() instanceof JetpackModular ? mod : ItemStack.EMPTY;
    }

    @Override
    protected void appendCompatHoverText(ItemStack stack, CompatTooltipContext context, List<Component> tooltip,
                                         TooltipFlag flag) {
        JetpackModular.addDescLines(tooltip, getDescriptionId() + ".desc");
    }
}
