package com.hbm.items.armor.jetpack;

import com.hbm.handler.JetpackHandler;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.items.ModDataComponents;
import com.hbm.items.armor.JetpackBase;
import com.hbm.items.armor.JetpackPart;
import com.hbm.items.armor.JetpackPart.EnumJetpackPart;
import com.hbm.packet.PlayerInformPayload;
import dev.golem.core.data.Tags;
import dev.golem.core.net.GolemNetwork;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The modular jetpack: a base that takes one tank, extension tanks, one thruster and one flight model, flown in
 * the mode picked with the cycle key. 1.7 leaves it without HUD, recipes or effects. Parts and mode are saved by
 * name; fuel shares the other jetpacks' fuel component.
 */
public class JetpackModular extends JetpackBase {

    public static final String KEY_MODE = "jetpack_mode";
    private static final String KEY_PART = "jetpack_part_";

    public JetpackModular(Properties properties) {
        super(properties);
    }

    /** 1.7 ticks it as a plain armour piece, without the other jetpacks' elytra check. */
    @Override
    public void armorTick(Level level, Player player, ItemStack stack) {
        tickFlight(level, player, stack);
    }

    @Override
    protected void tickFlight(Level level, Player player, ItemStack stack) {
        if (player.isPassenger()) return;
        if (!JetpackHandler.isBackpackEnabled(player)) return;

        JetpackHandler.resetFlightTime(player);

        JetpackMode mode = getMode(stack);
        EnumJetpackPart tank = getInstalledTank(stack);
        EnumJetpackPart thruster = getInstalledThruster(stack);

        boolean hasFuel = getFuel(stack) > 0;
        boolean useUpFuel = mode.flightModel.handleFlight(level, player, stack, hasFuel,
                JetpackHandler.isJetpackActive(player), thruster != null ? thruster.velocity : 0,
                tank != null ? tank.velocity : 0);

        if (useUpFuel && hasFuel) setFuel(stack, getFuel(stack) - 1);

        if (player.getDeltaMovement().y > -0.2) player.fallDistance = 0F;
    }

    private static CompoundTag data(ItemStack stack) {
        return ModDataComponents.PERSISTENT_DATA.getOr(stack, new CompoundTag());
    }

    private static void edit(ItemStack stack, Consumer<CompoundTag> change) {
        CompoundTag tag = data(stack).copy();
        change.accept(tag);
        ModDataComponents.PERSISTENT_DATA.set(stack, tag);
    }

    public static boolean isPartInstalled(ItemStack stack, EnumJetpackPart part) {
        return Tags.getBooleanOr(data(stack), KEY_PART + part.id(), false);
    }

    public static void togglePart(ItemStack stack, EnumJetpackPart part, boolean enable) {
        edit(stack, tag -> tag.putBoolean(KEY_PART + part.id(), enable));
        if (!supportsMode(stack, getMode(stack))) setMode(stack, JetpackMode.TILT_CONTROLS);
    }

    // Each kind is a mutex; the first installed in 1.7's order wins.

    public static EnumJetpackPart getInstalledTank(ItemStack stack) {
        if (isPartInstalled(stack, EnumJetpackPart.TANK_JETFUEL)) return EnumJetpackPart.TANK_JETFUEL;
        if (isPartInstalled(stack, EnumJetpackPart.TANK_KEROSENE)) return EnumJetpackPart.TANK_KEROSENE;
        if (isPartInstalled(stack, EnumJetpackPart.TANK_COALGAS)) return EnumJetpackPart.TANK_COALGAS;
        return null;
    }

    public static EnumJetpackPart getInstalledFlightModel(ItemStack stack) {
        if (isPartInstalled(stack, EnumJetpackPart.STABILIZER)) return EnumJetpackPart.STABILIZER;
        if (isPartInstalled(stack, EnumJetpackPart.WINGS)) return EnumJetpackPart.WINGS;
        return null;
    }

    public static EnumJetpackPart getInstalledThruster(ItemStack stack) {
        if (isPartInstalled(stack, EnumJetpackPart.THRUSTER_LARGE)) return EnumJetpackPart.THRUSTER_LARGE;
        if (isPartInstalled(stack, EnumJetpackPart.THRUSTERS)) return EnumJetpackPart.THRUSTERS;
        return null;
    }

    /** True with a thruster, a tank and some fuel left. */
    public static boolean hasThrust(ItemStack stack) {
        if (getInstalledTank(stack) == null) return false;
        if (getInstalledThruster(stack) == null) return false;
        return getFuel(stack) > 0;
    }

    public static int getMaxFuel(ItemStack stack) {
        EnumJetpackPart tank = getInstalledTank(stack);
        if (tank == null) return 0;
        return tank.tankSize + (isPartInstalled(stack, EnumJetpackPart.EXTENSION_TANKS) ? EnumJetpackPart.EXTENSION_TANKS.tankSize : 0);
    }

