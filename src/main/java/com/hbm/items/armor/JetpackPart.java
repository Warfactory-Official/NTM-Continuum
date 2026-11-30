package com.hbm.items.armor;

import com.hbm.handler.ArmorModHandler;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ModArmorItems;
import com.hbm.items.armor.jetpack.JetpackModular;
import dev.golem.core.world.Compat;
import dev.golem.core.world.CompatItem;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** One modular jetpack part; right-clicked, it goes into the worn modular jetpack, replacing its own kind. */
public class JetpackPart extends CompatItem {

    public enum EnumJetpackPart {
        TANK_COALGAS(() -> Fluids.COALGAS, 1_000, 0.75F),
        TANK_KEROSENE(() -> Fluids.KEROSENE, 2_000, 1F),
        TANK_JETFUEL(() -> Fluids.KEROSENE_REFORM, 4000, 1.25F),
        EXTENSION_TANKS(6_000),
        THRUSTERS(0.1),
        THRUSTER_LARGE(0.3),
        STABILIZER,
        WINGS;

        public static final EnumJetpackPart[] VALUES = values();

        private final Supplier<FluidType> tankType;
        public final int tankSize;
        public final double velocity;

        EnumJetpackPart() { this(null, 0, 0D); }
        EnumJetpackPart(int tankSize) { this(null, tankSize, 0D); }
        EnumJetpackPart(double velocity) { this(null, 0, velocity); }

        EnumJetpackPart(Supplier<FluidType> tankType, int tankSize, double velocity) {
            this.tankType = tankType;
            this.tankSize = tankSize;
            this.velocity = velocity;
        }

        /** The fuel a tank takes, null for every other part. */
        public FluidType tankType() { return tankType == null ? null : tankType.get(); }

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
        ItemStack jetpack = getWornJetpack(player);
        if (jetpack.isEmpty()) return InteractionResult.TRY_WITH_EMPTY_HAND;

        if (JetpackModular.isPartInstalled(jetpack, part)) return InteractionResult.TRY_WITH_EMPTY_HAND;

        if (part.tankType != null) {
            EnumJetpackPart existingTank = JetpackModular.getInstalledTank(jetpack);
            JetpackModular.setFuel(jetpack, 0);
            ejectAndReplace(stack, jetpack, player, existingTank, part);
            return InteractionResult.SUCCESS;
        }

        if (part == EnumJetpackPart.STABILIZER || part == EnumJetpackPart.WINGS) {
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

    /** Ejects the installed part of the same kind, if any, then installs the new one. */
    public static void ejectAndReplace(ItemStack stack, ItemStack jetpack, Player player, EnumJetpackPart existing,
                                       EnumJetpackPart newPart) {
        if (existing != null) {
            ejectPart(player, existing);
            JetpackModular.togglePart(jetpack, existing, false);
        }
        JetpackModular.togglePart(jetpack, newPart, true);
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

    /**
     * The modular jetpack worn as the chestplate, or the one installed in it. 1.7 hands back the installed one as a
     * copy that is never written back, so a part used on it is spent without being fitted.
     */
    public static ItemStack getWornJetpack(Player player) {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.isEmpty()) return ItemStack.EMPTY;
        if (chest.getItem() instanceof JetpackModular) return chest;
        ItemStack mod = ArmorModHandler.pryMod(chest, ArmorModHandler.plate_only);
        return mod.getItem() instanceof JetpackModular ? mod : ItemStack.EMPTY;
    }
}
