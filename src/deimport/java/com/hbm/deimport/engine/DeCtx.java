package com.hbm.deimport.engine;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hbm.deimport.DeImport;
import com.hbm.deimport.source.de7.BlockEntities;
import com.hbm.deimport.source.de7.BlockStates;
import com.hbm.delegacy.ContinuumStacks;
import com.hbm.delegacy.DeAddons;
import com.hbm.delegacy.de7.StackContext;
import com.hbm.portimport.engine.Ctx;
import com.hbm.portimport.engine.Datapacks;
import com.hbm.portimport.engine.Dimensions;
import com.hbm.portimport.engine.Journal;
import com.hbm.portimport.engine.Parking;
import com.hbm.portimport.engine.Report;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

/** A DE import's context: the target, DE's graphs and datapack settings, and the live work only DE records. */
public final class DeCtx extends Ctx implements StackContext {
    public static final List<String> KINDS = List.of(CORES, "plotcells", "radiation", "conductors", "piles", "entities", "loot", "stale");
    /** Where DE's power and pneumatic graphs are kept once moved out of Continuum's way, relative to its dimension. */
    public static final String DE_POWER_GRAPH = "data/hbm_de_power_graph.dat";
    public static final String DE_PNEUMATIC_GRAPH = "data/hbm_de_pneumatic_graph.dat";
    private static final String RBMK_DIALS = "data/hbm/hbm/machine_config/rbmk.json";
    public final Target target;
    /** DE addons converted without their Continuum addon: their dimensions keep DE's stamps for when it is installed. */
    public final Set<String> deferredAddons = ConcurrentHashMap.newKeySet();
    public final List<CompoundTag> cores = list(CORES);
    /** An airship's multiblock cells, for the core index the cells find their machine through: {dim, pos, cells}. */
    public final List<CompoundTag> plotCells = list("plotcells");
    /** Radiation to set once the levels are loaded: {dim, pos, density}, one per DE pocket. */
    public final List<CompoundTag> radiation = list("radiation");
    /** Conductors to announce to their network once the levels are loaded: {dim, pos}. */
    public final List<CompoundTag> conductors = list("conductors");
    /** DE pile cores and their member boxes, to link the members once the levels are loaded: {dim, pos, box}. */
    public final List<CompoundTag> piles = list("piles");
    /** Converted entities with HBM data, checked against Continuum's own save once a level exists: {dim, where, nbt}. */
    public final List<CompoundTag> entities = list("entities");
    /** Lazy loot on DE containers Continuum keeps none on, rolled into them once the levels are loaded: {dim, pos, table, seed}. */
    public final List<CompoundTag> loot = list("loot");
    /** What an older importer put in a level for an airship at the airship's place in its plot: {dim, pos, cells or conductor}. */
    public final List<CompoundTag> stale = list("stale");
    /** Unstamped chunks holding DE ids convert, and converted chunks are marked; off for imports an older importer began. */
    public volatile boolean unstampedChunks;

    private final Map<String, Map<Long, String>> ductFluids = new ConcurrentHashMap<>();
    private final Map<String, Map<Long, long[]>> wires = new ConcurrentHashMap<>();
    private byte @Nullable [] lockedKey;
    private @Nullable Long gameTime;
    private boolean lockedKeyRead;
    private @Nullable JsonObject rbmkDials;
    private boolean rbmkDialsRead;

    public DeCtx(Path world, Target target, Parking parking, Report report, Journal journal) throws IOException {
        super(DeImport.SOURCE, world, KINDS, parking, report, journal);
        this.target = target;
    }

