package com.hbm.portimport.neoforge;

import com.hbm.portimport.Era;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.neoforged.neoforge.common.IOUtilities;
import org.jetbrains.annotations.Nullable;

/** 1.21.1 NeoForge's spelling of the importer's era-dependent calls. */
public final class NeoForgeEra implements Era {
    private static final RegionStorageInfo INFO = new RegionStorageInfo("portimport", Level.OVERWORLD, "chunk");

    @Override
    public RegionFile openRegion(Path file, RegionFileVersion version) throws IOException {
        return new RegionFile(INFO, file, file.getParent(), version, false);
    }

    /** NeoForge writes saved data on its own IO thread. */
    @Override
    public void flushSavedData() {
        IOUtilities.waitUntilIOWorkerComplete();
    }

    @Override
    public @Nullable List<String> advancementCriteria(MinecraftServer server, String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        AdvancementHolder holder = rl == null ? null : server.getAdvancements().get(rl);
        return holder == null ? null : List.copyOf(holder.value().criteria().keySet());
    }

    @Override
    public CompoundTag persistentData(BlockEntity be) {
        return be.getPersistentData();
    }
}
