package com.hbm.platform.neoforge;

//? if neoforge {

import com.hbm.client.HbmClientRegistrations;
import com.hbm.packet.HbmPackets;
//? if >=26.1 {
import com.hbm.client.render.MachineItemModelRenderer;
import net.neoforged.neoforge.client.event.RegisterSpecialModelRendererEvent;
//?}
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

public final class NeoForgeClientInit {

    private NeoForgeClientInit() {}

    public static void init(IEventBus modBus) {
        HbmPackets.registerClientHandlers();
        com.hbm.client.particle.HbmParticleHandlers.register();
        com.hbm.client.ClientGameTime.install();
        HbmClientRegistrations.installTints();
        HbmClientRegistrations.installItemModelProperties();
        HbmClientRegistrations.installEntityEffects();

        modBus.addListener((RegisterGuiLayersEvent event) -> {
            HbmClientRegistrations.registerHud((id, renderer) -> event.registerAboveAll(
                    dev.golem.core.Ids.of("hbm", id),
                    (graphics, deltaTracker) -> renderer.accept(graphics)));
        });

        HbmClientRegistrations.installScreensAndRenderers();
        HbmClientRegistrations.registerBlockColors();

        //? if >=26.1 {
        modBus.addListener((RegisterSpecialModelRendererEvent event) ->
                event.register(MachineItemModelRenderer.ID, MachineItemModelRenderer.Unbaked.MAP_CODEC));
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterItemModelsEvent event) ->
                event.register(MachineItemModelRenderer.CustomItem.ID,
                        MachineItemModelRenderer.CustomItem.Unbaked.MAP_CODEC));
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterItemModelsEvent event) ->
                event.register(MachineItemModelRenderer.ID, MachineItemModelRenderer.Unbaked.MAP_CODEC));
        //?} else {
        /*modBus.addListener((net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent event) ->
                event.registerReloadListener(
                        (net.minecraft.server.packs.resources.ResourceManagerReloadListener)
                                com.hbm.client.render.MachineItemModels::reload));

        modBus.addListener((net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) -> {
            var extension = new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
                private net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer renderer;

                @Override
                public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                    if (renderer == null) {
                        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                        renderer = new net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer(
                                mc.getBlockEntityRenderDispatcher(), mc.getEntityModels()) {
                            @Override
                            public void renderByItem(net.minecraft.world.item.ItemStack stack,
                                                     net.minecraft.world.item.ItemDisplayContext context,
                                                     com.mojang.blaze3d.vertex.PoseStack poseStack,
                                                     net.minecraft.client.renderer.MultiBufferSource buffers,
                                                     int light, int overlay) {
                                com.hbm.client.render.MachineItemRenderers.render(stack, context, poseStack, buffers, light, overlay);
                            }
                        };
                    }
                    return renderer;
                }
            };
            com.hbm.client.render.MachineItemNamespaces.bind(namespace ->
                    net.minecraft.core.registries.BuiltInRegistries.ITEM.entrySet().stream()
                            .filter(e -> e.getKey().location().getNamespace().equals(namespace))
                            .forEach(e -> event.registerItem(extension, e.getValue())));
            com.hbm.client.render.MachineItemNamespaces.bind(null);
        });
        *///?}
    }
}
//?}
