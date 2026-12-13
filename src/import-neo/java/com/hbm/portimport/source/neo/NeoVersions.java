package com.hbm.portimport.source.neo;

import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.engine.Dimensions;
import com.hbm.portimport.engine.RegionIo;
import com.hbm.portimport.toolkit.TableCtx;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.ChunkPos;

/**
 * Which release saved each chunk. Every release numbered its FluidTypes anew, and a world opened on a newer release keeps
 * the old numbers in every chunk the newer one did not save again, while level.dat names only the newest. A chunk's
 * block entities tell: 128A wrote {@code muffled}, 188A {@code Muffled}, 198A {@code muffled} and {@code tilted}. A chunk
 * with none of them is the oldest release whose marked chunks were saved as late as it was; failing that, one saved before
 * the first save of a newer release is the newest older release seen in the world; else the world's release, counted in
 * the report when an older release was seen. The world's release is level.dat's, unless the markers show a newer one or
 * level.dat names none (a world opened once without the importer loses it, an earlier note may be stale): then the newest marked. Worked out once before anything converts and kept beside the state file.
 */
final class NeoVersions {
    static final String NEWEST = "198A";
    static final List<String> RELEASES = List.of("128A", "188A", NEWEST);
    private final String world;
    /** Chunks saved by another release than {@link #world}, by dimension. */
    private final Map<String, Map<Long, String>> chunks;

    private NeoVersions(String world, Map<String, Map<Long, String>> chunks) {
        this.world = world;
        this.chunks = chunks;
    }

    /** The release players and saved data were last written by: level.dat's, else the newest marked one, else the newest. */
    String world() {
        return world;
    }

    String chunk(String dim, int cx, int cz) {
        return chunks.getOrDefault(dim, Map.of()).getOrDefault(ChunkPos.asLong(cx, cz), world);
    }

    static NeoVersions load(TableCtx ctx, String levelVersion) throws IOException {
        Path file = ctx.world.resolve(ctx.names.prefix() + "_releases.dat");
        CompoundTag saved = AtomicNbt.read(file);
        if (saved != null) return read(saved);
        NeoVersions versions = scan(ctx, RELEASES.contains(levelVersion) ? levelVersion : null, levelVersion);
        AtomicNbt.writeCompressed(versions.write(), file);
        return versions;
    }

    private record Seen(String release, long lastUpdate) {}

