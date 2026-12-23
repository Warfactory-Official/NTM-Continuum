package com.hbm.inventory.container;

import com.hbm.util.InventoryUtil;
import com.hbm.api.energymk2.IBatteryItem;
import com.hbm.inventory.SlotCraftingOutput;
import com.hbm.items.machine.ItemBlueprints;
import com.hbm.items.machine.ItemMachineUpgrade;
import dev.golem.core.world.Compat;
import com.hbm.blocks.machine.ModMachineBlocks;
import com.hbm.inventory.ModMenus;
import com.hbm.tileentity.machine.TileEntityMachineChemicalPlant;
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

/**
 * Menu for the chemical plant: battery, template, 2 upgrades, 3 item-in, 3 item-out, 3 fluid-in load
 * (+3 emptied-bucket out), 3 fluid-out load (+3 filled-bucket out), and the player inventory. Output and
 * "bucket out" slots are take-only. Layout mirrors the 1.12.2 {@code ContainerMachineChemicalPlant}.
 */
public class ContainerMachineChemicalPlant extends AbstractContainerMenu {

    public static final int MACHINE_SLOTS = 22;

    protected final Container machine;
    protected final ContainerLevelAccess access;
    protected final @Nullable TileEntityMachineChemicalPlant chemplant;

    /** Client-side: resolve the BlockEntity by position. */
    public ContainerMachineChemicalPlant(int containerId, Inventory playerInventory, BlockPos pos) {
        this(containerId, playerInventory, resolve(playerInventory, pos), ContainerLevelAccess.create(playerInventory.player.level(), pos));
    }

    /** Server-side: bound to the live BlockEntity. */
    public ContainerMachineChemicalPlant(int containerId, Inventory playerInventory, TileEntityMachineChemicalPlant machine) {
        this(containerId, playerInventory, machine, ContainerLevelAccess.create(machine.getLevel(), machine.getBlockPos()));
    }

    protected ContainerMachineChemicalPlant(int containerId, Inventory playerInventory, @Nullable TileEntityMachineChemicalPlant machine, ContainerLevelAccess access) {
        super(ModMenus.MACHINE_CHEMICAL_PLANT.get(), containerId);
        this.chemplant = machine;
        this.machine = machine != null ? machine : new SimpleContainer(MACHINE_SLOTS);
        this.access = access;

        this.addSlot(validated(0, 152, 81));   // battery
        this.addSlot(validated(1, 35, 126));    // template
        this.addSlot(validated(2, 152, 108));   // upgrade
        this.addSlot(validated(3, 152, 126));   // upgrade

        for (int i = 0; i < 3; i++) this.addSlot(validated(4 + i, 8 + i * 18, 99));   // item input
        for (int i = 0; i < 3; i++) this.addSlot(new SlotCraftingOutput(playerInventory.player, this.machine, 7 + i, 80 + i * 18, 99)); // item output, 1.7 addOutputSlots
        for (int i = 0; i < 3; i++) this.addSlot(validated(10 + i, 8 + i * 18, 54));  // fluid-in load
        for (int i = 0; i < 3; i++) this.addSlot(takeOnly(13 + i, 8 + i * 18, 72));   // emptied bucket out
        for (int i = 0; i < 3; i++) this.addSlot(validated(16 + i, 80 + i * 18, 54)); // fluid-out load
        for (int i = 0; i < 3; i++) this.addSlot(takeOnly(19 + i, 80 + i * 18, 72));  // filled bucket out

        Compat.addPlayerInventory(this::addSlot, playerInventory, 8, 174);
    }

    protected Slot validated(int index, int x, int y) {
        return new Slot(this.machine, index, x, y) {
            @Override public boolean mayPlace(ItemStack stack) { return ContainerMachineChemicalPlant.this.machine.canPlaceItem(getContainerSlot(), stack); }
        };
    }

    protected Slot takeOnly(int index, int x, int y) {
        return new Slot(this.machine, index, x, y) {
            @Override public boolean mayPlace(ItemStack stack) { return false; }
        };
    }

    protected static @Nullable TileEntityMachineChemicalPlant resolve(Inventory playerInventory, BlockPos pos) {
        BlockEntity be = playerInventory.player.level().getBlockEntity(pos);
        return be instanceof TileEntityMachineChemicalPlant machine ? machine : null;
    }

    /** The live (client) BlockEntity, for the screen to read power/progress/tanks/recipe. */
    public @Nullable TileEntityMachineChemicalPlant getChemplant() {
        return chemplant;
    }

    @Override
    public boolean stillValid(Player player) {
        return Containers.stillValidMultiblock(access, player, ModMachineBlocks.machine_chemical_plant.get());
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
                if (!this.moveItemStackTo(stack, invStart, invEnd, true)) return ItemStack.EMPTY;
            } else if (result.getItem() instanceof IBatteryItem) {
                if (!this.moveItemStackTo(stack, 0, 1, false)) return ItemStack.EMPTY;
            } else if (result.getItem() instanceof ItemBlueprints) {
                if (!this.moveItemStackTo(stack, 1, 2, false)) return ItemStack.EMPTY;
            } else if (result.getItem() instanceof ItemMachineUpgrade) {
                if (!this.moveItemStackTo(stack, 2, 4, false)) return ItemStack.EMPTY;
            } else if (!InventoryUtil.mergeItemStack(this.slots, stack, 4, 7, false)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
            else slot.setChanged();
            slot.onTake(player, result); // 1.7 transferStackInSlot: slot.onPickupFromSlot (SlotCraftingOutput)
        }
        return result;
    }
}
