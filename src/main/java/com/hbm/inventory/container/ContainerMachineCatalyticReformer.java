package com.hbm.inventory.container;

import com.hbm.inventory.ModMenus;
import com.hbm.items.ModItems;
import com.hbm.items.machine.IItemFluidId;
import com.hbm.lib.Library;
import com.hbm.tileentity.machine.oil.TileEntityMachineCatalyticReformer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

/** Menu for the catalytic reformer, 1.12.2 {@code ContainerMachineCatalyticReformer} layout (176×238). */
public class ContainerMachineCatalyticReformer extends AbstractContainerMenu {

    public static final int MACHINE_SLOTS = 11;

    protected final Container machine;
    protected final @Nullable TileEntityMachineCatalyticReformer te;

    public ContainerMachineCatalyticReformer(int id, Inventory playerInv, BlockPos pos) {
        this(id, playerInv, resolve(playerInv, pos));
    }

    public ContainerMachineCatalyticReformer(int id, Inventory playerInv, @Nullable TileEntityMachineCatalyticReformer te) {
        super(ModMenus.MACHINE_CATALYTIC_REFORMER.get(), id);
        this.te = te;
        this.machine = te != null ? te : new SimpleContainer(MACHINE_SLOTS);

        this.addSlot(validated(0, 17, 90));    // battery
        this.addSlot(validated(1, 35, 90));    // input load
        this.addSlot(takeOnly(2, 35, 108));
        this.addSlot(validated(3, 107, 90));   // reformate
        this.addSlot(takeOnly(4, 107, 108));
        this.addSlot(validated(5, 125, 90));   // gas
        this.addSlot(takeOnly(6, 125, 108));
        this.addSlot(validated(7, 143, 90));   // hydrogen
        this.addSlot(takeOnly(8, 143, 108));
        this.addSlot(validated(9, 17, 108));   // fluid identifier
        this.addSlot(validated(10, 71, 36));   // catalyst

        for (int i = 0; i < 3; i++) for (int j = 0; j < 9; j++)
            this.addSlot(new Slot(playerInv, j + i * 9 + 9, 8 + j * 18, 156 + i * 18));
        for (int i = 0; i < 9; i++) this.addSlot(new Slot(playerInv, i, 8 + i * 18, 214));
    }

    protected Slot validated(int index, int x, int y) {
        return new Slot(this.machine, index, x, y) {
            @Override public boolean mayPlace(ItemStack stack) { return ContainerMachineCatalyticReformer.this.machine.canPlaceItem(getContainerSlot(), stack); }
        };
    }

    protected Slot takeOnly(int index, int x, int y) {
        return new Slot(this.machine, index, x, y) {
            @Override public boolean mayPlace(ItemStack stack) { return false; }
        };
    }

    protected static @Nullable TileEntityMachineCatalyticReformer resolve(Inventory playerInv, BlockPos pos) {
        BlockEntity be = playerInv.player.level().getBlockEntity(pos);
        return be instanceof TileEntityMachineCatalyticReformer t ? t : null;
    }

    public @Nullable TileEntityMachineCatalyticReformer getTile() { return te; }

    @Override
    public boolean stillValid(Player player) { return this.machine.stillValid(player); }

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
            } else if (Library.isBattery(stack)) {
                if (!this.moveItemStackTo(stack, 0, 1, false)) return ItemStack.EMPTY;
            } else if (stack.getItem() instanceof IItemFluidId) {
                if (!this.moveItemStackTo(stack, 9, 10, false)) return ItemStack.EMPTY;
            } else if (stack.getItem() == ModItems.catalytic_converter.get()) {
                if (!this.moveItemStackTo(stack, 10, 11, false)) return ItemStack.EMPTY;
            } else {
                if (!this.moveItemStackTo(stack, 1, 2, false)
                        && !this.moveItemStackTo(stack, 3, 4, false)
                        && !this.moveItemStackTo(stack, 5, 6, false)
                        && !this.moveItemStackTo(stack, 7, 8, false)) return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
            else slot.setChanged();
        }
        return result;
    }
}
