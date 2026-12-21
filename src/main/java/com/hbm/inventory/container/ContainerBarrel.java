package com.hbm.inventory.container;

import com.hbm.tileentity.machine.storage.TileEntityBarrel;
import com.hbm.util.InventoryUtil;
import dev.golem.core.world.Compat;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;
import com.hbm.inventory.ModFluidNetMenus;

/**
 * The 1.7 {@code ContainerBarrel}: six machine slots at the 1.7 positions (identifier in/out at x=8,
 * drain in/out at x=35, fill in/out at x=125; rows y=17/53) plus the player inventory at (8, 84). The
 * output row is take-only. The mode button reaches the tile through {@link #clickMenuButton}, the 1.7 {@code AuxButtonPacket}.
 */
public class ContainerBarrel extends AbstractContainerMenu {

    public static final int MACHINE_SLOTS = 6;

    protected final Container machine;
    protected final ContainerLevelAccess access;
    protected final @Nullable TileEntityBarrel barrel;

    public ContainerBarrel(int containerId, Inventory playerInventory, BlockPos pos) {
        this(containerId, playerInventory, resolve(playerInventory, pos), ContainerLevelAccess.create(playerInventory.player.level(), pos));
    }

    public ContainerBarrel(int containerId, Inventory playerInventory, TileEntityBarrel barrel) {
        this(containerId, playerInventory, barrel, ContainerLevelAccess.create(barrel.getLevel(), barrel.getBlockPos()));
    }

    protected ContainerBarrel(int containerId, Inventory playerInventory, @Nullable TileEntityBarrel barrel, ContainerLevelAccess access) {
        super(ModFluidNetMenus.BARREL.get(), containerId);
        this.barrel = barrel;
        this.machine = barrel != null ? barrel : new SimpleContainer(MACHINE_SLOTS);
        this.access = access;

        // 1.7 SlotNonRetarded inputs (the identifier slot takes identifiers, the bays anything) and take-only outputs.
        this.addSlot(new MachineSlot(this.machine, 0, 8, 17));
        this.addSlot(new PneumaticMenuBase.SlotTakeOnly(this.machine, 1, 8, 53));
        this.addSlot(new MachineSlot(this.machine, 2, 53 - 18, 17));
        this.addSlot(new PneumaticMenuBase.SlotTakeOnly(this.machine, 3, 53 - 18, 53));
        this.addSlot(new MachineSlot(this.machine, 4, 125, 17));
        this.addSlot(new PneumaticMenuBase.SlotTakeOnly(this.machine, 5, 125, 53));

        Compat.addPlayerInventory(this::addSlot, playerInventory, 8, 84);
    }

    protected static @Nullable TileEntityBarrel resolve(Inventory playerInventory, BlockPos pos) {
        BlockEntity be = playerInventory.player.level().getBlockEntity(pos);
        return be instanceof TileEntityBarrel barrel ? barrel : null;
    }

    public @Nullable TileEntityBarrel getBarrel() {
        return barrel;
    }

    /** Button 0 = cycle the I/O mode (1.7 AuxButtonPacket id 0). */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == 0 && barrel != null) {
            barrel.cycleMode();
            return true;
        }
        return false;
    }

    @Override
    public boolean stillValid(Player player) {
        return access.evaluate((level, pos) -> level.getBlockEntity(pos) instanceof TileEntityBarrel
                && player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= 64.0D, true);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            int invStart = MACHINE_SLOTS;
            int invEnd = MACHINE_SLOTS + 36;
            if (index < invStart) {
                if (!InventoryUtil.mergeItemStack(this.slots, stack, invStart, invEnd, true)) return ItemStack.EMPTY;
            } else if (!InventoryUtil.mergeItemStack(this.slots, stack, 0, MACHINE_SLOTS, false)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
            else slot.setChanged();
            slot.onTake(player, stack);
        }
        return result;
    }

    /** 1.7 {@code SlotNonRetarded}: a slot that asks the barrel what it accepts. */
    protected static class MachineSlot extends Slot {
        MachineSlot(Container container, int index, int x, int y) { super(container, index, x, y); }
        @Override public boolean mayPlace(ItemStack stack) { return this.container.canPlaceItem(this.getContainerSlot(), stack); }
    }
}
