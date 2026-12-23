package com.hbm.client.render.item;

import com.hbm.client.render.armor.JetpackModularRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.golem.core.render.SubmitSink;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** 1.7 {@code JetpackModular.getRenderer}, an {@code ItemRenderBase} drawing the installed parts. */
final class ItemRenderJetpackModular implements CustomItemRenderer {

    @Override
    public boolean handles(ItemStack stack, Type type) {
        return true;
    }

    @Override
    public void render(ItemStack stack, Type type, PoseStack pose, SubmitSink sink, int light, int overlay,
                       @Nullable LivingEntity owner) {
        pose.pushPose();
        if (type == Type.INVENTORY) {
            pose.scale(1.125F, 1.125F, 1.125F);
            pose.translate(3F, -13F, 0F);
        } else {
            pose.translate(0F, -6F, 1F);
            pose.scale(0.375F, 0.375F, 0.375F);
        }
        JetpackModularRenderer.renderFromItem(pose, sink, stack, true, light, 0D, false);
        pose.popPose();
    }
}
