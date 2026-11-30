package com.hbm.items.special;

import com.hbm.entity.EntityHbmProps;
import com.hbm.extprop.HbmPlayerProps;
import com.hbm.items.weapon.sedna.factory.GunFactory;
import com.hbm.sound.ModDoorSounds;
import dev.golem.core.world.CompatItem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 1.7 {@code ModEventHandler.onItemEntityPickedUp} for the GLOB secret: a picked up glob is counted and vanishes, and the
 * tenth one grants a corrupted gun. 1.7 cancels the pickup; here the stack is consumed on its first inventory tick.
 */
public class ItemSecretGlob extends CompatItem {

    public ItemSecretGlob(Properties properties) {
        super(properties);
    }

    @Override
    protected void compatInventoryTick(ItemStack stack, ServerLevel level, Entity owner, EquipmentSlot slot,
                                       boolean held) {
        if (!(owner instanceof Player player) || stack.isEmpty()) return;
        EntityHbmProps data = HbmPlayerProps.getData(player);
        int before = data.globsCollected;
        data.globsCollected += stack.getCount();
        stack.setCount(0);
        if (before < 10 && data.globsCollected >= 10) GunFactory.grantCorruptedItem(player);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), ModDoorSounds.PIN_UNLOCK.get(),
                SoundSource.PLAYERS, 1.0F, 1.0F);
    }
}
