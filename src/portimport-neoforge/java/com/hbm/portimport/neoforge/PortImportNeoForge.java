package com.hbm.portimport.neoforge;

import com.hbm.Constants;
import com.hbm.portimport.PortImport;
import com.hbm.portimport.PortImportCommands;
import com.hbm.portimport.Source;
import dev.golem.core.world.Compat;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ModMismatchEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** The importer's only NeoForge listeners. Mod-bus and game-bus events are routed here by their types. */
@EventBusSubscriber(modid = Constants.MOD_ID)
public final class PortImportNeoForge {
    private PortImportNeoForge() {}

    @SubscribeEvent
    public static void mismatch(ModMismatchEvent event) {
        for (Source<?> source : PortImport.sources()) {
            String modId = source.modId() == null ? Constants.MOD_ID : source.modId();
            event.getVersionDifference(modId).ifPresent(diff -> {
                if (diff.oldVersion() != null) PortImport.mismatch(event.getLevelDirectory().path(), modId, diff.oldVersion().toString());
            });
        }
    }

    /** The sources' one-to-one renames, so the ports' ids still load in storage no step reaches. */
    @SubscribeEvent
    public static void aliases(RegisterEvent event) {
        String registry = event.getRegistryKey().location().getPath();
        Registry<?> target = event.getRegistry();
        if (target == null) return;
        for (Source<?> source : PortImport.sources())
            for (Source.Alias alias : source.aliases())
                if (alias.registry().equals(registry)) target.addAlias(ResourceLocation.parse(alias.from()), ResourceLocation.parse(alias.to()));
    }

    @SubscribeEvent
    public static void aboutToStart(ServerAboutToStartEvent event) {
        PortImport.start(event.getServer());
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        PortImport.tick(event.getServer());
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        PortImport.stopped();
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && PortImportCommands.mayRun(player))
            for (String text : PortImport.takeAnnouncements()) Compat.systemMessage(player, Component.literal(text));
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        PortImportCommands.register(event.getDispatcher());
    }
}
