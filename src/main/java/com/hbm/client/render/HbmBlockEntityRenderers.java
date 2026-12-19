package com.hbm.client.render;

import com.hbm.Constants;
import com.hbm.blocks.bomb.NukeBombBlock;
import com.hbm.tileentity.ModBlockEntities;
import dev.golem.core.Ids;
import dev.golem.core.render.CompatBERProvider;
import dev.golem.core.render.CompatRenderState;
import dev.golem.core.render.gem.GemBER;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class HbmBlockEntityRenderers {

    private HbmBlockEntityRenderers() {}

    public interface Sink {
        <T extends BlockEntity, S extends CompatRenderState> void register(
                BlockEntityType<? extends T> type, CompatBERProvider<T, S> provider);
    }

    public static void registerAll(Sink sink) {
        regGem(sink, ModBlockEntities.NUKE_MAN.get(),
                () -> new BombObjRenderer<>(obj("bombs/fatman.obj"), tex("bombs/fatman.png"), 1F));
        regGem(sink, ModBlockEntities.NUKE_N2.get(),
                () -> new BombObjRenderer<>(obj("bombs/n2.obj"), tex("bombs/n2.png"), 1F,
                        NukeBombBlock.FACING, 0F, 0F, 0F, 0F, 180F, 90F, 270F));
        regGem(sink, ModBlockEntities.NUKE_BOY.get(),
                () -> new BombObjRenderer<>(obj("bombs/lilboy.obj"), tex("bombs/lilboy.png"), 1F,
                        NukeBombBlock.FACING, -2F, 0F, 0F, 0F, 180F, 90F, 270F));
        regGem(sink, ModBlockEntities.NUKE_GADGET.get(),
                () -> new BombObjRenderer<>(obj("bombs/gadget.obj"), tex("bombs/gadget.png"), 1F,
                        NukeBombBlock.FACING, 0F, 0F, 0F, 270F, 90F, 0F, 180F));
        regGem(sink, ModBlockEntities.NUKE_TSAR.get(),
                () -> new BombObjRenderer<>(obj("bombs/tsar.obj"), tex("bombs/tsar.png"), 1F,
                        NukeBombBlock.FACING, 0F, 0F, 0F, 0F, 180F, 90F, 270F));
    }

    public static <T extends BlockEntity, S extends CompatRenderState, R extends GemBER<T, S>>
            void regGem(Sink sink, BlockEntityType<? extends T> type, Supplier<R> factory) {
        sink.register(type, context -> {
            R renderer = factory.get();
            renderer.gem();
            return renderer;
        });
    }

    private static Identifier obj(String path) {
        return Ids.of(Constants.MOD_ID, "models/" + path);
    }

    private static Identifier tex(String path) {
        return Ids.of(Constants.MOD_ID, "textures/models/" + path);
    }
}