    /** {@code known} is level.dat's release, or null when it names none this importer knows: then the chunk markers tell. */
    private static NeoVersions scan(TableCtx ctx, String known, String levelVersion) throws IOException {
        Map<String, Map<Long, Seen>> seen = new ConcurrentHashMap<>();
        Map<String, Long> latest = new ConcurrentHashMap<>();
        Map<String, Long> earliest = new ConcurrentHashMap<>();
        List<Runnable> jobs = new ArrayList<>();
        for (Map.Entry<String, Path> dim : Dimensions.all(ctx.world).entrySet()) {
            Map<Long, Seen> own = seen.computeIfAbsent(dim.getKey(), k -> new ConcurrentHashMap<>());
            for (Path region : RegionIo.regionFiles(dim.getValue().resolve("region"))) {
                jobs.add(() -> {
                    try {
                        RegionIo.readOnly(region, (pos, chunk) -> {
                            String release = marker(chunk);
                            long lastUpdate = chunk.getLong("LastUpdate");
                            own.put(pos.toLong(), new Seen(release, lastUpdate));
                            if (release != null && !release.equals(NEWEST)) latest.merge(release, lastUpdate, Math::max);
                            if (release != null) earliest.merge(release, lastUpdate, Math::min);
                            return true;
                        });
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
            }
        }
        try {
            jobs.parallelStream().forEach(Runnable::run);
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
        String marked = earliest.isEmpty() ? null : newestMarked(earliest);
        String world = known == null ? marked == null ? NEWEST : marked
                : marked != null && RELEASES.indexOf(marked) > RELEASES.indexOf(known) ? marked : known;
        if (!world.equals(known))
            ctx.report.line("level.dat names Neo release " + levelVersion + ", but its chunks were saved by " + (marked == null ? "no release that tells"
                    : "Neo " + marked) + "; players, saved data and unmarked chunks read as Neo " + world);
        Map<String, Map<Long, String>> chunks = new HashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        boolean older = latest.keySet().stream().anyMatch(r -> RELEASES.indexOf(r) < RELEASES.indexOf(world));
        int unsure = 0;
        for (Map.Entry<String, Map<Long, Seen>> dim : seen.entrySet()) {
            for (Map.Entry<Long, Seen> e : dim.getValue().entrySet()) {
                String release = decide(e.getValue(), latest, earliest, world);
                if (release == null) {
                    release = world;
                    if (older) unsure++;
                }
                counts.merge(release, 1, Integer::sum);
                if (!release.equals(world)) chunks.computeIfAbsent(dim.getKey(), k -> new HashMap<>()).put(e.getKey(), release);
            }
        }
        counts.forEach((release, n) -> ctx.report.count("chunks read as Neo " + release, n));
        if (older) {
            ctx.report.count("chunks with no release marker read as level.dat's Neo " + world + " (an older release was seen, may be wrong)", unsure);
            ctx.report.line("player files are read as level.dat's Neo " + world + "; this world also holds chunks of an older release, so"
                    + " a player last online before the upgrade may have fluid numbers of that release");
        }
        return new NeoVersions(world, chunks);
    }

    private static String newestMarked(Map<String, Long> earliest) {
        for (int i = RELEASES.size() - 1; i >= 0; i--) if (earliest.containsKey(RELEASES.get(i))) return RELEASES.get(i);
        return NEWEST;
    }

    /** The release of one chunk; null when nothing tells and level.dat's release is a guess. */
    private static String decide(Seen seen, Map<String, Long> latest, Map<String, Long> earliest, String world) {
        if (seen.release() != null) return seen.release().equals(NEWEST) ? world : seen.release();
        for (String release : RELEASES) {
            Long last = latest.get(release);
            if (last != null && seen.lastUpdate() <= last) return release;
        }
        // saved before the first save of a newer release: the newest older release this world shows
        for (int n = 1; n < RELEASES.size(); n++) {
            Long first = earliest.get(RELEASES.get(n));
            if (first == null || seen.lastUpdate() >= first) continue;
            for (int o = n - 1; o >= 0; o--) if (latest.containsKey(RELEASES.get(o))) return RELEASES.get(o);
        }
        Long first = earliest.get(world);
        return first != null && seen.lastUpdate() >= first ? world : null;
    }

    /** The release a chunk's port block entities were written by, or null when it has none to tell. */
    static String marker(CompoundTag chunk) {
        String found = null;
        for (Tag t : chunk.getList("block_entities", Tag.TAG_COMPOUND)) {
            CompoundTag be = (CompoundTag) t;
            if (!be.getString("id").startsWith("hbmsntm:")) continue;
            if (be.contains("tilted")) return NEWEST;
            if (be.contains("Muffled")) found = "188A";
            else if (be.contains("muffled") && found == null) found = "128A";
        }
        return found;
    }

    private CompoundTag write() {
        CompoundTag out = new CompoundTag();
        out.putString("world", world);
        CompoundTag dims = new CompoundTag();
        chunks.forEach((dim, map) -> {
            Map<String, List<Long>> byRelease = new HashMap<>();
            map.forEach((pos, release) -> byRelease.computeIfAbsent(release, k -> new ArrayList<>()).add(pos));
            CompoundTag releases = new CompoundTag();
            byRelease.forEach((release, list) -> releases.put(release, new LongArrayTag(list)));
            dims.put(dim, releases);
        });
        out.put("dims", dims);
        return out;
    }

    private static NeoVersions read(CompoundTag saved) {
        Map<String, Map<Long, String>> chunks = new HashMap<>();
        CompoundTag dims = saved.getCompound("dims");
        for (String dim : dims.getAllKeys()) {
            CompoundTag releases = dims.getCompound(dim);
            Map<Long, String> map = chunks.computeIfAbsent(dim, k -> new HashMap<>());
            for (String release : releases.getAllKeys()) for (long pos : releases.getLongArray(release)) map.put(pos, release);
        }
        return new NeoVersions(saved.getString("world"), chunks);
    }
}
