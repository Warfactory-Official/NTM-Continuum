package com.hbm.inventory.container;

import com.hbm.inventory.ModMenus;
import com.hbm.tileentity.network.TileEntityRadioTorchRelay;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The slotless menu behind 1.7's {@code GUIScreenRadioTorchRelay}. */
public final class RadioRelayMenu extends AbstractContainerMenu {

    private final @Nullable TileEntityRadioTorchRelay relay;

    public RadioRelayMenu(int id, Inventory inventory, BlockPos pos) {
        this(id, inventory, inventory.player.level().getBlockEntity(pos) instanceof TileEntityRadioTorchRelay relay
                ? relay : null);
    }

    public RadioRelayMenu(int id, Inventory inventory, @Nullable TileEntityRadioTorchRelay relay) {
        super(ModMenus.RADIO_RELAY.get(), id);
        this.relay = relay;
    }

    public @Nullable TileEntityRadioTorchRelay relay() {
        return relay;
    }

    @Override
    public boolean stillValid(Player player) {
        return relay != null && !relay.isRemoved() && player.distanceToSqr(relay.getBlockPos().getCenter()) <= 64D;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
