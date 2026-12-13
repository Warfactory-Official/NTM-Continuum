package com.hbm.portimport.toolkit;

import com.hbm.portimport.Env;
import com.hbm.portimport.Source;
import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.engine.Dimensions;
import com.hbm.portimport.engine.RegionIo;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;

/**
 * Finds a port's world: its mod id in the mod list {@code level.dat} keeps ({@code fml.LoadingModList}, written by
 * Forge and NeoForge alike), or its namespace in the world's folders. Never while the port is loaded.
 */
public final class PortDetection {
    private static final int FILES = 64, PER_FILE = 32;

    private PortDetection() {}

    /** Mod id to version, as {@code level.dat} recorded them at the last save; empty when it cannot be read. */
    public static Map<String, String> savedMods(Path world) {
        Map<String, String> out = new LinkedHashMap<>();
        try {
            CompoundTag root = AtomicNbt.readCompressed(world.resolve("level.dat"));
            for (Tag t : root.getCompound("fml").getList("LoadingModList", Tag.TAG_COMPOUND)) {
                CompoundTag mod = (CompoundTag) t;
                out.put(mod.getString("ModId"), mod.getString("ModVersion"));
            }
        } catch (IOException | RuntimeException e) {
            // no readable level.dat: the folders still tell
        }
        return out;
    }

    /**
     * The port's world when {@code modId} is in the saved mod list, or a folder names one of {@code namespaces}
     * ({@code dimensions/<ns>}, or a saved-data file starting with one of {@code dataPrefixes}); never while the mod is
     * loaded.
     */
    public static Source.Detection detect(Path world, Env env, String modId, List<String> namespaces, List<String> dataPrefixes) throws IOException {
        if (env.loaded(modId)) return Source.Detection.NONE;
        String version = savedMods(world).get(modId);
        if (version != null) return Source.Detection.of(version.isEmpty() ? "unknown" : version, modId + " in level.dat's mod list");
        // the loader may write level.dat's mod list anew before the server starts; it reported the port's version first
        String previous = env.previousVersion(modId);
        if (previous != null) return Source.Detection.of(previous, modId + " in the loader's mod mismatch report");
        for (String ns : namespaces)
            if (Files.isDirectory(world.resolve("dimensions").resolve(ns))) return Source.Detection.of("unknown", "its dimension folder " + ns);
        Path data = world.resolve("data");
        if (!dataPrefixes.isEmpty() && Files.isDirectory(data)) {
            try (Stream<Path> files = Files.list(data)) {
                for (Path file : files.toList()) {
                    String name = file.getFileName().toString();
                    for (String prefix : dataPrefixes) if (name.startsWith(prefix)) return Source.Detection.of("unknown", "its saved data " + name);
                }
            }
        }
        return Source.Detection.NONE;
    }

    /**
     * Whether a chunk names an id starting with {@code prefix}: sampled from up to {@link #FILES} region files of every
     * dimension, {@link #PER_FILE} chunks each spread over the file, searched in their uncompressed bytes. A chunk that
     * cannot be read is passed over.
     */
    public static boolean inChunks(Path world, String prefix) throws IOException {
        byte[] needle = prefix.getBytes(StandardCharsets.UTF_8);
        List<Path> files = new ArrayList<>();
        for (Path dim : Dimensions.all(world).values()) {
            files.addAll(RegionIo.regionFiles(dim.resolve("region")));
            files.addAll(RegionIo.regionFiles(dim.resolve("entities")));
        }
        int step = Math.max(1, files.size() / FILES);
        for (int f = 0; f < files.size(); f += step) if (inFile(files.get(f), needle)) return true;
        return false;
    }

    private static boolean inFile(Path file, byte[] needle) {
        try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "r")) {
            if (raf.length() < 4096) return false;
            byte[] header = new byte[4096];
            raf.readFully(header);
            List<Integer> entries = new ArrayList<>();
            for (int i = 0; i < 1024; i++) {
                int entry = ((header[i * 4] & 0xFF) << 24) | ((header[i * 4 + 1] & 0xFF) << 16) | ((header[i * 4 + 2] & 0xFF) << 8) | (header[i * 4 + 3] & 0xFF);
                if (entry != 0) entries.add(entry);
            }
            int step = Math.max(1, entries.size() / PER_FILE);
            for (int e = 0; e < entries.size(); e += step) {
                long start = (long) (entries.get(e) >>> 8) * 4096;
                if (start + 5 > raf.length()) continue;
                raf.seek(start);
                int length = raf.readInt(), type = raf.readUnsignedByte();
                RegionFileVersion version = RegionFileVersion.fromId(type & 0x7F);
                // an oversized chunk lives in its own file; the sample moves on to the next
                if (version == null || (type & 0x80) != 0 || length < 1 || start + 4 + length > raf.length()) continue;
                byte[] bytes = new byte[length - 1];
                raf.readFully(bytes);
                try (InputStream in = version.wrap(new ByteArrayInputStream(bytes))) {
                    if (contains(in.readAllBytes(), needle)) return true;
                } catch (IOException | RuntimeException ex) {
                    // a chunk vanilla could not read either says nothing; the next one may
                }
            }
        } catch (IOException | RuntimeException e) {
            // a region file vanilla cannot open either says nothing about the port
        }
        return false;
    }

    private static boolean contains(byte[] data, byte[] needle) {
        outer:
        for (int i = 0; i + needle.length <= data.length; i++) {
            for (int j = 0; j < needle.length; j++) if (data[i + j] != needle[j]) continue outer;
            return true;
        }
        return false;
    }
}
