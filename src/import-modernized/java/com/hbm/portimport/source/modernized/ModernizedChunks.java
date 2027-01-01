package com.hbm.portimport.source.modernized;

import com.hbm.blocks.multiblock.BlockMultiblockCore;
import com.hbm.portimport.engine.Dimensions;
import com.hbm.portimport.engine.PackedSection;
import com.hbm.portimport.target.Continuum;
import com.hbm.portimport.toolkit.BlockTable;
import com.hbm.portimport.toolkit.IdTable;
import com.hbm.portimport.toolkit.TableChunks;
import com.hbm.portimport.toolkit.TableCtx;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * The port's chunks: chunk radiation becomes live radiation records, the port's structure starts are parked, machines go
 * through {@link Machines}, and each multiblock core turns to the facing under which Continuum's footprint covers the
 * most of the cells the port placed for it.
 */
final class ModernizedChunks extends TableChunks<TableCtx> {
    private static final String RADIATION_CAP = "hbm_m:chunk_radiation";
    private static final List<String> FACINGS = List.of("north", "south", "west", "east");

    @Override
    public UnaryOperator<CompoundTag> terrain(TableCtx ctx, String dim) {
        ModernizedCtx mctx = (ModernizedCtx) ctx;
        Map<Long, List<Long>> cells;
        try {
            Path folder = Dimensions.all(ctx.world).get(dim);
            cells = folder == null ? Map.of() : mctx.cells(dim, folder);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return chunk -> convert(mctx, dim, chunk, cells);
    }

    @Override
    public BiConsumer<ListTag, String> entities(TableCtx ctx, String dim) {
        return (list, where) -> {
            for (Tag t : list) Living.entity((ModernizedCtx) ctx, (CompoundTag) t, where);
            ctx.entities(list, where);
        };
    }

    private @Nullable CompoundTag convert(ModernizedCtx ctx, String dim, CompoundTag chunk, Map<Long, List<Long>> cells) {
        boolean changed = radiation(ctx, dim, chunk, "ForgeCaps")
                | radiation(ctx, dim, chunk, "neoforge:attachments") | structures(ctx, dim, chunk);
        List<BlockPos> openValves = new ArrayList<>();
        for (Tag t : chunk.getList("block_entities", Tag.TAG_COMPOUND)) {
            CompoundTag be = (CompoundTag) t;
            if (be.getString("id").equals("hbm_m:fluid_valve_be") && be.getBoolean("ValveOpen"))
                openValves.add(new BlockPos(be.getInt("x"), be.getInt("y"), be.getInt("z")));
        }
        ctx.takeCores();
        CompoundTag out = super.convert(ctx, dim, chunk);
        for (BlockPos valve : openValves) changed |= setProperty(chunk, valve, "hbm:fluid_valve", "open", "true");
        for (long[] core : ctx.takeCores()) changed |= face(ctx, chunk, core[0], cells.get(core[0]));
        changed |= ticks(ctx, chunk) | lootTables(ctx, dim, chunk);
        return out != null ? out : changed ? chunk : null;
    }

    /** Scheduled ticks of port blocks: the converted block's own, or dropped with the block. */
    private static boolean ticks(ModernizedCtx ctx, CompoundTag chunk) {
        boolean changed = false;
        for (String key : List.of("block_ticks", "fluid_ticks")) {
            ListTag ticks = chunk.getList(key, Tag.TAG_COMPOUND);
            for (int i = ticks.size() - 1; i >= 0; i--) {
                CompoundTag tick = ticks.getCompound(i);
                String id = tick.getString("i");
                if (!ctx.tables.isSource(id)) continue;
                String to = key.equals("block_ticks") ? ctx.tables.blocks.targetOf(id) : ctx.tables.fluids.byName(id);
                if (to == null || to.isEmpty()) ticks.remove(i);
                else tick.putString("i", to);
                changed = true;
            }
        }
        return changed;
    }

    /** A port loot table an unopened chest still names: Continuum's pool for it, or parked and the chest left empty. */
    private static boolean lootTables(ModernizedCtx ctx, String dim, CompoundTag chunk) {
        boolean changed = false;
        for (Tag t : chunk.getList("block_entities", Tag.TAG_COMPOUND)) {
            CompoundTag be = (CompoundTag) t;
            String table = be.getString("LootTable");
            if (!ctx.tables.isSource(table)) continue;
            String to = ModernizedSource.LOOT_TABLES.get(table);
            if (to == null || to.equals(IdTable.PARK)) {
                ctx.park("loot_table", dim + " " + be.getInt("x") + "," + be.getInt("y") + "," + be.getInt("z"), table, be.get("LootTable"));
                be.remove("LootTable");
                be.remove("LootTableSeed");
            } else {
                be.putString("LootTable", to);
            }
            changed = true;
        }
        return changed;
    }

    /** The port's chunk radiation, a whole-chunk value, kept for the live phase and taken out of the chunk. */
    private static boolean radiation(ModernizedCtx ctx, String dim, CompoundTag chunk, String attachmentKey) {
        CompoundTag caps = chunk.getCompound(attachmentKey);
        if (!caps.contains(RADIATION_CAP)) return false;
        CompoundTag rad = caps.getCompound(RADIATION_CAP);
        caps.remove(RADIATION_CAP);
        if (caps.isEmpty()) chunk.remove(attachmentKey);
        // 0.2.0's blockRadiation is its blocks' hazard summed again on every recount; their share is already in the
        // ambient value, and the converted blocks go on emitting through 1.7's hazards
        float ambient = rad.getFloat("ambientRadiation");
        if (ambient > 0) {
            CompoundTag record = new CompoundTag();
            record.putString("dim", dim);
            record.putInt("cx", chunk.getInt("xPos"));
            record.putInt("cz", chunk.getInt("zPos"));
            record.putFloat("rad", ambient);
            record.putLong("pos", BlockPos.asLong(chunk.getInt("xPos") * 16 + 8, 0, chunk.getInt("zPos") * 16 + 8));
            ctx.add(ModernizedSource.RADIATION, record);
            ctx.report.count("radiated chunks");
        }
        return true;
    }

    /** The port's structure starts and references name structures Continuum does not have: kept in the leftovers. */
    private static boolean structures(ModernizedCtx ctx, String dim, CompoundTag chunk) {
        CompoundTag structures = chunk.getCompound("structures");
        boolean changed = false;
        for (String part : List.of("starts", "References")) {
            CompoundTag map = structures.getCompound(part);
            for (String key : List.copyOf(map.getAllKeys())) {
                if (!ctx.tables.isSource(key)) continue;
                if (part.equals("starts")) ctx.park("structure", dim + " chunk " + chunk.getInt("xPos") + "," + chunk.getInt("zPos"), key, map.get(key));
                map.remove(key);
                changed = true;
            }
        }
        return changed;
    }

    /**
     * Turns the core at {@code pos} to the Continuum facing whose footprint holds the most port cells; a tie keeps the
     * table's facing.
     */
    private static boolean face(ModernizedCtx ctx, CompoundTag chunk, long pos, @Nullable List<Long> portCells) {
        if (portCells == null || portCells.isEmpty()) return false;
        BlockPos at = BlockPos.of(pos);
        for (Tag s : chunk.getList("sections", Tag.TAG_COMPOUND)) {
            CompoundTag section = (CompoundTag) s;
            if (section.getByte("Y") != at.getY() >> 4 || !section.contains("block_states", Tag.TAG_COMPOUND)) continue;
            CompoundTag states = section.getCompound("block_states");
            PackedSection packed = new PackedSection(states);
            int index = PackedSection.indexOf(at.getX(), at.getY(), at.getZ());
            CompoundTag entry = packed.palette.getCompound(packed.index[index]);
            String block = entry.getString("Name");
            CompoundTag props = entry.getCompound("Properties");
            List<String> facings = Continuum.properties(block).get("facing");
            if (facings == null) return false;
            // a state saved without its facing holds the block's default
            BlockState saved = Continuum.state(entry);
            String current = props.contains("facing") ? props.getString("facing")
                    : saved.hasProperty(BlockMultiblockCore.FACING) ? saved.getValue(BlockMultiblockCore.FACING).getSerializedName() : facings.get(0);
            Set<Long> cells = new HashSet<>(portCells);
            String best = current;
            int bestScore = score(block, props, best, pos, cells);
            for (String facing : FACINGS) {
                int score = score(block, props, facing, pos, cells);
                if (score > bestScore) {
                    best = facing;
                    bestScore = score;
                }
            }
            if (best.equals(current)) return false;
            CompoundTag turned = entry.copy();
            CompoundTag turnedProps = turned.getCompound("Properties");
            turnedProps.putString("facing", best);
            turned.put("Properties", turnedProps);
            packed.palette.add(turned);
            packed.index[index] = packed.palette.size() - 1;
            packed.store(states);
            ctx.report.count("multiblock cores turned to their cells");
            return true;
        }
        return false;
    }

    /** Sets one property of the state at {@code pos}, if {@code block} stands there. */
    private static boolean setProperty(CompoundTag chunk, BlockPos pos, String block, String key, String value) {
        for (Tag s : chunk.getList("sections", Tag.TAG_COMPOUND)) {
            CompoundTag section = (CompoundTag) s;
            if (section.getByte("Y") != pos.getY() >> 4 || !section.contains("block_states", Tag.TAG_COMPOUND)) continue;
            CompoundTag states = section.getCompound("block_states");
            PackedSection packed = new PackedSection(states);
            int index = PackedSection.indexOf(pos.getX(), pos.getY(), pos.getZ());
            CompoundTag entry = packed.palette.getCompound(packed.index[index]).copy();
            if (!entry.getString("Name").equals(block)) return false;
            CompoundTag props = entry.getCompound("Properties");
            props.putString(key, value);
            entry.put("Properties", props);
            packed.palette.add(entry);
            packed.index[index] = packed.palette.size() - 1;
            packed.store(states);
            return true;
        }
        return false;
    }

    private static int score(String block, CompoundTag props, String facing, long pos, Set<Long> cells) {
        CompoundTag p = props.copy();
        p.putString("facing", facing);
        if (!Continuum.properties(block).getOrDefault("facing", List.of()).contains(facing)) return -1;
        int hits = 0;
        for (long cell : Continuum.footprint(block, p, pos, null).keySet()) if (cells.contains(cell)) hits++;
        return hits;
    }

    @Override
    protected @Nullable CompoundTag blockEntity(TableCtx ctx, String dim, CompoundTag be, @Nullable BlockTable.Result result) {
        String id = be.getString("id");
        if (!ctx.tables.isSource(id) || result == null || (result.action() != BlockTable.Action.MAP && result.action() != BlockTable.Action.CORE))
            return super.blockEntity(ctx, dim, be, result);
        String where = dim + " " + be.getInt("x") + "," + be.getInt("y") + "," + be.getInt("z");
        BlockPos pos = new BlockPos(be.getInt("x"), be.getInt("y"), be.getInt("z"));
        CompoundTag out = null;
        try {
            out = ModernizedSource.blockEntity(ctx, be, result.state(), where);
        } catch (RuntimeException e) {
            // a Continuum block entity whose load or save needs a level: kept whole below
            ctx.report.line(where + " " + id + " could not be built (" + e + "); kept in the leftovers");
        }
        if (out == null) {
            ctx.park("block_entity", where, id, be);
            ctx.report.count("block entities parked");
            return null;
        }
        out.putInt("x", pos.getX());
        out.putInt("y", pos.getY());
        out.putInt("z", pos.getZ());
        ctx.report.count("block entities converted");
        return out;
    }
}
