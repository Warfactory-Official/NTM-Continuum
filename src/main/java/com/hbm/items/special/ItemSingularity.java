package com.hbm.items.special;

import com.hbm.config.WeaponConfig;
import com.hbm.entity.ModEntities;
import com.hbm.entity.effect.EntityBlackHole;
import com.hbm.entity.effect.EntityRagingVortex;
import com.hbm.entity.effect.EntityVortex;
import com.hbm.explosion.vanillant.ExplosionVNT;
import com.hbm.explosion.vanillant.standard.EntityProcessorCrossSmooth;
import com.hbm.explosion.vanillant.standard.ExplosionEffectWeapon;
import com.hbm.explosion.vanillant.standard.PlayerProcessorStandard;
import com.hbm.items.ModItems;
import dev.golem.core.world.Compat;
import dev.golem.core.world.CompatItem;
import dev.golem.core.world.CompatTooltipContext;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * 1.7 {@code ItemSingularity}, one item per {@link EnumSingularityType}: once a dropped one lands it is used up, the
 * super dense matter in a small blast, the containers by releasing their vortex or black hole.
 */
public final class ItemSingularity extends CompatItem {

    public enum EnumSingularityType {
        PROTO, STANDARD, BHOLE, SPARK
    }

    private final EnumSingularityType type;

    public ItemSingularity(Item.Properties properties, EnumSingularityType type) {
        super(properties);
        this.type = type;
    }

    public EnumSingularityType type() {
        return type;
    }

    /** Called from the loader's item-entity tick hook; 1.7 {@code onEntityItemUpdate}. */
    public static void tickDropped(ItemEntity entity) {
        if (!(entity.getItem().getItem() instanceof ItemSingularity singularity) || !entity.onGround()
                || !WeaponConfig.dropSing || !(entity.level() instanceof ServerLevel level)) return;

        double x = entity.getX(), y = entity.getY(), z = entity.getZ();
        EntityBlackHole bhole = switch (singularity.type) {
            case PROTO -> {
                ExplosionVNT vnt = new ExplosionVNT(level, x, y, z, 5F);
                vnt.setEntityProcessor(new EntityProcessorCrossSmooth(0.5, 250).setupPiercing(15F, 0.5F));
                vnt.setPlayerProcessor(new PlayerProcessorStandard());
                vnt.setSFX(new ExplosionEffectWeapon(5, 1F, 0.5F));
                vnt.explode();
                yield null;
            }
            case STANDARD -> new EntityVortex(ModEntities.VORTEX.get(), level, 1.5F);
            case BHOLE -> new EntityBlackHole(ModEntities.BLACK_HOLE.get(), level, 1.5F);
            case SPARK -> new EntityRagingVortex(ModEntities.RAGING_VORTEX.get(), level, 3.5F);
        };

        if (bhole != null) {
            bhole.setPos(x, y, z);
            level.addFreshEntity(bhole);
        }
        entity.discard();
    }

    @Override
    protected void appendCompatHoverText(ItemStack stack, CompatTooltipContext context,
                                         List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("[").withStyle(ChatFormatting.RED)
                .append(Component.translatable("trait.drop").withStyle(ChatFormatting.RED))
                .append(Component.literal("]").withStyle(ChatFormatting.RED)));
    }

    /** 1.7 {@code setContainerItem(nuclear_waste)} and a stack size of 1. */
    public static Item.Properties properties(Item.Properties properties) {
        return Compat.craftingRemainder(properties, ModItems.nuclear_waste.get()).stacksTo(1);
    }
}