    @Override
    public boolean acceptsFluid(FluidType type, ItemStack stack) {
        EnumJetpackPart tank = getInstalledTank(stack);
        return tank != null && tank.tankType() == type;
    }

    @Override
    public int tryFill(FluidType type, int amount, ItemStack stack) {
        if (!acceptsFluid(type, stack)) return amount;
        int fill = getFuel(stack);
        int toFill = Math.min(amount, getMaxFuel(stack) - fill);
        setFuel(stack, fill + toFill);
        return amount - toFill;
    }

    @Override public boolean providesFluid(FluidType type, ItemStack stack) { return false; }
    @Override public int tryEmpty(FluidType type, int amount, ItemStack stack) { return 0; }
    @Override public FluidType getFirstFluidType(ItemStack stack) { return null; }
    @Override public int getFill(ItemStack stack) { return 0; }

    @Override
    public void addInformation(ItemStack stack, List<Component> tooltip) {
        EnumJetpackPart tank = getInstalledTank(stack);
        if (tank != null) {
            tooltip.add(Component.literal(tank.tankType().getDisplayNameString() + ": " + getFuel(stack) + "mB / "
                    + getMaxFuel(stack) + "mB").withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.empty());
        }
        tooltip.add(Component.translatable("armorMod.applicableTo").withStyle(ChatFormatting.DARK_PURPLE));
        tooltip.add(Component.literal("  ").append(Component.translatable("armorMod.chestplates")));
        tooltip.add(Component.translatable("desc.applicableslot").withStyle(ChatFormatting.DARK_PURPLE));
        tooltip.add(Component.literal("  ").append(Component.translatable("armorMod.type.chestplate")));
    }

    public enum JetpackMode {
        /** Helicopter controls, the default and the only mode without a flight model. */
        TILT_CONTROLS(JetpackFlightModelTilt.INSTANCE),
        /** Helicopter controls that try to stay level. */
        TILT_HOVER(JetpackFlightModelTiltHover.INSTANCE),
        /** Creative-style flight, stabilizer only. */
        STABILIZER_HOVER(JetpackFlightModelStabilizerHover.INSTANCE),
        STABILIZER(JetpackFlightModelStabilizer.INSTANCE),
        /** Gliding with thrust, wings only. */
        POWERED_GLIDER(JetpackFlightModelWinged.INSTANCE),
        /** Unpowered gliding, wings only. */
        GLIDE(JetpackFlightModelGlide.INSTANCE);

        public static final JetpackMode[] VALUES = values();

        public final JetpackFlightModelBase flightModel;

        JetpackMode(JetpackFlightModelBase flightModel) {
            this.flightModel = flightModel;
        }
    }

    public static boolean supportsMode(ItemStack jetpack, JetpackMode mode) {
        return switch (mode) {
            case STABILIZER_HOVER, STABILIZER -> getInstalledFlightModel(jetpack) == EnumJetpackPart.STABILIZER;
            case POWERED_GLIDER, GLIDE -> getInstalledFlightModel(jetpack) == EnumJetpackPart.WINGS;
            default -> true;
        };
    }

    public static JetpackMode getMode(ItemStack stack) {
        String name = Tags.getStringOr(data(stack), KEY_MODE, "");
        for (JetpackMode mode : JetpackMode.VALUES) if (mode.name().equals(name)) return mode;
        return JetpackMode.TILT_CONTROLS;
    }

    public static void setMode(ItemStack stack, JetpackMode mode) {
        edit(stack, tag -> tag.putString(KEY_MODE, mode.name()));
    }

    /** Steps to the next mode the installed parts support. */
    public static void cycleMode(ServerPlayer player, ItemStack stack) {
        int modeIndex = getMode(stack).ordinal();
        for (int i = 0; i < JetpackMode.VALUES.length; i++) {
            modeIndex++;
            JetpackMode nextMode = JetpackMode.VALUES[Math.abs(modeIndex % JetpackMode.VALUES.length)];
            if (supportsMode(stack, nextMode)) {
                setMode(stack, nextMode);
                inform(player, ChatFormatting.YELLOW, "Jetpack mode: " + nextMode.name());
                return;
            }
        }
    }

    /**
     * The cycle key. An installed jetpack is read as a copy that is never written back, as in 1.7, so its mode
     * does not change.
     */
    public static void onCycleKeybind(ServerPlayer player) {
        ItemStack jetpack = JetpackPart.getWornJetpack(player);
        if (jetpack.isEmpty()) {
            inform(player, ChatFormatting.RED, "No jetpack equipped.");
            return;
        }
        cycleMode(player, jetpack);
    }

    private static void inform(ServerPlayer player, ChatFormatting color, String text) {
        GolemNetwork.sendToPlayer(player, PlayerInformPayload.CODEC,
                PlayerInformPayload.of(JetpackHandler.ID_JETPACK, 3000, color, text));
    }
}
