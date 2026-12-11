package com.hbm.gametest.portimport.neo;

import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.engine.PackedSection;
import com.hbm.portimport.engine.RegionIo;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFile;

/**
 * Neo Edition saves written from the port's own shapes (its block entity, entity, item and saved-data writers, release
 * 198A unless a test says otherwise), for the {@code neoimport_*} GameTests. One builder is one world folder.
 */
final class NeoFixtures {
    final Path world;
    private final Map<ChunkPos, Chunk> chunks = new LinkedHashMap<>();
    private final Map<ChunkPos, ListTag> entities = new LinkedHashMap<>();

    /** A chunk's port blocks, block entities, radiation and biome. */
    static final class Chunk {
        final ChunkPos pos;
        final Map<BlockPos, CompoundTag> blocks = new LinkedHashMap<>();
        final List<CompoundTag> blockEntities = new ArrayList<>();
        float radiation;
        String biome;
        long lastUpdate = 100;

        Chunk(ChunkPos pos) {
            this.pos = pos;
        }
    }

    NeoFixtures(String release) throws IOException {
        world = Files.createTempDirectory("hbm-neoimport");
        CompoundTag level = new CompoundTag();
        level.put("Data", new CompoundTag());
        CompoundTag fml = new CompoundTag();
        ListTag mods = new ListTag();
        mods.add(mod("minecraft", "1.21.1"));
        mods.add(mod("neoforge", "21.1.268"));
        mods.add(mod("hbmsntm", release));
        fml.put("LoadingModList", mods);
        level.put("fml", fml);
        AtomicNbt.writeCompressed(level, world.resolve("level.dat"));
    }

    private static CompoundTag mod(String id, String version) {
        CompoundTag mod = new CompoundTag();
        mod.putString("ModId", id);
        mod.putString("ModVersion", version);
        return mod;
    }

    Chunk chunk(BlockPos at) {
        return chunks.computeIfAbsent(new ChunkPos(at), Chunk::new);
    }

    NeoFixtures block(BlockPos pos, String id, String... properties) {
        chunk(pos).blocks.put(pos, state(id, properties));
        return this;
    }

    NeoFixtures blockEntity(CompoundTag be) {
        chunk(new BlockPos(be.getInt("x"), be.getInt("y"), be.getInt("z"))).blockEntities.add(be);
        return this;
    }

    NeoFixtures entity(BlockPos at, CompoundTag entity) {
        ListTag pos = new ListTag();
        pos.add(DoubleTag.valueOf(at.getX() + 0.5));
        pos.add(DoubleTag.valueOf(at.getY()));
        pos.add(DoubleTag.valueOf(at.getZ() + 0.5));
        entity.put("Pos", pos);
        entities.computeIfAbsent(new ChunkPos(at), p -> new ListTag()).add(entity);
        return this;
    }

    static CompoundTag state(String id, String... properties) {
        CompoundTag entry = new CompoundTag();
        entry.putString("Name", id);
        if (properties.length == 0) return entry;
        CompoundTag props = new CompoundTag();
        for (String pair : properties) props.putString(pair.substring(0, pair.indexOf('=')), pair.substring(pair.indexOf('=') + 1));
        entry.put("Properties", props);
        return entry;
    }

    /** A block entity of the port at {@code pos}, with 198A's {@code muffled}/{@code tilted} pair. */
    static CompoundTag be(String id, BlockPos pos) {
        CompoundTag be = new CompoundTag();
        be.putString("id", id);
        be.putInt("x", pos.getX());
        be.putInt("y", pos.getY());
        be.putInt("z", pos.getZ());
        be.putBoolean("keepPacked", false);
        be.putBoolean("muffled", false);
        be.putBoolean("tilted", false);
        return be;
    }

    /** A saved 1.21.1 stack; {@code meta} below zero writes no {@code hbmsntm:meta}. */
    static CompoundTag stack(String id, int count, int meta, CompoundTag customData) {
        CompoundTag stack = new CompoundTag();
        stack.putString("id", id);
        stack.putInt("count", count);
        CompoundTag components = new CompoundTag();
        if (meta >= 0) components.put("hbmsntm:meta", IntTag.valueOf(meta));
        if (customData != null && !customData.isEmpty()) components.put("minecraft:custom_data", customData);
        if (!components.isEmpty()) stack.put("components", components);
        return stack;
    }

    static CompoundTag slot(CompoundTag stack, int slot) {
        stack.putByte("Slot", (byte) slot);
        return stack;
    }

    static ListTag items(CompoundTag... stacks) {
        ListTag list = new ListTag();
        for (CompoundTag s : stacks) list.add(s);
        return list;
    }

