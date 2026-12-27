package com.hbm.items.armor.jetpack;

import com.hbm.handler.ArmorModHandler;

import com.hbm.entity.EntityHbmProps;
import com.hbm.extprop.HbmPlayerProps;
import com.hbm.handler.HbmKeybinds.EnumKeybind;
import com.hbm.handler.JetpackHandler;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.items.ModArmorItems;
import com.hbm.items.ModDataComponents;
import com.hbm.items.armor.JetpackBase;
import com.hbm.items.armor.jetpack.JetpackPart.EnumJetpackPart;
import com.hbm.items.weapon.sedna.factory.XFactoryJetpack;
import com.hbm.sound.ModGunSounds;
import dev.golem.core.data.Tags;
import dev.golem.core.world.Compat;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The modular jetpack: a base that takes one tank, extension tanks, one thruster and one flight model, flown in
 * the mode picked with the cycle key at the set throttle. Gun wings fire with the attack key while gliding. Parts
 * and mode are saved by name; fuel, in µB, shares the other jetpacks' fuel component.
 */
public class JetpackModular extends JetpackBase {

    public static final String KEY_MODE = "jetpack_mode";
    public static final String KEY_COOLDOWN = "cooldown";
    public static final String KEY_SHOTSFIRED = "shotsfired";
    public static final String KEY_THROTTLE = "throttle";
    protected static final String KEY_PART = "jetpack_part_";

    public JetpackModular(Properties properties) {
        super(properties);
    }

    /** 1.7 ticks it as a plain armour piece, without the other jetpacks' elytra check. */
    @Override
    public void armorTick(Level level, Player player, ItemStack stack) {
        tickFlight(level, player, stack);
    }

    @Override
    protected InteractionResult compatUse(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) {
            if (!player.getItemBySlot(EquipmentSlot.CHEST).isEmpty()) return InteractionResult.TRY_WITH_EMPTY_HAND;
            player.setItemSlot(EquipmentSlot.CHEST, stack.copy());
            stack.setCount(0);
            return InteractionResult.SUCCESS;
        }
        if (level.isClientSide()) return InteractionResult.SUCCESS;

        for (EnumJetpackPart part : EnumJetpackPart.VALUES) {
            if (!isPartInstalled(stack, part)) continue;
            ItemStack partItem = new ItemStack(ModArmorItems.jetpack_part(part));
            if (!player.getInventory().add(partItem) && level instanceof ServerLevel server) {
                Compat.spawnAtLocation(player, server, partItem);
            }
            togglePart(stack, part, false);
        }
        player.inventoryMenu.broadcastChanges();
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void tickFlight(Level level, Player player, ItemStack stack) {
        EntityHbmProps props = HbmPlayerProps.getData(player);
        props.prevVelocity = player.getDeltaMovement().length();
        props.wasFlying = false;
        props.jetpackPowered = false;

        if ("HbMinecraft".equals(player.getName().getString())) setFuel(stack, (int) (getMaxFuel(stack) * 0.95));

        int cooldown = getCooldown(stack);
        if (cooldown > 1) setCooldown(stack, cooldown - 1);

        if (!level.isClientSide()) {
            if (JetpackHandler.isKeyDown(player, EnumKeybind.RELOAD) && player.onGround()) onReload(player, stack);
            if (JetpackHandler.isKeyDown(player, EnumKeybind.THROTTLE_UP_JETPACK)) {
                setThrottle(stack, getThrottle(stack) + 1D / 60D);
            }
            if (JetpackHandler.isKeyDown(player, EnumKeybind.THROTTLE_DOWN_JETPACK)) {
                setThrottle(stack, getThrottle(stack) - 1D / 60D);
            }
        }

        if (player.isPassenger()) return;

        JetpackMode mode = getMode(stack);
        props.lastJetpackMode = mode;
        props.prevWingExtension = props.wingExtension;
        double speed = 0.2D;
        boolean enabled = JetpackHandler.isBackpackEnabled(player);

        if (enabled && (mode == JetpackMode.GLIDE || mode == JetpackMode.POWERED_GLIDER)) {
            props.wingExtension = Math.min(props.wingExtension + speed, 1D);
        } else {
            props.wingExtension = Math.max(props.wingExtension - speed, 0D);
        }

        if (!enabled) return;

        JetpackHandler.resetFlightTime(player);

        if (!level.isClientSide() && JetpackHandler.isKeyDown(player, EnumKeybind.GUN_JETPACK) && cooldown <= 1) {
            if (!player.onGround() && !player.getAbilities().flying) onFireKeyHeld(player, stack);
        }

        double throttle = getThrottle(stack);
        EnumJetpackPart tank = getInstalledTank(stack);
        EnumJetpackPart thruster = getInstalledThruster(stack);

        boolean hasFuel = hasFuel(stack);
        boolean useUpFuel = mode.flightModel.handleFlight(level, player, stack, hasFuel,
                JetpackHandler.isJetpackActive(player) && throttle > 0,
                thruster != null ? thruster.velocity * throttle : 0, tank != null ? tank.velocity : 0);

        if (mode == JetpackMode.GLIDE) useUpFuel = false;

        props.jetpackPowered = hasFuel && useUpFuel;

        if (useUpFuel && hasFuel && throttle > 0) setFuel(stack, getFuel(stack) - getFuelConsumption(stack));

        if (player.getDeltaMovement().y > -0.2) player.fallDistance = 0F;
    }

