package com.hbm.gametest.portimport.reinhardt;

import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.engine.PackedSection;
import com.hbm.portimport.engine.RegionIo;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFile;

/**
 * A temporary world in the port's save shapes, as its own server writes them (1.21.1 chunks, the port's block
 * entities, stacks in {@code {id, count, components}}, attachments under {@code neoforge:attachments}), around one
 * position in a GameTest plot so that live work stays there.
 */
final class PortWorld {
    static final String NS = "reinhardtshbm:";
    final Path dir;
    final BlockPos at;
    private final ChunkPos chunk;
    private final List<CompoundTag> palette = new ArrayList<>();
    private final Map<Integer, Integer> blocks = new HashMap<>();
    private final ListTag blockEntities = new ListTag();
    private final ListTag entities = new ListTag();
    private final Map<String, CompoundTag> players = new LinkedHashMap<>();
    private final Map<String, CompoundTag> data = new LinkedHashMap<>();
    private String version = "1.0.0-R26120201";

    /** {@code near}'s chunk, from its west and north edge, so that every block of the test lies in one chunk. */
    PortWorld(BlockPos near) throws IOException {
        this.dir = Files.createTempDirectory("hbm-reinhardt");
        this.at = new BlockPos(near.getX() & ~15, near.getY(), near.getZ() & ~15);
        this.chunk = new ChunkPos(at);
        palette.add(state("minecraft:air", Map.of()));
    }

    PortWorld version(String version) {
        this.version = version;
        return this;
    }

    /** A block at {@code at} plus {@code dx, dz} (same section), with its properties. */
    BlockPos block(int dx, int dz, String name, Map<String, String> properties) {
        BlockPos pos = at.offset(dx, 0, dz);
        palette.add(state(name, properties));
        blocks.put(PackedSection.indexOf(pos.getX(), pos.getY(), pos.getZ()), palette.size() - 1);
        return pos;
    }

    CompoundTag blockEntity(String id, BlockPos pos) {
        CompoundTag be = new CompoundTag();
        be.putString("id", id);
        be.putInt("x", pos.getX());
        be.putInt("y", pos.getY());
        be.putInt("z", pos.getZ());
        blockEntities.add(be);
        return be;
    }

    CompoundTag entity(String id, double dx, double dz) {
        CompoundTag entity = new CompoundTag();
        entity.putString("id", id);
        ListTag pos = new ListTag();
        pos.add(DoubleTag.valueOf(at.getX() + dx + 0.5));
        pos.add(DoubleTag.valueOf(at.getY()));
        pos.add(DoubleTag.valueOf(at.getZ() + dz + 0.5));
        entity.put("Pos", pos);
        entity.put("UUID", new IntArrayTag(new int[]{1, 2, 3, entities.size() + 4}));
        entities.add(entity);
        return entity;
    }

    CompoundTag player(String uuid) {
        return players.computeIfAbsent(uuid, k -> new CompoundTag());
    }

    /** A saved-data file's {@code data} compound; {@code folder} is relative to the world ({@code ""} the overworld). */
    CompoundTag data(String folder, String name) {
        return data.computeIfAbsent(folder + "|" + name, k -> new CompoundTag());
    }

    static CompoundTag stack(String id, int count, CompoundTag components) {
        CompoundTag stack = new CompoundTag();
        stack.putString("id", id);
        stack.putInt("count", count);
        if (components != null && !components.isEmpty()) stack.put("components", components);
        return stack;
    }

    /** A port stack carrying {@code minecraft:custom_data}. */
    static CompoundTag stack(String id, int count, CompoundTag customData, int modelIndex) {
        CompoundTag components = new CompoundTag();
        if (customData != null) components.put("minecraft:custom_data", customData);
        if (modelIndex >= 0) components.putInt("minecraft:custom_model_data", modelIndex);
        return stack(id, count, components);
    }

    /** {@code HbmFluidTank.save()}. */
    static CompoundTag tank(String type, int amount, int capacity) {
        CompoundTag tank = new CompoundTag();
        tank.putString("type", type);
        tank.putInt("amount", amount);
        tank.putInt("capacity", capacity);
        tank.putInt("pressure", 0);
        return tank;
    }

    private static CompoundTag state(String name, Map<String, String> properties) {
        CompoundTag entry = new CompoundTag();
        entry.putString("Name", name);
        if (properties.isEmpty()) return entry;
        CompoundTag props = new CompoundTag();
        properties.forEach(props::putString);
        entry.put("Properties", props);
        return entry;
    }