    /** FluidTank.writeToNBT: fill, max, type by number, pressure. */
    static void tank(CompoundTag be, String key, int fill, int max, int type) {
        be.putInt(key, fill);
        be.putInt(key + "_max", max);
        be.putInt(key + "_type", type);
        be.putShort(key + "_p", (short) 0);
    }

    static CompoundTag data(Object... pairs) {
        CompoundTag tag = new CompoundTag();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            String key = (String) pairs[i];
            Object v = pairs[i + 1];
            if (v instanceof Integer n) tag.putInt(key, n);
            else if (v instanceof Long n) tag.putLong(key, n);
            else if (v instanceof Boolean b) tag.putBoolean(key, b);
            else if (v instanceof String s) tag.putString(key, s);
            else if (v instanceof int[] a) tag.put(key, new IntArrayTag(a));
            else if (v instanceof byte[] a) tag.put(key, new ByteArrayTag(a));
            else if (v instanceof CompoundTag c) tag.put(key, c);
            else if (v instanceof Float f) tag.putFloat(key, f);
            else if (v instanceof Double d) tag.putDouble(key, d);
            else throw new IllegalArgumentException(key);
        }
        return tag;
    }

    void write() throws IOException {
        for (Chunk chunk : chunks.values()) writeChunk(world.resolve("region"), chunk.pos, terrain(chunk));
        for (Map.Entry<ChunkPos, ListTag> e : entities.entrySet()) {
            CompoundTag root = new CompoundTag();
            root.put("Position", new IntArrayTag(new int[]{e.getKey().x, e.getKey().z}));
            root.put("Entities", e.getValue());
            root.putInt("DataVersion", 3955);
            writeChunk(world.resolve("entities"), e.getKey(), root);
        }
    }

    private static CompoundTag terrain(Chunk chunk) {
        CompoundTag root = new CompoundTag();
        root.putInt("xPos", chunk.pos.x);
        root.putInt("zPos", chunk.pos.z);
        root.putString("Status", "minecraft:full");
        root.putInt("DataVersion", 3955);
        root.putLong("LastUpdate", chunk.lastUpdate);
        if (chunk.radiation > 0) root.putFloat("hfr_simple_radiation", chunk.radiation);
        Map<Integer, Map<BlockPos, CompoundTag>> bySection = new LinkedHashMap<>();
        for (Map.Entry<BlockPos, CompoundTag> e : chunk.blocks.entrySet())
            bySection.computeIfAbsent(e.getKey().getY() >> 4, k -> new LinkedHashMap<>()).put(e.getKey(), e.getValue());
        if (bySection.isEmpty()) bySection.put(0, Map.of());
        ListTag sections = new ListTag();
        for (Map.Entry<Integer, Map<BlockPos, CompoundTag>> e : bySection.entrySet()) {
            CompoundTag states = new CompoundTag();
            ListTag palette = new ListTag();
            palette.add(state("minecraft:air"));
            List<String> seen = new ArrayList<>();
            seen.add("minecraft:air");
            for (CompoundTag s : e.getValue().values()) if (!seen.contains(s.toString())) {
                seen.add(s.toString());
                palette.add(s);
            }
            states.put("palette", palette);
            PackedSection packed = new PackedSection(states);
            for (Map.Entry<BlockPos, CompoundTag> b : e.getValue().entrySet())
                packed.index[PackedSection.indexOf(b.getKey().getX(), b.getKey().getY(), b.getKey().getZ())] = seen.indexOf(b.getValue().toString());
            packed.store(states);
            CompoundTag section = new CompoundTag();
            section.putByte("Y", (byte) (int) e.getKey());
            section.put("block_states", states);
            if (chunk.biome != null) {
                CompoundTag biomes = new CompoundTag();
                ListTag biomePalette = new ListTag();
                biomePalette.add(StringTag.valueOf(chunk.biome));
                biomes.put("palette", biomePalette);
                section.put("biomes", biomes);
            }
            sections.add(section);
        }
        root.put("sections", sections);
        ListTag bes = new ListTag();
        bes.addAll(chunk.blockEntities);
        root.put("block_entities", bes);
        return root;
    }

    static void writeChunk(Path folder, ChunkPos pos, CompoundTag chunk) throws IOException {
        Files.createDirectories(folder);
        try (RegionFile region = RegionIo.open(folder.resolve("r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca"));
             DataOutputStream out = region.getChunkDataOutputStream(pos)) {
            NbtIo.write(chunk, out);
        }
    }

    static CompoundTag readChunk(Path folder, ChunkPos pos) throws IOException {
        try (RegionFile region = RegionIo.open(folder.resolve("r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca"))) {
            return RegionIo.read(region, pos);
        }
    }
}
