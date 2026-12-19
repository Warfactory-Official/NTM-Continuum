package com.hbm.client.render;

import com.hbm.Constants;
import com.hbm.client.render.entity.RenderCloudFleija;
import com.hbm.client.render.entity.RenderCloudRainbow;
import com.hbm.client.render.entity.RenderCloudSolinium;
import com.hbm.client.render.entity.RenderFallingNuke;
import com.hbm.entity.ModEntities;
import com.hbm.entity.ModNtmEntities;
import dev.golem.core.platform.Platform;
import dev.golem.core.render.CompatEntityRenderState;
import dev.golem.core.render.gem.GemEntityRenderer;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

public final class HbmEntityRenderers {

    private HbmEntityRenderers() {}

    public interface Sink {
        <T extends Entity> void register(EntityType<? extends T> type, EntityRendererProvider<T> provider);
    }

    private static final List<Consumer<Sink>> EXTENSIONS = new ArrayList<>();

    public static synchronized void addExtension(Consumer<Sink> extension) {
        EXTENSIONS.add(extension);
    }

    public static void registerAll(Sink sink) {
        sink.register(ModEntities.NUKE_EXPLOSION_MK5.get(), NoopRenderer::new);
        sink.register(ModEntities.FALLOUT_RAIN.get(), NoopRenderer::new);
        regGem(sink, ModEntities.NUKE_TOREX.get(), TorexRenderer::new);

        sink.register(ModNtmEntities.NUKE_EXPLOSION_MK3.get(), NoopRenderer::new);
        sink.register(ModNtmEntities.BALEFIRE.get(), NoopRenderer::new);
        sink.register(ModNtmEntities.CLOUD_FLEIJA.get(), RenderCloudFleija::new);
        sink.register(ModNtmEntities.CLOUD_SOLINIUM.get(), RenderCloudSolinium::new);
        sink.register(ModNtmEntities.CLOUD_RAINBOW.get(), RenderCloudRainbow::new);
        sink.register(ModNtmEntities.FALLING_BOMB.get(), RenderFallingNuke::new);

        EXTENSIONS.forEach(extension -> extension.accept(sink));
    }

    public static void verifyCoverage(Set<EntityType<?>> bound) {
        List<String> missing = new ArrayList<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            String id = EntityType.getKey(type).toString();
            if (id.startsWith(Constants.MOD_ID + ":") && !bound.contains(type)) missing.add(id);
        }
        if (missing.isEmpty()) {
            Constants.LOG.info("Entity renderers: every hbm entity type has a renderer ({} bound)", bound.size());
            return;
        }
        String message = missing.size() + " hbm entity types have no renderer: " + String.join(", ", missing);
        if (Platform.isDevelopment()) throw new IllegalStateException(message);
        Constants.LOG.error(message);
    }

    public static Sink recording(Sink downstream, Set<EntityType<?>> bound) {
        return new Sink() {
            @Override
            public <T extends Entity> void register(EntityType<? extends T> type, EntityRendererProvider<T> provider) {
                bound.add(type);
                downstream.register(type, provider);
            }
        };
    }

    public static <T extends Entity, S extends CompatEntityRenderState, R extends GemEntityRenderer<T, S>>
            void regGem(Sink sink, EntityType<? extends T> type, Function<EntityRendererProvider.Context, R> provider) {
        sink.register(type, context -> {
            R renderer = provider.apply(context);
            renderer.gem();
            return renderer;
        });
    }
}