    /**
     * Remote links by position: pylon wires from DE's power graph, pipe anchor links from its pipe, exhaust and pneumatic
     * graphs ({@code <dim>/data/hbm_*_graph*.dat}). Continuum keeps both on the block entity.
     */
    public Map<Long, long[]> wires(String dim) {
        return wires.computeIfAbsent(dim, d -> {
            Map<Long, long[]> out = new HashMap<>();
            Path folder;
            try {
                folder = Dimensions.all(world).get(d);
            } catch (IOException e) {
                // an unlistable world has no dimension folders to read graphs from
                return out;
            }
            if (folder == null) return out;
            List<Path> graphs = new ArrayList<>();
            for (String kept : List.of(DE_POWER_GRAPH, DE_PNEUMATIC_GRAPH)) {
                Path file = folder.resolve(kept);
                graphs.add(Files.isRegularFile(file) ? file : folder.resolve(kept.replace("hbm_de_", "hbm_")));
            }
            for (String fluid : List.of("", "_smoke", "_smoke_leaded", "_smoke_poison"))
                graphs.add(folder.resolve("data/hbm_fluid_pipe_graph" + fluid + ".dat"));
            for (Path file : graphs) {
                if (!Files.isRegularFile(file)) continue;
                try {
                    CompoundTag graph = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getCompound("data").getCompound("data");
                    for (Tag t : graph.getList("nodes", Tag.TAG_COMPOUND)) {
                        CompoundTag node = (CompoundTag) t;
                        long[] remote = node.getLongArray("r");
                        if (remote.length == 0) remote = node.getList("r", Tag.TAG_LONG).stream().mapToLong(l -> ((LongTag) l).getAsLong()).toArray();
                        if (remote.length > 0) out.putIfAbsent(node.getLong("p"), remote);
                    }
                } catch (IOException | RuntimeException e) {
                    // an unreadable graph leaves its links out, as a missing one does; the file stays in the backup
                    parking.park("graph", d, file.getFileName().toString(), null);
                }
            }
            return out;
        });
    }

    /**
     * DE's duct fluids by position from its pipe graph ({@code <dim>/data/hbm_fluid_pipe_graph.dat}): every node and
     * every cell of a straight segment carries the fluid of the data entry it points at.
     */
    public Map<Long, String> ductFluids(String dim) {
        return ductFluids.computeIfAbsent(dim, d -> {
            Map<Long, String> out = new HashMap<>();
            try {
                Path folder = Dimensions.all(world).get(d);
                Path file = folder == null ? null : folder.resolve("data/hbm_fluid_pipe_graph.dat");
                if (file == null || !Files.isRegularFile(file)) return out;
                CompoundTag graph = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getCompound("data").getCompound("data");
                ListTag data = graph.getList("data", Tag.TAG_COMPOUND);
                for (Tag t : graph.getList("nodes", Tag.TAG_COMPOUND)) {
                    CompoundTag node = (CompoundTag) t;
                    out.put(node.getLong("p"), data.getCompound(node.getInt("d")).getString("fluid"));
                }
                for (Tag t : graph.getList("segs", Tag.TAG_COMPOUND)) {
                    CompoundTag seg = (CompoundTag) t;
                    String fluid = data.getCompound(seg.getInt("d")).getString("fluid");
                    for (long cell : seg.getLongArray("cells")) out.put(cell, fluid);
                    for (Tag c : seg.getList("cells", Tag.TAG_LONG)) out.put(((LongTag) c).getAsLong(), fluid);
                }
            } catch (IOException | RuntimeException e) {
                // an unreadable graph leaves the ducts untyped, as a missing one does; the file stays in the backup
                parking.park("pipe_graph", d, "hbm_fluid_pipe_graph", null);
            }
            return out;
        });
    }

    /** DE's AES key for sealed crate contents ({@code data/hbm_locked_contents_key.dat}), or null. */
    @Override
    public synchronized byte @Nullable [] lockedContentsKey() {
        if (!lockedKeyRead) {
            lockedKeyRead = true;
            lockedKey = ContinuumStacks.lockedContentsKey(world);
        }
        return lockedKey;
    }

    @Override
    public boolean hasComponent(String id) {
        return target.hasComponent(id);
    }

    @Override
    public @Nullable CompoundTag filledComponents(String item, String fluid, int amount) {
        return target.filledComponents(item, fluid, amount);
    }

    @Override
    public @Nullable List<String> undecodable(CompoundTag stack) {
        return target.undecodable(stack);
    }

    @Override
    public boolean hasEntity(String id) {
        return target.hasEntity(id);
    }

    @Override
    public void entityConverted(CompoundTag entity, String where) {
        add("entities", entityRecord(entity, where));
    }

    private static CompoundTag entityRecord(CompoundTag entity, String where) {
        CompoundTag record = new CompoundTag();
        record.putString("where", where);
        record.put("nbt", entity.copy());
        return record;
    }

