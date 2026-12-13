package com.hbm.portimport.source.rebirth;

import com.hbm.portimport.engine.PackedSection;
import com.hbm.portimport.target.Continuum;
import com.hbm.portimport.toolkit.BlockTable;
import com.hbm.portimport.toolkit.TableChunks;
import com.hbm.portimport.toolkit.TableCtx;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

/**
 * Rebirth chunks: the table conversion, plus the radiation Rebirth keeps in the chunk's root ({@code hfr_*}) and the
 * multiblock filler cells, whose block entities only name their core and are rebuilt from it.
 */
public final class RebirthChunks extends TableChunks<TableCtx> {
    static final String SIMPLE = "hfr_simple_radiation";
    static final String PRISM = "hfr_prism_radiation_";
    private static final String EXISTS = "hfr_prism_exists_";
    /** Rebirth's own block-migration stamp: which of its builds last saw the chunk. */
    static final String MIGRATIONS = "hfr_migrations_version";
    static final String CELL_BE = RebirthSource.MOD + ":multiblock_dummy";
    private static final String BEAM = RebirthSource.MOD + ":spotlight_beam";
    private static final Set<String> CELL_KEYS = Set.of("id", "x", "y", "z", "keepPacked", "CorePos", "tx", "ty", "tz", "LegacyExtra");

    @Override
    public @Nullable CompoundTag convert(TableCtx ctx, String dim, CompoundTag chunk) {
        boolean changed = radiation(ctx, dim, chunk);
        changed |= cells(ctx, chunk);
        changed |= CraneSides.apply(chunk);
        changed |= beams(chunk);
        CompoundTag out = super.convert(ctx, dim, chunk);
        return out != null ? out : changed ? chunk : null;
    }

    /**
     * Only the store Rebirth reads: a section's PRISM value while its exists flag is set; the chunk's simple value only
     * outside PRISM, while the dimension's {@code .dat} holds nothing for the chunk and has not stopped reading chunks.
     */
    private boolean radiation(TableCtx ctx, String dim, CompoundTag chunk) {
        boolean changed = false;
        int cx = chunk.getInt("xPos"), cz = chunk.getInt("zPos");
        boolean prism = chunk.getAllKeys().stream().anyMatch(key -> key.startsWith(EXISTS));
        for (String key : List.copyOf(chunk.getAllKeys())) {
            if (key.equals(SIMPLE)) {
                if (prism || WorldData.radiationStore(ctx, dim).covers(cx, cz)) ctx.report.count("radiation Rebirth no longer reads dropped");
                else WorldData.chunk(ctx, dim, cx, cz, chunk.getFloat(key));
            } else if (key.startsWith(PRISM)) {
                String index = key.substring(PRISM.length());
                if (chunk.getBoolean(EXISTS + index)) WorldData.section(ctx, dim, cx, cz, Integer.parseInt(index), chunk.getFloat(key));
                else ctx.report.count("radiation Rebirth no longer reads dropped");
            } else if (key.startsWith("hfr_prism_resistance_") || key.startsWith(EXISTS)) {
                // PRISM's own pocket bookkeeping; Continuum rebuilds its pockets from the blocks
                ctx.report.count("radiation bookkeeping dropped");
            } else if (key.equals(MIGRATIONS)) {
                ctx.report.count("port migration stamps dropped");
            } else {
                continue;
            }
            chunk.remove(key);
            changed = true;
        }
        if (prism) WorldData.prismChunk(ctx, dim, cx, cz);
        return changed;
    }

    /**
     * A spotlight beam's incoming light ({@code mask}, a bit per {@link Direction} ordinal) is six block-state flags in
     * Continuum; the palette entry takes them for the block table to copy, and the block entity is dropped as derived.
     */
    private static boolean beams(CompoundTag chunk) {
        Map<Integer, CompoundTag> sections = new HashMap<>();
        for (Tag t : chunk.getList("sections", Tag.TAG_COMPOUND)) sections.put((int) ((CompoundTag) t).getByte("Y"), (CompoundTag) t);
        Map<Integer, PackedSection> packed = new HashMap<>();
        for (Tag t : chunk.getList("block_entities", Tag.TAG_COMPOUND)) {
            CompoundTag be = (CompoundTag) t;
            if (!be.getString("id").equals(BEAM) || !be.contains("mask")) continue;
            int y = be.getInt("y");
            CompoundTag section = sections.get(y >> 4);
            if (section == null) continue;
            PackedSection p = packed.computeIfAbsent(y >> 4, k -> new PackedSection(section.getCompound("block_states")));
            int at = PackedSection.indexOf(be.getInt("x"), y, be.getInt("z"));
            CompoundTag state = p.palette.getCompound(p.index[at]).copy();
            if (!state.getString("Name").equals(BEAM)) continue;
            CompoundTag props = state.getCompound("Properties");
            for (Direction d : Direction.values()) props.putString(d.getName(), Boolean.toString((be.getInt("mask") & 1 << d.ordinal()) != 0));
            state.put("Properties", props);
            int found = p.palette.indexOf(state);
            if (found < 0) {
                p.palette.add(state);
                found = p.palette.size() - 1;
            }
            p.index[at] = found;
        }
        packed.forEach((y, p) -> p.store(sections.get(y).getCompound("block_states")));
        return !packed.isEmpty();
    }

    /** Filler cells' block entities leave the chunk: they hold only their core's position and proxy flags. */
    private boolean cells(TableCtx ctx, CompoundTag chunk) {
        ListTag list = chunk.getList("block_entities", Tag.TAG_COMPOUND);
        int before = list.size();
        list.removeIf(t -> CELL_BE.equals(((CompoundTag) t).getString("id")) && cellOnly((CompoundTag) t));
        ctx.report.count("multiblock cell block entities dropped", before - list.size());
        // Forge writes "DUMMY" with no data for a block entity world generation made before its type was known
        int cells = list.size();
        list.removeIf(t -> "DUMMY".equals(((CompoundTag) t).getString("id")) && ((CompoundTag) t).size() <= 4);
        ctx.report.count("empty placeholder block entities dropped", cells - list.size());
        return list.size() != before;
    }

    /** A filler cell whose data is only the link to its core, as Rebirth writes every one; anything else is parked. */
    private static boolean cellOnly(CompoundTag be) {
        for (String key : be.getAllKeys())
            if (!key.startsWith("Proxy") && !CELL_KEYS.contains(key)) return false;
        return true;
    }

    @Override
    protected @Nullable CompoundTag blockEntity(TableCtx ctx, String dim, CompoundTag be, @Nullable BlockTable.Result result) {
        Machines.STATE.set(result == null ? null : Continuum.state(result.state()));
        try {
            return super.blockEntity(ctx, dim, be, result);
        } finally {
            Machines.STATE.remove();
        }
    }
}
