package com.hbm.client;

import com.hbm.Constants;
import com.hbm.client.particle.DebrisParticles;
import com.hbm.client.render.HbmBlockColors;
import com.hbm.client.render.HbmBlockEntityRenderers;
import com.hbm.client.render.HbmEntityRenderers;
import com.hbm.inventory.ModMenus;
import com.hbm.inventory.gui.GUINukeBoy;
import com.hbm.inventory.gui.GUINukeGadget;
import com.hbm.inventory.gui.GUINukeMan;
import com.hbm.inventory.gui.GUINukeN2;
import com.hbm.inventory.gui.GUINukeTsar;
import com.hbm.items.ModelState;
import dev.golem.core.client.ClientRegistrations;
import dev.golem.core.client.ItemModelProperties;
import dev.golem.core.fluid.TokenFluids;
import dev.golem.core.render.CompatBERProvider;
import dev.golem.core.render.CompatRenderState;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class HbmClientRegistrations {

    private HbmClientRegistrations() {}

    @FunctionalInterface
    public interface ScreenSink {
        <M extends AbstractContainerMenu, U extends AbstractContainerScreen<M>> void register(
                MenuType<M> menu, MenuScreens.ScreenConstructor<M, U> factory);
    }

    @FunctionalInterface
    public interface HudSink {
        void register(String id, Consumer<GuiGraphicsExtractor> renderer);
    }

    public static void registerScreens(ScreenSink sink) {
        sink.register(ModMenus.NUKE_MAN.get(), GUINukeMan::new);
        sink.register(ModMenus.NUKE_N2.get(), GUINukeN2::new);
        sink.register(ModMenus.NUKE_BOY.get(), GUINukeBoy::new);
        sink.register(ModMenus.NUKE_GADGET.get(), GUINukeGadget::new);
        sink.register(ModMenus.NUKE_TSAR.get(), GUINukeTsar::new);
        BombClientRegistrations.registerScreens(sink);
        Bombs2ClientRegistrations.registerScreens(sink);
    }

    public static void registerHud(HudSink sink) {
        sink.register("rad_counter", RadCounterOverlay::render);
        sink.register("nuke_flash", NukeScreenEffects::render);
    }

    public static void installScreensAndRenderers() {
        ClientRegistrations.screens(screens -> registerScreens(screens::register));
        ClientRegistrations.renderers(renderers -> registerRenderers(
                new HbmBlockEntityRenderers.Sink() {
                    @Override
                    public <T extends BlockEntity, S extends CompatRenderState> void register(
                            BlockEntityType<? extends T> type, CompatBERProvider<T, S> provider) {
                        renderers.blockEntity(type, provider);
                    }
                }, new HbmEntityRenderers.Sink() {
                    @Override
                    public <T extends Entity> void register(
                            EntityType<? extends T> type, EntityRendererProvider<T> provider) {
                        renderers.entity(type, provider);
                    }
                }));
    }

    public static void registerRenderers(HbmBlockEntityRenderers.Sink blockEntities,
            HbmEntityRenderers.Sink downstream) {
        HbmBlockEntityRenderers.registerAll(blockEntities);
        BombClientRegistrations.registerBlockEntityRenderers(blockEntities);
        Bombs2ClientRegistrations.registerRenderers(blockEntities);

        Set<EntityType<?>> bound = new HashSet<>();
        HbmEntityRenderers.Sink entities = HbmEntityRenderers.recording(downstream, bound);
        HbmEntityRenderers.registerAll(entities);
        HbmEntityRenderers.verifyCoverage(bound);
    }

    public static void installTints() {
        TokenFluids.installClient();
    }

    public static void installItemModelProperties() {
        ItemModelProperties.register(Constants.MOD_ID, "model_state", ModelState::of);
    }

    public static void registerBlockColors() {
        HbmBlockColors.registerAll();
    }

    public static void installEntityEffects() {
        ClientEffects.install();
        DebrisParticles.init();
    }
}
