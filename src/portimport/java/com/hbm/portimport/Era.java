package com.hbm.portimport;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.ServiceLoader;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import org.jetbrains.annotations.Nullable;

/**
 * The few vanilla and loader calls the importer needs whose shape differs between 1.20.1 and 1.21.1. Each loader root
 * ({@code src/portimport-neoforge}, {@code src/portimport-forge}) provides one through {@link ServiceLoader}.
 */
public interface Era {
    Era CURRENT = ServiceLoader.load(Era.class, Era.class.getClassLoader()).findFirst()
            .orElseThrow(() -> new IllegalStateException("no port importer loader root on this node"));

    /** Vanilla's region file, never synced on each write; {@code version} is the compression new chunks get. */
    RegionFile openRegion(Path file, RegionFileVersion version) throws IOException;

    /** Waits until saved data the loader writes in the background is on disk. */
    void flushSavedData();

    /** The criteria names of an advancement, or null if the server has none of that id. */
    @Nullable List<String> advancementCriteria(MinecraftServer server, String id);

    /** The loader's per-block-entity data that survives a save ({@code getPersistentData}). */
    CompoundTag persistentData(BlockEntity be);

    @Nullable Component readComponent(String json, HolderLookup.Provider registries);

    LootTable lootTable(MinecraftServer server, ResourceLocation id);
}
