package com.hbm.portimport.engine;

import com.hbm.portimport.Names;
import com.hbm.portimport.Source;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.stream.Stream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

/**
 * Shared state of one import run: the parking file, the report and what the live phase must finish. Work for the live
 * phase is collected per {@link Unit}, by kind, and kept in the unit's shard until the live phase has done it. A
 * source extends this with what its converters need.
 */
public class Ctx {
    /** Live work every source may record: multiblock cores to rebuild once the levels are loaded, {dim, pos, block}. */
    public static final String CORES = "cores";
    /** The unit holding live work that waits for a dimension. */
    static final String WAITING = "live waiting";
    public final Source<?> source;
    public final Names names;
    public final Path world;
    public final Parking parking;
    public final Report report;
    public final Journal journal;
    private final Map<String, List<CompoundTag>> lists = new LinkedHashMap<>();
    private final ThreadLocal<String> location = new ThreadLocal<>();
    private boolean globalChanged;

    /** {@code kinds}: the live work this source records, in no particular order; {@link #CORES} is always one. */
    public Ctx(Source<?> source, Path world, List<String> kinds, Parking parking, Report report, Journal journal) throws IOException {
        this.source = source;
        this.names = source.names();
        this.world = world;
        this.parking = parking;
        this.report = report;
        this.journal = journal;
        for (String kind : kinds) lists.put(kind, new ArrayList<>());
        lists.putIfAbsent(CORES, new ArrayList<>());
        CompoundTag old = AtomicNbt.read(world.resolve(names.pending()));
        if (old != null) for (String kind : lists.keySet()) old.getList(kind, Tag.TAG_COMPOUND).forEach(t -> add(kind, Unit.GLOBAL, (CompoundTag) t));
        for (Unit unit : parking.loaded) {
            // a merged shard's work was done and saved before the leftovers file named it
            if (parking.merged.contains(unit.name)) continue;
            for (Map.Entry<String, ListTag> e : unit.pending.entrySet()) {
                for (Tag t : e.getValue()) {
                    // work of a kind this importer no longer does is kept, not dropped
                    if (lists.containsKey(e.getKey())) add(e.getKey(), unit.name, (CompoundTag) t);
                    else parking.park("live_record", unit.name, e.getKey(), t);
                }
            }
        }
    }

    public Set<String> kinds() {
        return lists.keySet();
    }

    public List<CompoundTag> list(String kind) {
        List<CompoundTag> list = lists.get(kind);
        if (list == null) throw new IllegalArgumentException(kind);
        return list;
    }

    private void add(String kind, String unit, CompoundTag tag) {
        tag.putString("unit", unit);
        list(kind).add(tag);
        if (unit.equals(Unit.GLOBAL)) globalChanged = true;
    }

    /** Live-phase work: into the unit converting on this thread, else straight into the lists. */
    public synchronized void add(String kind, CompoundTag tag) {
        Unit unit = Unit.current();
        if (unit != null) unit.addPending(kind, tag);
        else add(kind, Unit.GLOBAL, tag);
    }

    /** Starts collecting this thread's records for one store; nothing it parks or leaves counts until {@link #commit}. */
    public Unit begin(String name) {
        Unit unit = new Unit(name);
        Unit.set(unit);
        return unit;
    }

    /**
     * Writes the unit's shard, then lets its records replace an interrupted run's. Called right before the store itself
     * is replaced, so a crash in between converts the store again into the same shard.
     */
    public void commit(Unit unit) throws IOException {
        Unit.set(null);
        boolean earlier = parking.earlier.contains(unit.name);
        Unit shard = new Unit(unit.name);
        shard.parked.addAll(parking.kept(unit));
        shard.parked.addAll(unit.parked);
        synchronized (this) {
            for (String kind : lists.keySet()) {
                if (earlier)
                    for (CompoundTag t : list(kind)) if (unit.name.equals(t.getString("unit")) && !unit.replaces(t)) shard.pending(kind).add(t);
                shard.pending(kind).addAll(unit.pending(kind));
            }
        }
        AtomicNbt.write(shard.toTag(), parking.shards().resolve(unit.file()));
        synchronized (this) {
            for (String kind : lists.keySet()) {
                if (earlier) list(kind).removeIf(t -> unit.name.equals(t.getString("unit")) && unit.replaces(t));
                for (Tag t : unit.pending(kind)) add(kind, unit.name, (CompoundTag) t);
            }
        }
        parking.replace(unit);
    }

    /** Drops what the unit collected: its store was not replaced, so an earlier run's shard still stands. */
    public void abandon(Unit unit) {
        Unit.set(null);
    }

    /** Takes back a committed unit whose store could not be replaced after all, so that its work is done again later. */
    public synchronized void retract(Unit unit) throws IOException {
        for (String kind : lists.keySet()) list(kind).removeIf(t -> unit.name.equals(t.getString("unit")));
        parking.retract(unit);
        Files.deleteIfExists(parking.shards().resolve(unit.file()));
    }