    @Override
    public synchronized long gameTime() {
        if (gameTime == null) {
            try {
                Path file = world.resolve("level.dat");
                gameTime = Files.isRegularFile(file)
                        ? NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getCompound("Data").getLong("Time") : 0L;
            } catch (IOException e) {
                // a world whose level.dat cannot be read never got this far; fuses then count from zero
                gameTime = 0L;
            }
        }
        return gameTime;
    }

    /** The built-in definition, else {@code recipe_key} from the definition in this world's datapacks that vanilla uses. */
    @Override
    public synchronized @Nullable String customMachineName(String id) {
        String builtIn = StackContext.super.customMachineName(id);
        if (builtIn != null || !id.contains(":")) return builtIn;
        String entry = "data/" + id.substring(0, id.indexOf(':')) + "/hbm/custom_machine/" + id.substring(id.indexOf(':') + 1) + ".json";
        try {
            List<Path> packs = Datapacks.ordered(world);
            for (int i = packs.size() - 1; i >= 0; i--) {
                String json = Datapacks.read(packs.get(i), entry);
                if (json != null) return JsonParser.parseString(json).getAsJsonObject().get("recipe_key").getAsString();
            }
        } catch (IOException | RuntimeException e) {
            // an unreadable pack leaves the machine's type parked, as an unknown definition does
            return null;
        }
        return null;
    }

    /** DE's RBMK settings from the highest-priority world datapack that overrides them, or null. */
    public synchronized @Nullable JsonObject rbmkDials() {
        if (rbmkDialsRead) return rbmkDials;
        rbmkDialsRead = true;
        try {
            for (Path pack : Datapacks.ordered(world)) {
                try {
                    String json = Datapacks.read(pack, RBMK_DIALS);
                    if (json != null) rbmkDials = JsonParser.parseString(json).getAsJsonObject();
                } catch (IOException | RuntimeException e) {
                    // vanilla skips a pack it cannot open; its RBMK settings stay at Continuum's defaults
                    report.line("datapack " + pack.getFileName() + " cannot be read; its RBMK settings were not carried over");
                }
            }
        } catch (IOException e) {
            report.line("the world's datapacks cannot be listed; RBMK settings were not carried over");
        }
        return rbmkDials;
    }

    /** The RBMK column height DE's datapack sets, core included, or null for the default. */
    public @Nullable Integer rbmkColumnHeight() {
        JsonObject dials = rbmkDials();
        JsonElement height = dials == null ? null : dials.get("column_height");
        return height != null && height.isJsonPrimitive() && height.getAsJsonPrimitive().isNumber() ? height.getAsInt() : null;
    }

    @Override
    public CompoundTag blockState(CompoundTag state) {
        return BlockStates.convert(state, target).entry();
    }

    @Override
    public boolean blockEntity(CompoundTag be, CompoundTag state, String where) {
        String type = target.blockEntityType(state.getString("Name"), state.getCompound("Properties"));
        if (type == null) {
            park("block_entity", where, be.getString("id"), be);
            return false;
        }
        BlockEntities.convert(be, type, this, null, where);
        return true;
    }

    /** A player file's HBM attachments, checked like an entity's. */
    public void playerConverted(CompoundTag player, String where) {
        if (player.getCompound("neoforge:attachments").getAllKeys().stream().noneMatch(DeAddons::isTarget)) return;
        CompoundTag record = entityRecord(player, where);
        record.putBoolean("player", true);
        add("entities", record);
    }

    @Override
    public @Nullable String weaponModName(int id) {
        return target.weaponModName(id);
    }

    /** {@code plot}: in an airship, joined to the graph without loading the ship. */
    public void conductor(String dim, long pos, boolean plot) {
        CompoundTag tag = new CompoundTag();
        tag.putString("dim", dim);
        tag.putLong("pos", pos);
        if (plot) tag.putBoolean("plot", true);
        add("conductors", tag);
    }

    public void radiation(String dim, long pos, double density) {
        CompoundTag tag = new CompoundTag();
        tag.putString("dim", dim);
        tag.putLong("pos", pos);
        tag.putDouble("density", density);
        add("radiation", tag);
    }
}
