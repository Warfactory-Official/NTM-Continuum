package com.hbm.hazard.type;

import dev.golem.core.world.Protection;
import java.util.List;

import com.hbm.config.RadiationConfig;
import com.hbm.explosion.ExplosionNukeGeneric;
import com.hbm.handler.radiation.ChunkRadiationManager;
import com.hbm.hazard.modifier.IHazardModifier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Dropped radioactive material contaminates the ground around it (chunk radiation + waste transform).
 */
public class HazardTypeContaminating implements IHazardType {

    private static final int MAX_RADIUS = 500;

    private static int computeRadius(double level) {
        return (int) Math.min(Math.sqrt(level) + 0.5D, MAX_RADIUS);
    }

    @Override
    public void onUpdate(LivingEntity target, double level, ItemStack stack) {
    }

    @Override
    public void updateEntity(ItemEntity item, double level) {
        if (!RadiationConfig.enableContaminationOnGround) return;
        if (item == null) return;

        Level world = item.level();
        if (world.isClientSide()) return;

        if (item.onGround()) {
            BlockPos pos = item.blockPosition();
            int radius = computeRadius(level);
            if (radius > 1) {
                ChunkRadiationManager.proxy.incrementRad(world, pos, level);
                ExplosionNukeGeneric.transformWaste(world, Protection.Source.NONE, pos, radius);
            }
            item.discard();
        }
    }

    @Override
    public void addHazardInformation(Player player, List<Component> list, double level, ItemStack stack, List<IHazardModifier> modifiers) {
        if (!RadiationConfig.enableContaminationOnGround) return;
        int radius = computeRadius(level);
        if (radius > 1) {
            list.add(Component.literal("[").append(Component.translatable("trait.contaminating")).append(Component.literal("]")).withStyle(ChatFormatting.DARK_GREEN));
            list.add(Component.literal(" ").append(Component.translatable("trait.contaminating.radius", radius)).withStyle(ChatFormatting.GREEN));
        }
    }
}