    /** Writes the records no unit owns to their own shard, when they changed since the last write. */
    public synchronized void flushGlobal() throws IOException {
        boolean changed = parking.takeGlobalChange() | globalChanged;
        globalChanged = false;
        if (!changed) return;
        Unit global = new Unit(Unit.GLOBAL);
        parking.units.add(Unit.GLOBAL);
        global.parked.addAll(parking.global());
        for (String kind : lists.keySet())
            for (CompoundTag t : list(kind)) if (Unit.GLOBAL.equals(t.getString("unit"))) global.pending(kind).add(t);
        Path file = parking.shards().resolve(global.file());
        if (global.parked.isEmpty() && global.pending.isEmpty()) Files.deleteIfExists(file);
        else AtomicNbt.write(global.toTag(), file);
    }

    /**
     * The live phase is done, its levels saved: every record goes into the leftovers file, then the shards and the lists
     * go. {@code waiting} (work for a dimension that does not exist yet) is written to its own shard first, so no crash
     * point loses it, and stays the only work left.
     */
    public synchronized void finishLive(Map<String, List<CompoundTag>> waiting) throws IOException {
        Path dir = parking.shards();
        Unit kept = new Unit(WAITING);
        waiting.forEach((kind, records) -> kept.pending(kind).addAll(records));
        Path keptFile = dir.resolve(kept.file());
        if (!kept.pending.isEmpty()) AtomicNbt.write(kept.toTag(), keptFile);
        // the shards on disk are the ones this run read or wrote, so their names need no second read
        List<String> names = new ArrayList<>(parking.units);
        if (!kept.pending.isEmpty()) names.remove(WAITING);
        parking.writeMain(names);
        if (Files.isDirectory(dir)) {
            try (Stream<Path> list = Files.list(dir)) {
                for (Path p : list.toList()) {
                    String name = p.getFileName().toString();
                    if (!name.contains(".damaged-") && (kept.pending.isEmpty() || !p.equals(keptFile))) Files.delete(p);
                }
            }
        }
        Files.deleteIfExists(world.resolve(this.names.pending()));
        parking.settle();
        parking.writeMain(List.of());
        for (List<CompoundTag> list : lists.values()) list.clear();
        parking.earlier.add(WAITING);
        if (!kept.pending.isEmpty()) parking.units.add(WAITING);
        waiting.forEach((kind, records) -> records.forEach(t -> add(kind, WAITING, t)));
        globalChanged = false;
    }

    /**
     * Moves the records an earlier run left that {@code stale} matches (kind, record) to the leftovers: their store
     * converts again. Their copies are kept before the shards holding them are written without them.
     */
    public synchronized int dropEarlier(BiPredicate<String, CompoundTag> stale) throws IOException {
        Map<String, Unit> earlier = new HashMap<>();
        for (Unit unit : parking.loaded) earlier.put(unit.name, unit);
        Set<Unit> changed = new HashSet<>();
        int dropped = 0;
        for (String kind : lists.keySet()) {
            for (Iterator<CompoundTag> it = list(kind).iterator(); it.hasNext(); ) {
                CompoundTag t = it.next();
                Unit unit = earlier.get(t.getString("unit"));
                if (unit == null || !stale.test(kind, t)) continue;
                it.remove();
                unit.pending(kind).remove(t);
                parking.park("live_record", kind + " " + t.getString("dim"), "converted again", t);
                if (unit.name.equals(Unit.GLOBAL)) globalChanged = true;
                else changed.add(unit);
                dropped++;
            }
        }
        if (dropped == 0) return 0;
        flushGlobal();
        for (Unit unit : changed) {
            Path file = parking.shards().resolve(unit.file());
            if (unit.parked.isEmpty() && unit.pending.values().stream().allMatch(ListTag::isEmpty)) Files.deleteIfExists(file);
            else AtomicNbt.write(unit.toTag(), file);
        }
        return dropped;
    }

    /** Where this thread is converting, for parks made deep in a mapper that knows only a key. */
    public void at(@Nullable String where) {
        if (where == null) location.remove();
        else location.set(where);
    }

    public String where(String key) {
        String at = location.get();
        return at == null ? key : at + " " + key;
    }

    public void park(String kind, String where, String id, @Nullable Tag nbt) {
        parking.park(kind, where, id, nbt);
    }

    public void count(String key, long n) {
        report.count(key, n);
    }

    /** A multiblock core whose cells the live phase places from Continuum's own footprint. */
    public void core(String dim, long pos, String block) {
        CompoundTag tag = new CompoundTag();
        tag.putString("dim", dim);
        tag.putLong("pos", pos);
        tag.putString("block", block);
        add(CORES, tag);
    }

    /** The report file this run appends to. */
    public Path reportFile() {
        return world.resolve(names.report());
    }
}
