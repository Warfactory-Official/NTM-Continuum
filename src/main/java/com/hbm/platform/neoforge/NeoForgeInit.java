package com.hbm.platform.neoforge;

//? if neoforge {

import com.hbm.Constants;
import com.hbm.creativetabs.ModTabs;
import com.hbm.handler.radiation.RadiationSystemNT;
import com.hbm.hazard.HazardSystem;
import com.hbm.util.TooltipColours;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod(Constants.MOD_ID)
public class NeoForgeInit {

    public NeoForgeInit(IEventBus eventBus) {
        Constants.LOG.info("Loading NTM Continuum - Only Bombs (NeoForge)");

        dev.golem.core.platform.ModEntries.start(new com.hbm.HbmEntry());

        eventBus.addListener(this::onBuildTabContents);

        if (dev.golem.core.platform.Platform.isClient()) {
            NeoForgeClientInit.init(eventBus);
        }

        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) ->
                RadiationSystemNT.tickServer(event.getServer()));
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload event) -> {
            if (event.getLevel() instanceof ServerLevel level) {
                RadiationSystemNT.closeWorld(level);
            }
        });

        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load event) -> {
            if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk)
                RadiationSystemNT.onChunkLoaded(level, chunk);
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Unload event) -> {
            if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk)
                RadiationSystemNT.onChunkUnloaded(level, chunk);
        });

        NeoForge.EVENT_BUS.addListener((ItemTooltipEvent event) -> {
            TooltipColours.apply(event.getItemStack(), event.getToolTip());
            HazardSystem.addHazardInfo(event.getItemStack(), event.getEntity(), event.getToolTip());
        });
    }

    private void onBuildTabContents(BuildCreativeModeTabContentsEvent event) {
        ModTabs.accept(event.getTabKey(), event::accept);
    }
}
//?}
