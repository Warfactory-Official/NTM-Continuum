package com.hbm.client.render.item;

import com.hbm.client.render.armor.JetpackModularRenderer;
import com.hbm.items.armor.jetpack.JetpackPart;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.golem.core.render.SubmitSink;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** 1.7 {@code JetpackPart.getRenderer}: the part on the jetpack's base, wings spread. */
final class ItemRenderJetpackPart implements CustomItemRenderer {

    @Override
    public boolean handles(ItemStack stack, Type type) {
        return stack.getItem() instanceof JetpackPart;
    }

    @Override
    public void render(ItemStack stack, Type type, PoseStack pose, SubmitSink sink, int light, int overlay,
                       @Nullable LivingEntity owner) {
        pose.pushPose();
        if (type == Type.INVENTORY) {
            pose.translate(5F, 13F, 0F);
        } else {
            pose.translate(1F, 2F, 1F);
            pose.scale(0.25F, 0.25F, 0.25F);
        }
        JetpackModularRenderer.renderPart(pose, sink, ((JetpackPart) stack.getItem()).part, light);
        pose.popPose();
    }
}