    protected static CompoundTag data(ItemStack stack) {
        return ModDataComponents.PERSISTENT_DATA.getOr(stack, new CompoundTag());
    }

    protected static void edit(ItemStack stack, Consumer<CompoundTag> change) {
        CompoundTag current = data(stack);
        CompoundTag tag = current.copy();
        change.accept(tag);
        if (!tag.equals(current)) ModDataComponents.PERSISTENT_DATA.set(stack, tag);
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
        if (isPartInstalled(stack, EnumJetpackPart.WINGS_LMG)) return EnumJetpackPart.WINGS_LMG;
        if (isPartInstalled(stack, EnumJetpackPart.WINGS_HMG)) return EnumJetpackPart.WINGS_HMG;
        if (isPartInstalled(stack, EnumJetpackPart.WINGS_LASER)) return EnumJetpackPart.WINGS_LASER;
        if (isPartInstalled(stack, EnumJetpackPart.WINGS_ROCKET)) return EnumJetpackPart.WINGS_ROCKET;
        if (isPartInstalled(stack, EnumJetpackPart.WINGS_BOMB)) return EnumJetpackPart.WINGS_BOMB;
        return null;
    }

    public static EnumJetpackPart getInstalledThruster(ItemStack stack) {
        if (isPartInstalled(stack, EnumJetpackPart.THRUSTER_LARGE)) return EnumJetpackPart.THRUSTER_LARGE;
        if (isPartInstalled(stack, EnumJetpackPart.THRUSTERS)) return EnumJetpackPart.THRUSTERS;
        return null;
    }

    /** In µB per tick at the current throttle. */
    public static int getFuelConsumption(ItemStack stack) {
        EnumJetpackPart thruster = getInstalledThruster(stack);
        if (thruster == null) return 0;
        return (int) Math.ceil(1_000 * thruster.fuelUsageMult * getThrottle(stack));
    }

    public static boolean hasFuel(ItemStack stack) {
        return getFuel(stack) >= getFuelConsumption(stack);
    }

    /** In µB, a multiple of 1,000. */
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

    /** Takes mB, stores µB; a part-used mB counts as loaded. */
    @Override
    public int tryFill(FluidType type, int mb, ItemStack stack) {
        if (!acceptsFluid(type, stack)) return mb;
        int fillMB = (int) Math.ceil(getFuel(stack) / 1000D);
        int req = getMaxFuel(stack) / 1000 - fillMB;
        int toFill = Math.min(mb, req);
        setFuel(stack, getFuel(stack) + toFill * 1000);
        return mb - toFill;
    }

    @Override public boolean providesFluid(FluidType type, ItemStack stack) { return false; }
    @Override public int tryEmpty(FluidType type, int amount, ItemStack stack) { return 0; }
    @Override public FluidType getFirstFluidType(ItemStack stack) { return null; }
    @Override public int getFill(ItemStack stack) { return 0; }

    @Override
    public void addInformation(ItemStack stack, List<Component> tooltip) {
        EnumJetpackPart tank = getInstalledTank(stack);
        if (tank != null) {
            tooltip.add(Component.literal(tank.tankType().getDisplayNameString() + ": " + getFuel(stack) / 1000
                    + "mB / " + getMaxFuel(stack) / 1000 + "mB").withStyle(ChatFormatting.AQUA));
        }
        for (EnumJetpackPart part : EnumJetpackPart.VALUES) {
            if (!isPartInstalled(stack, part)) continue;
            tooltip.add(Component.literal("- ").append(new ItemStack(ModArmorItems.jetpack_part(part)).getHoverName())
                    .withStyle(ChatFormatting.RED));
        }
        addDescLines(tooltip, getDescriptionId() + ".desc");
        tooltip.add(Component.translatable("armorMod.applicableTo").withStyle(ChatFormatting.DARK_PURPLE));
        tooltip.add(Component.literal("  ").append(Component.translatable("armorMod.chestplates")));
        tooltip.add(Component.translatable("desc.applicableslot").withStyle(ChatFormatting.DARK_PURPLE));
        tooltip.add(Component.literal("  ").append(Component.translatable("armorMod.type.chestplate")));
    }

    /** 1.7 {@code addDesc}: the installed jetpack's line in its chestplate's tooltip. */
    @Override
    public void addArmorModDescription(List<Component> tooltip, ItemStack stack, ItemStack armor) {
        EnumJetpackPart tank = getInstalledTank(stack);
        Component name = stack.getHoverName();
        if (tank == null) {
            tooltip.add(name.copy().withStyle(ChatFormatting.RED));
            return;
        }
        tooltip.add(Component.empty().append(name).append(" (" + getFuel(stack) / 1000 + "mB / "
                + getMaxFuel(stack) / 1000 + "mB " + tank.tankType().getDisplayNameString() + ")")
                .withStyle(ChatFormatting.RED));
    }

