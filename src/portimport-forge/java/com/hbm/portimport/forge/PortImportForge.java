package com.hbm.portimport.forge;

import com.hbm.Constants;
import com.hbm.portimport.PortImport;
import com.hbm.portimport.PortImportCommands;
import com.hbm.portimport.Source;
import dev.golem.core.world.Compat;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.ModMismatchEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.MissingMappingsEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

/** The importer's only Forge listeners. */
@Mod.EventBusSubscriber(modid = Constants.MOD_ID)
public final class PortImportForge {
    private PortImportForge() {}

    @SubscribeEvent
    public static void aboutToStart(ServerAboutToStartEvent event) {
        PortImport.start(event.getServer());
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) PortImport.tick(ServerLifecycleHooks.getCurrentServer());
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

    /** The sources' one-to-one renames, so the ports' ids still load in storage no step reaches. */
    @SubscribeEvent
    public static void missing(MissingMappingsEvent event) {
        renames().forEach((registry, renames) -> remap(event, BuiltInRegistries.REGISTRY.get(new ResourceLocation(registry)), renames));
    }

    /** Every source's renames, by registry name. */
    public static Map<String, Map<String, String>> renames() {
        Map<String, Map<String, String>> byRegistry = new HashMap<>();
        for (Source<?> source : PortImport.sources())
            for (Source.Alias alias : source.aliases()) byRegistry.computeIfAbsent(alias.registry(), r -> new HashMap<>()).put(alias.from(), alias.to());
        return byRegistry;
    }

    private static <T> void remap(MissingMappingsEvent event, Registry<T> registry, Map<String, String> renames) {
        if (registry == null) return;
        Map<ResourceLocation, T> targets = targets(registry, renames);
        for (MissingMappingsEvent.Mapping<T> mapping : event.getAllMappings(registry.key())) {
            T target = targets.get(mapping.getKey());
            if (target != null) mapping.remap(target);
        }
    }

    /** Each port id's target in {@code registry}; a rename whose target is not registered has none, never the default. */
    public static <T> Map<ResourceLocation, T> targets(Registry<T> registry, Map<String, String> renames) {
        Map<ResourceLocation, T> out = new HashMap<>();
        // a defaulted registry answers an absent id with its default (air): only a registered id is a target
        renames.forEach((from, to) -> registry.getOptional(new ResourceLocation(to)).ifPresent(target -> out.put(new ResourceLocation(from), target)));
        return out;
    }

    @Mod.EventBusSubscriber(modid = Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBus {
        private ModBus() {}

        @SubscribeEvent
        public static void mismatch(ModMismatchEvent event) {
            for (Source<?> source : PortImport.sources()) {
                String modId = source.modId() == null ? Constants.MOD_ID : source.modId();
                event.getVersionDifference(modId).ifPresent(diff -> {
                    if (diff.oldVersion() != null) PortImport.mismatch(event.getLevelDirectory().path(), modId, diff.oldVersion().toString());
                });
            }
        }
    }
}
