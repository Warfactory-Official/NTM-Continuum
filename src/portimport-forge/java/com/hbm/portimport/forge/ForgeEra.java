package com.hbm.portimport.forge;

import com.hbm.portimport.Era;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.advancements.Advancement;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import org.jetbrains.annotations.Nullable;

/** 1.20.1 Forge's spelling of the importer's era-dependent calls. */
public final class ForgeEra implements Era {
    @Override
    public RegionFile openRegion(Path file, RegionFileVersion version) throws IOException {
        return new RegionFile(file, file.getParent(), version, false);
    }

    /** 1.20.1 writes saved data on the thread that saves the level. */
    @Override
    public void flushSavedData() {}

    @Override
    public @Nullable List<String> advancementCriteria(MinecraftServer server, String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        Advancement advancement = rl == null ? null : server.getAdvancements().getAdvancement(rl);
        return advancement == null ? null : List.copyOf(advancement.getCriteria().keySet());
    }

    @Override
    public CompoundTag persistentData(BlockEntity be) {
        return be.getPersistentData();
    }
}