    /** 1.7 {@code autoBreakWithParagraphs} of a description key: one yellow line per {@code $} paragraph. */
    public static void addDescLines(List<Component> tooltip, String key) {
        for (String line : Component.translatable(key).getString().split("[$]")) {
            tooltip.add(Component.literal(line).withStyle(ChatFormatting.YELLOW));
        }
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
        boolean hasThrust = getInstalledThruster(jetpack) != null && getInstalledTank(jetpack) != null;
        EnumJetpackPart flightModel = getInstalledFlightModel(jetpack);
        return switch (mode) {
            case STABILIZER_HOVER, STABILIZER -> hasThrust && flightModel == EnumJetpackPart.STABILIZER;
            case POWERED_GLIDER -> hasThrust && flightModel != null && flightModel.isWings();
            case GLIDE -> flightModel != null && flightModel.isWings();
            default -> hasThrust;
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

    public static int getCooldown(ItemStack stack) {
        return Tags.getIntOr(data(stack), KEY_COOLDOWN, 0);
    }

    public static void setCooldown(ItemStack stack, int cooldown) {
        edit(stack, tag -> tag.putInt(KEY_COOLDOWN, cooldown));
    }

    public static int getShotsFired(ItemStack stack) {
        return Tags.getIntOr(data(stack), KEY_SHOTSFIRED, 0);
    }

    public static void setShotsFired(ItemStack stack, int shots) {
        edit(stack, tag -> tag.putInt(KEY_SHOTSFIRED, shots));
    }

    /** 0 to 1; saved as its complement so a new jetpack starts at full throttle. */
    public static double getThrottle(ItemStack stack) {
        return 1D - Tags.getDoubleOr(data(stack), KEY_THROTTLE, 0D);
    }

    public static void setThrottle(ItemStack stack, double throttle) {
        double clamped = Mth.clamp(throttle, 0D, 1D);
        edit(stack, tag -> tag.putDouble(KEY_THROTTLE, 1D - clamped));
    }

    /** Steps to the next mode the installed parts support. */
    public static void cycleMode(ServerPlayer player, ItemStack stack) {
        int modeIndex = getMode(stack).ordinal();
        for (int i = 0; i < JetpackMode.VALUES.length; i++) {
            modeIndex++;
            JetpackMode nextMode = JetpackMode.VALUES[Math.abs(modeIndex % JetpackMode.VALUES.length)];
            if (supportsMode(stack, nextMode)) {
                setMode(stack, nextMode);
                return;
            }
        }
    }

    public static void onCycleKeybind(ServerPlayer player) {
        ItemStack jetpack = JetpackPart.getWornJetpack(player);
        if (jetpack.isEmpty()) return;
        cycleMode(player, jetpack);
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (jetpack != chest) ArmorModHandler.applyMod(chest, jetpack);
    }

    public static void onFireKeyHeld(Player player, ItemStack jetpack) {
        JetpackMode mode = getMode(jetpack);
        if (mode != JetpackMode.GLIDE && mode != JetpackMode.POWERED_GLIDER) return;

        EnumJetpackPart wings = getInstalledFlightModel(jetpack);

        if (wings == EnumJetpackPart.WINGS_LMG) JetpackGuns.fireLMG(player, jetpack);
        if (wings == EnumJetpackPart.WINGS_HMG) JetpackGuns.fireHMG(player, jetpack);
        if (wings == EnumJetpackPart.WINGS_LASER) JetpackGuns.fireLaser(player, jetpack);
        if (wings == EnumJetpackPart.WINGS_ROCKET) JetpackGuns.fireRocket(player, jetpack);
        if (wings == EnumJetpackPart.WINGS_BOMB) JetpackGuns.fireBomb(player, jetpack);
    }

    /** Rocket pods and bomb racks load only on the ground. */
    public static void onReload(Player player, ItemStack jetpack) {
        if (!player.onGround()) return;

        EnumJetpackPart wings = getInstalledFlightModel(jetpack);

        if (wings == EnumJetpackPart.WINGS_ROCKET && XFactoryJetpack.MAG_ROCKET.canReload(jetpack, player.getInventory())) {
            XFactoryJetpack.MAG_ROCKET.reloadAction(jetpack, player.getInventory());
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModGunSounds.CANISTER_INSERT.get(), SoundSource.PLAYERS, 1F, 1F);
        }

        if (wings == EnumJetpackPart.WINGS_BOMB && XFactoryJetpack.MAG_BOMB.canReload(jetpack, player.getInventory())) {
            XFactoryJetpack.MAG_BOMB.reloadAction(jetpack, player.getInventory());
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModGunSounds.MAG_INSERT.get(), SoundSource.PLAYERS, 1F, 0.85F);
        }
    }
}
