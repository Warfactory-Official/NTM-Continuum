package com.hbm.gametest.portimport.modernized;

import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.engine.PackedSection;
import com.hbm.portimport.engine.RegionIo;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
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
 * Synthetic Modernized worlds in the shapes the port's 0.2.0 and 0.2.1 save code writes ({@code saveAdditional} of each
 * block entity, {@code addAdditionalSaveData} of each entity, its player and saved-data files). Blocks go into one
 * chunk section per chunk they touch.
 */
final class ModernizedFixtures {
    final Path world;
    private final boolean neoForge;
    private final Map<ChunkPos, Map<Integer, Map<Integer, CompoundTag>>> blocks = new LinkedHashMap<>();
    private final Map<ChunkPos, ListTag> bes = new HashMap<>();
    private final Map<ChunkPos, ListTag> entities = new HashMap<>();
    private final Map<ChunkPos, CompoundTag> caps = new HashMap<>();

    ModernizedFixtures(String version) throws IOException {
        this(version, false);
    }

    ModernizedFixtures(String version, boolean neoForge) throws IOException {
        this.neoForge = neoForge;
        world = Files.createTempDirectory("hbm-modernized");
        CompoundTag level = new CompoundTag();
        CompoundTag fml = new CompoundTag();
        ListTag mods = new ListTag();
        mods.add(mod("minecraft", neoForge ? "1.21.1" : "1.20.1"));
        mods.add(neoForge ? mod("neoforge", "21.1.248") : mod("forge", "47.4.20"));
        mods.add(mod("hbm_m", version));
        fml.put("LoadingModList", mods);
        level.put("fml", fml);
        level.put("Data", new CompoundTag());
        AtomicNbt.writeCompressed(level, world.resolve("level.dat"));
    }

    private static CompoundTag mod(String id, String version) {
        CompoundTag mod = new CompoundTag();
        mod.putString("ModId", id);
        mod.putString("ModVersion", version);
        return mod;
    }

    ModernizedFixtures block(BlockPos pos, String name, String... props) {
        CompoundTag state = new CompoundTag();
        state.putString("Name", name);
        if (props.length > 0) {
            CompoundTag p = new CompoundTag();
            for (int i = 0; i + 1 < props.length; i += 2) p.putString(props[i], props[i + 1]);
            state.put("Properties", p);
        }
        blocks.computeIfAbsent(new ChunkPos(pos), k -> new LinkedHashMap<>()).computeIfAbsent(pos.getY() >> 4, k -> new HashMap<>())
                .put(PackedSection.indexOf(pos.getX(), pos.getY(), pos.getZ()), state);
        return this;
    }

    /** A block with its block entity; {@code be} gets the id and position. */
    ModernizedFixtures machine(BlockPos pos, String block, String beId, CompoundTag be, String... props) {
        block(pos, block, props);
        be.putString("id", beId);
        be.putInt("x", pos.getX());
        be.putInt("y", pos.getY());
        be.putInt("z", pos.getZ());
        bes.computeIfAbsent(new ChunkPos(pos), k -> new ListTag()).add(be);
        return this;
    }

    ModernizedFixtures entity(BlockPos at, CompoundTag entity) {
        ListTag pos = new ListTag();
        for (double d : new double[]{at.getX() + 0.5, at.getY(), at.getZ() + 0.5}) pos.add(DoubleTag.valueOf(d));
        entity.put("Pos", pos);
        entities.computeIfAbsent(new ChunkPos(at), k -> new ListTag()).add(entity);
        return this;
    }

    /** Modernized's chunk capability: {@code ForgeCaps."hbm_m:chunk_radiation"}. */
    ModernizedFixtures radiation(ChunkPos chunk, float ambient) {
        return radiation(chunk, ambient, 0);
    }

    /** 0.2.0 also saved its radioactive blocks' summed hazard, recomputed from the blocks, as {@code blockRadiation}. */
    ModernizedFixtures radiation(ChunkPos chunk, float ambient, float block) {
        CompoundTag rad = new CompoundTag();
        rad.putFloat("ambientRadiation", ambient);
        if (block != 0) rad.putFloat("blockRadiation", block);
        CompoundTag forge = new CompoundTag();
        forge.put("hbm_m:chunk_radiation", rad);
        caps.put(chunk, forge);
        blocks.computeIfAbsent(chunk, k -> new LinkedHashMap<>());
        return this;
    }

