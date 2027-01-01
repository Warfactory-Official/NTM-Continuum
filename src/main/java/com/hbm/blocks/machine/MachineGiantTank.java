package com.hbm.blocks.machine;

import com.hbm.api.energymk2.IEnergyConnectorBlock;
import com.hbm.api.fluidmk2.IFluidConnectorBlockMK2;
import com.hbm.blocks.multiblock.BlockMultiblockMachine;
import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ModDataComponents;
import com.hbm.items.machine.IItemFluidId;
import com.hbm.tileentity.machine.TileEntityMachineGiantTank;
import dev.golem.core.world.Compat;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.LootParams;

import java.util.List;
import org.jspecify.annotations.Nullable;

/** Common block-level connector, comparator, and interaction behavior for the Big Ass Tank and the BAT-9000. */
public abstract class MachineGiantTank extends BlockMultiblockMachine
        implements IFluidConnectorBlockMK2, WorldlyContainerHolder {

    protected MachineGiantTank(Properties properties) {
        super(properties);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide() || !ModDataComponents.FLUID_AMOUNT.has(stack)) return;
        BlockPos core = MultiblockSurface.coreOfAny(level, pos);
        if (core == null || !(level.getBlockEntity(core) instanceof TileEntityMachineGiantTank tank)) return;

        tank.setTankType(ModDataComponents.fluid(stack));
        tank.tankNew.withPressure(ModDataComponents.fluidPressure(stack));
        tank.tankNew.setFill(Math.max(0, Math.min(tank.tankNew.getMaxFill(), ModDataComponents.fluidAmount(stack))));
        tank.mode = (short) Math.max(0, Math.min(3, ModDataComponents.GIANT_TANK_MODE.getOr(stack, 0)));
        tank.setChanged();
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        ItemStack stack = new ItemStack(this);
        BlockPos origin = BlockPos.containing(params.getParameter(LootContextParams.ORIGIN));
        BlockPos core = MultiblockSurface.coreOfAny(params.getLevel(), origin);
        if (core != null && params.getLevel().getBlockEntity(core) instanceof TileEntityMachineGiantTank tank
                && tank.tankNew.getFill() > 0) {
            ModDataComponents.fluid(stack, tank.tankNew.getTankType());
            ModDataComponents.fluidAmount(stack, tank.tankNew.getFill());
            if (tank.tankNew.getPressure() != 0) ModDataComponents.fluidPressure(stack, tank.tankNew.getPressure());
            ModDataComponents.GIANT_TANK_MODE.set(stack, (int) tank.mode);
        }
        return List.of(stack);
    }

    @Override
    public WorldlyContainer getContainer(BlockState state, LevelAccessor level, BlockPos pos) {
        BlockPos core = MultiblockSurface.coreOfAny(level, pos);
        return core != null && level.getBlockEntity(core) instanceof WorldlyContainer container ? container : null;
    }

    @Override
    public boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int onAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return MultiblockSurface.coreEntity(level, pos) instanceof TileEntityMachineGiantTank tank
                ? tank.tankNew.getRedstoneComparatorPower() : 0;
    }

    /** 1.7 {@code onBlockActivated}: a sneak-click with a fluid identifier sets the tank's type. */
    @Override
    protected InteractionResult onUseItem(BlockState state, Level level, BlockPos pos, Player player,
                                          InteractionHand hand, ItemStack stack, BlockHitResult hit) {
        if (!player.isShiftKeyDown() || !(stack.getItem() instanceof IItemFluidId identifier)) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        if (!level.isClientSide() && MultiblockSurface.coreEntity(level, pos) instanceof TileEntityMachineGiantTank tank) {
            BlockPos core = tank.getBlockPos();
            FluidType type = identifier.getType(level, core.getX(), core.getY(), core.getZ(), stack);
            tank.setTankType(type);
            Compat.systemMessage(player, Component.literal("Changed type to ")
                    .withStyle(ChatFormatting.YELLOW).append(type.getDisplayName()).append("!"));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult onUseWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                                  BlockHitResult hit) {
        if (player.isShiftKeyDown()) return InteractionResult.SUCCESS;
        return super.onUseWithoutItem(state, level, pos, player, hit);
    }
}
