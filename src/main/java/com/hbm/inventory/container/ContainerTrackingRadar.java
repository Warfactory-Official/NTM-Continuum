package com.hbm.inventory.container;

import com.hbm.blocks.machine.ModMachineBlocks;
import com.hbm.inventory.ModMenus;
import com.hbm.tileentity.machine.TileEntityMachineTrackingRadar;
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
import org.jspecify.annotations.Nullable;

/** 1.7 {@code ContainerTrackingRadar}: the battery at (232,108) and the player inventory at (48,158). */
public class ContainerTrackingRadar extends AbstractContainerMenu {

    protected final ContainerLevelAccess access;
    protected final @Nullable TileEntityMachineTrackingRadar tile;

    public ContainerTrackingRadar(int containerId, Inventory playerInventory, BlockPos pos) {
        this(containerId, playerInventory,
                playerInventory.player.level().getBlockEntity(pos) instanceof TileEntityMachineTrackingRadar radar ? radar : null,
                ContainerLevelAccess.create(playerInventory.player.level(), pos));
    }

    public ContainerTrackingRadar(int containerId, Inventory playerInventory, TileEntityMachineTrackingRadar tile) {
        this(containerId, playerInventory, tile, ContainerLevelAccess.create(tile.getLevel(), tile.getBlockPos()));
    }

    protected ContainerTrackingRadar(int containerId, Inventory playerInventory,
                                   @Nullable TileEntityMachineTrackingRadar tile, ContainerLevelAccess access) {
        super(ModMenus.MACHINE_TRACKING_RADAR.get(), containerId);
        this.tile = tile;
        this.access = access;
        Container machine = tile != null ? tile : new SimpleContainer(1);

        addSlot(new ContainerLaunchpadSoyuz.MachineSlot(machine, 0, 232, 108));

        Compat.addPlayerInventory(this::addSlot, playerInventory, 48, 158);
    }

    public @Nullable TileEntityMachineTrackingRadar getTile() {
        return tile;
    }

    @Override
    public boolean stillValid(Player player) {
        return Containers.stillValidMultiblock(access, player, ModMachineBlocks.machine_tracking_radar.get());
    }

    // 1.7 ContainerBase.transferStackInSlot: machine to player, player into the machine's slots
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            if (index < 1) {
                if (!moveItemStackTo(stack, 1, this.slots.size(), true)) return ItemStack.EMPTY;
            } else if (!moveItemStackTo(stack, 0, 1, false)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
            else slot.setChanged();
        }
        return result;
    }
}