    ModernizedFixtures player(String uuid, CompoundTag player) throws IOException {
        Files.createDirectories(world.resolve("playerdata"));
        AtomicNbt.writeCompressed(player, world.resolve("playerdata/" + uuid + ".dat"));
        return this;
    }

    ModernizedFixtures data(String name, CompoundTag data) throws IOException {
        Files.createDirectories(world.resolve("data"));
        CompoundTag root = new CompoundTag();
        root.put("data", data);
        root.putInt("DataVersion", neoForge ? 3955 : 3465);
        AtomicNbt.writeCompressed(root, world.resolve("data/" + name + ".dat"));
        return this;
    }

    ModernizedFixtures file(String path, String text) throws IOException {
        Files.createDirectories(world.resolve(path).getParent());
        Files.writeString(world.resolve(path), text);
        return this;
    }

    /** Writes the region and entity files; call once, after every block and entity. */
    Path write() throws IOException {
        for (Map.Entry<ChunkPos, Map<Integer, Map<Integer, CompoundTag>>> e : blocks.entrySet()) {
            ChunkPos pos = e.getKey();
            CompoundTag chunk = new CompoundTag();
            chunk.putInt("xPos", pos.x);
            chunk.putInt("zPos", pos.z);
            chunk.putInt("yPos", -4);
            chunk.putInt("DataVersion", neoForge ? 3955 : 3465);
            chunk.putString("Status", "minecraft:full");
            ListTag sections = new ListTag();
            for (Map.Entry<Integer, Map<Integer, CompoundTag>> s : e.getValue().entrySet()) {
                CompoundTag states = new CompoundTag();
                ListTag palette = new ListTag();
                palette.add(stateOf("minecraft:air"));
                states.put("palette", palette);
                PackedSection packed = new PackedSection(states);
                for (Map.Entry<Integer, CompoundTag> b : s.getValue().entrySet()) {
                    int index = palette.indexOf(b.getValue());
                    if (index < 0) {
                        palette.add(b.getValue());
                        index = palette.size() - 1;
                    }
                    packed.index[b.getKey()] = index;
                }
                packed.store(states);
                CompoundTag section = new CompoundTag();
                section.putByte("Y", (byte) (int) s.getKey());
                section.put("block_states", states);
                CompoundTag biomes = new CompoundTag();
                ListTag biomePalette = new ListTag();
                biomePalette.add(StringTag.valueOf("hbm_m:crater"));
                biomes.put("palette", biomePalette);
                section.put("biomes", biomes);
                sections.add(section);
            }
            chunk.put("sections", sections);
            chunk.put("block_entities", bes.getOrDefault(pos, new ListTag()));
            if (caps.containsKey(pos)) chunk.put(neoForge ? "neoforge:attachments" : "ForgeCaps", caps.get(pos));
            writeChunk(world.resolve("region"), pos, chunk);
        }
        for (Map.Entry<ChunkPos, ListTag> e : entities.entrySet()) {
            CompoundTag chunk = new CompoundTag();
            chunk.put("Position", new IntArrayTag(new int[]{e.getKey().x, e.getKey().z}));
            chunk.putInt("DataVersion", neoForge ? 3955 : 3465);
            chunk.put("Entities", e.getValue());
            writeChunk(world.resolve("entities"), e.getKey(), chunk);
        }
        return world;
    }

    static CompoundTag stateOf(String name) {
        CompoundTag state = new CompoundTag();
        state.putString("Name", name);
        return state;
    }

    /** A 1.20.1 stack; {@code tag} may be null. */
    static CompoundTag stack(String id, int count, CompoundTag tag) {
        CompoundTag stack = new CompoundTag();
        stack.putString("id", id);
        stack.putByte("Count", (byte) count);
        if (tag != null) stack.put("tag", tag);
        return stack;
    }

    /** Forge's {@code ItemStackHandler.serializeNBT}: int slots and the handler's size. */
    static CompoundTag handler(int size, CompoundTag... slotStacks) {
        CompoundTag handler = new CompoundTag();
        ListTag items = new ListTag();
        for (CompoundTag s : slotStacks) items.add(s);
        handler.put("Items", items);
        handler.putInt("Size", size);
        return handler;
    }

