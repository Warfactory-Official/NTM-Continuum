package com.hbm.portimport.source.reinhardt;

import com.hbm.portimport.engine.AtomicNbt;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

/**
 * Whether a port world holds content only NTM: Space can take: a celestial body with chunks or port data, or an
 * orbital station, Dyson swarm or invasion in the overworld's saved data. The port makes every body's folder with
 * vanilla's empty data files in every world, and writes the celestial environment file for every world: neither counts.
 */
final class SpaceContent {
    /** Overworld files whose list, when not empty, is space content. */
    private static final List<String[]> LISTS = List.of(
            new String[]{"reinhardtshbm_orbital_stations", "stations"},
            new String[]{"reinhardtshbm_dyson_swarms", "swarms"},
            new String[]{"reinhardtshbm_celestial_invasions", "invasions"});

    private SpaceContent() {}

    /** What was found, for the refusal message; null when nothing. */
    static @Nullable String find(Path world) {
        List<String> found = new ArrayList<>();
        Path bodies = world.resolve("dimensions").resolve(ReinhardtSource.NAMESPACE);
        if (Files.isDirectory(bodies)) {
            try (Stream<Path> list = Files.list(bodies)) {
                list.filter(SpaceContent::visited).map(p -> p.getFileName().toString()).sorted().forEach(b -> found.add("body " + b));
            } catch (IOException e) {
                found.add("the folder " + bodies.getFileName());
            }
        }
        for (String[] file : LISTS) {
            Path path = world.resolve("data").resolve(file[0] + ".dat");
            if (!Files.isRegularFile(path)) continue;
            try {
                CompoundTag data = AtomicNbt.readCompressed(path).getCompound("data");
                if (!data.getList(file[1], Tag.TAG_COMPOUND).isEmpty() || hasEntries(data)) found.add(file[0]);
            } catch (IOException | RuntimeException e) {
                found.add(file[0] + " (unreadable)");
            }
        }
        return found.isEmpty() ? null : String.join(", ", found);
    }

    /** A body folder with region or entity files, or a port saved-data file. */
    static boolean visited(Path body) {
        if (!Files.isDirectory(body)) return false;
        return hasFile(body.resolve("region"), ".mca") || hasFile(body.resolve("entities"), ".mca")
                || hasFile(body.resolve("data"), ReinhardtSource.NAMESPACE + "_");
    }

    private static boolean hasFile(Path dir, String part) {
        if (!Files.isDirectory(dir)) return false;
        try (Stream<Path> files = Files.list(dir)) {
            return files.anyMatch(f -> f.getFileName().toString().contains(part));
        } catch (IOException e) {
            // an unreadable folder counts, so the gate errs on refusing
            return true;
        }
    }

    private static boolean hasEntries(CompoundTag data) {
        for (String key : data.getAllKeys())
            if (data.get(key) instanceof ListTag list && !list.isEmpty()) return true;
        return false;
    }
}
