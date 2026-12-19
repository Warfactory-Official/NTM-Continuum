package com.hbm.handler;

import com.hbm.items.special.ItemCell;
import com.hbm.items.tool.ItemDropDetonator;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;

/** Dropped-item behaviors for dead-man detonators and antimatter cells. */
public final class ExplosivesEntityHooks {
    private ExplosivesEntityHooks() {}

    public static void tick(Entity entity) {
        if (entity.level().isClientSide()) return;
        if (entity instanceof ItemEntity item) {
            ItemDropDetonator.tickDropped(item);
            ItemCell.tickDropped(item);
        }
    }
}