    Path write() throws IOException {
        CompoundTag level = new CompoundTag();
        CompoundTag levelData = new CompoundTag();
        levelData.putInt("SpawnX", at.getX());
        levelData.putInt("SpawnZ", at.getZ());
        levelData.putInt("DataVersion", 3955);
        level.put("Data", levelData);
        CompoundTag fml = new CompoundTag();
        ListTag mods = new ListTag();
        mods.add(mod("minecraft", "1.21.1"));
        mods.add(mod("neoforge", "21.1.268"));
        mods.add(mod("reinhardtshbm", version));
        fml.put("LoadingModList", mods);
        level.put("fml", fml);
        AtomicNbt.writeCompressed(level, dir.resolve("level.dat"));

        CompoundTag root = new CompoundTag();
        root.putInt("DataVersion", 3955);
        root.putInt("xPos", chunk.x);
        root.putInt("zPos", chunk.z);
        root.putInt("yPos", -4);
        root.putString("Status", "minecraft:full");
        CompoundTag states = new CompoundTag();
        ListTag paletteTag = new ListTag();
        paletteTag.addAll(palette);
        states.put("palette", paletteTag);
        PackedSection packed = new PackedSection(states);
        blocks.forEach((index, entry) -> packed.index[index] = entry);
        packed.store(states);
        CompoundTag section = new CompoundTag();
        section.putByte("Y", (byte) (at.getY() >> 4));
        section.put("block_states", states);
        CompoundTag biomes = new CompoundTag();
        ListTag biomePalette = new ListTag();
        biomePalette.add(StringTag.valueOf(NS + "crater"));
        biomes.put("palette", biomePalette);
        section.put("biomes", biomes);
        ListTag sections = new ListTag();
        sections.add(section);
        root.put("sections", sections);
        root.put("block_entities", blockEntities);
        writeChunk(dir.resolve("region"), root);
        CompoundTag entityChunk = new CompoundTag();
        entityChunk.putInt("DataVersion", 3955);
        entityChunk.put("Position", new IntArrayTag(new int[]{chunk.x, chunk.z}));
        entityChunk.put("Entities", entities);
        writeChunk(dir.resolve("entities"), entityChunk);
        if (!players.isEmpty()) Files.createDirectories(dir.resolve("playerdata"));
        for (Map.Entry<String, CompoundTag> p : players.entrySet()) AtomicNbt.writeCompressed(p.getValue(), dir.resolve("playerdata/" + p.getKey() + ".dat"));
        for (Map.Entry<String, CompoundTag> d : data.entrySet()) {
            String[] key = d.getKey().split("\\|");
            Path folder = (key[0].isEmpty() ? dir : dir.resolve(key[0])).resolve("data");
            Files.createDirectories(folder);
            CompoundTag file = new CompoundTag();
            file.put("data", d.getValue());
            file.putInt("DataVersion", 3955);
            AtomicNbt.writeCompressed(file, folder.resolve(key[1] + ".dat"));
        }
        return dir;
    }

    private void writeChunk(Path folder, CompoundTag tag) throws IOException {
        Files.createDirectories(folder);
        try (RegionFile region = RegionIo.open(folder.resolve("r." + chunk.getRegionX() + "." + chunk.getRegionZ() + ".mca"));
             DataOutputStream out = region.getChunkDataOutputStream(chunk)) {
            NbtIo.write(tag, out);
        }
    }

    CompoundTag readChunk(String folder) throws IOException {
        try (RegionFile region = RegionIo.open(dir.resolve(folder).resolve("r." + chunk.getRegionX() + "." + chunk.getRegionZ() + ".mca"))) {
            return RegionIo.read(region, chunk);
        }
    }

    /** Converted block entities by position. */
    Map<BlockPos, CompoundTag> blockEntities() throws IOException {
        Map<BlockPos, CompoundTag> out = new HashMap<>();
        for (Tag t : readChunk("region").getList("block_entities", Tag.TAG_COMPOUND)) {
            CompoundTag be = (CompoundTag) t;
            out.put(new BlockPos(be.getInt("x"), be.getInt("y"), be.getInt("z")), be);
        }
        return out;
    }

    /** The converted block state at a position this world placed a block at. */
    CompoundTag stateAt(BlockPos pos) throws IOException {
        CompoundTag section = readChunk("region").getList("sections", Tag.TAG_COMPOUND).getCompound(0);
        CompoundTag states = section.getCompound("block_states");
        PackedSection packed = new PackedSection(states);
        return states.getList("palette", Tag.TAG_COMPOUND).getCompound(packed.index[PackedSection.indexOf(pos.getX(), pos.getY(), pos.getZ())]);
    }

    private static CompoundTag mod(String id, String version) {
        CompoundTag mod = new CompoundTag();
        mod.putString("ModId", id);
        mod.putString("ModVersion", version);
        return mod;
    }
}