    static CompoundTag inSlot(int slot, CompoundTag stack) {
        stack.putInt("Slot", slot);
        return stack;
    }

    /** Modernized's {@code FluidTank.writeToNBT(tag, prefix)}. */
    static void tank(CompoundTag be, String prefix, String fluid, int amount, int max) {
        be.putInt(prefix + "_amount", amount);
        be.putInt(prefix + "_max", max);
        be.putString(prefix + "_type", fluid);
        be.putShort(prefix + "_p", (short) 0);
    }

    /** Modernized's {@code FluidTank.writeNBT}: a Forge fluid stack. */
    static CompoundTag fluidStack(String fluid, int amount) {
        CompoundTag stack = new CompoundTag();
        stack.putString("FluidName", fluid);
        stack.putInt("Amount", amount);
        stack.putShort("Pressure", (short) 0);
        return stack;
    }

    static CompoundTag compound(Object... pairs) {
        CompoundTag tag = new CompoundTag();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            String key = (String) pairs[i];
            Object v = pairs[i + 1];
            if (v instanceof Integer n) tag.putInt(key, n);
            else if (v instanceof Long n) tag.putLong(key, n);
            else if (v instanceof Double n) tag.putDouble(key, n);
            else if (v instanceof Float n) tag.putFloat(key, n);
            else if (v instanceof Boolean b) tag.putBoolean(key, b);
            else if (v instanceof Short s) tag.putShort(key, s);
            else if (v instanceof String s) tag.putString(key, s);
            else tag.put(key, (Tag) v);
        }
        return tag;
    }

    private static void writeChunk(Path folder, ChunkPos pos, CompoundTag chunk) throws IOException {
        Files.createDirectories(folder);
        try (RegionFile region = RegionIo.open(folder.resolve("r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca"));
             DataOutputStream out = region.getChunkDataOutputStream(pos)) {
            NbtIo.write(chunk, out);
        }
    }

    static CompoundTag readChunk(Path world, String folder, ChunkPos pos) throws IOException {
        try (RegionFile region = RegionIo.open(world.resolve(folder).resolve("r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca"))) {
            CompoundTag chunk = RegionIo.read(region, pos);
            return chunk == null ? new CompoundTag() : chunk;
        }
    }

    /** Block entities of a converted chunk by position. */
    static Map<BlockPos, CompoundTag> blockEntities(CompoundTag chunk) {
        Map<BlockPos, CompoundTag> out = new HashMap<>();
        for (Tag t : chunk.getList("block_entities", Tag.TAG_COMPOUND)) {
            CompoundTag be = (CompoundTag) t;
            out.put(new BlockPos(be.getInt("x"), be.getInt("y"), be.getInt("z")), be);
        }
        return out;
    }

    static CompoundTag stateAt(CompoundTag chunk, BlockPos pos) {
        for (Tag s : chunk.getList("sections", Tag.TAG_COMPOUND)) {
            CompoundTag section = (CompoundTag) s;
            if (section.getByte("Y") != pos.getY() >> 4) continue;
            PackedSection packed = new PackedSection(section.getCompound("block_states"));
            return packed.palette.getCompound(packed.index[PackedSection.indexOf(pos.getX(), pos.getY(), pos.getZ())]);
        }
        return stateOf("minecraft:air");
    }

    /** The leftovers' records, by kind. */
    static Map<String, List<CompoundTag>> parked(Path world, String leftovers) throws IOException {
        Map<String, List<CompoundTag>> out = new HashMap<>();
        Path file = world.resolve(leftovers);
        if (!Files.exists(file)) return out;
        for (Tag t : AtomicNbt.readCompressed(file).getList("records", Tag.TAG_COMPOUND))
            out.computeIfAbsent(((CompoundTag) t).getString("kind"), k -> new ArrayList<>()).add((CompoundTag) t);
        return out;
    }

    static void delete(Path folder) {
        if (folder == null || !Files.exists(folder)) return;
        try (Stream<Path> walk = Files.walk(folder)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        } catch (IOException e) {
            // a temporary folder left behind is the operating system's to clear
        }
    }
}
