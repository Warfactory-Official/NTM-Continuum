package com.hbm.portimport.source.neo;

import com.hbm.portimport.engine.NbtDiff;
import com.hbm.portimport.engine.PackedSection;
import com.hbm.portimport.target.Continuum;
import com.hbm.portimport.toolkit.BlockTable;
import com.hbm.portimport.toolkit.ChunkRadiation;
import com.hbm.portimport.toolkit.TableChunks;
import com.hbm.portimport.toolkit.TableCtx;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Neo chunks: read with the release that saved them, the chunk's radiation recorded for the live phase, multiblock proxy
 * cells dropped (Continuum rebuilds cells from the core), and every mapped block entity loaded and saved again by
 * Continuum so whatever it would drop is parked.
 */
final class NeoChunks extends TableChunks<TableCtx> {
    static final String RADIATION_KEY = "hfr_simple_radiation";
    /** Blocks whose port state carries what Continuum keeps in the block entity. */
    private static final Set<String> STATE_IN_BE = Set.of("hbmsntm:bobblehead", "hbmsntm:plushie", "hbmsntm:plushie_derg",
            "hbmsntm:plushie_hundun", "hbmsntm:plushie_numbernine", "hbmsntm:plushie_yomi");
    private static final Set<String> CHECK_IGNORED = Set.of("id", "x", "y", "z", "keepPacked");
    /** 188A's {@code SoyuzLauncherBlock.HEIGHT}: the real core sits this far above where the launcher was placed. */
    private static final int SOYUZ_HEIGHT = 4;

    @Override
    public UnaryOperator<CompoundTag> terrain(TableCtx table, String dim) {
        NeoCtx ctx = (NeoCtx) table;
        return chunk -> {
            int cx = chunk.getInt("xPos"), cz = chunk.getInt("zPos");
            ctx.release(ctx.versions == null ? null : ctx.versions.chunk(dim, cx, cz));
            try {
                boolean radiation = radiation(ctx, dim, chunk);
                dropProxies(ctx, chunk);
                stateIntoBlockEntities(chunk);
                soyuzCores(ctx, chunk);
                CompoundTag out = convert(ctx, dim, chunk);
                return out != null ? out : radiation ? chunk : null;
            } finally {
                ctx.release(null);
            }
        };
    }

    @Override
    public BiConsumer<ListTag, String> entities(TableCtx table, String dim) {
        NeoCtx ctx = (NeoCtx) table;
        return (list, where) -> {
            String release = null;
            if (!list.isEmpty() && ctx.versions != null) {
                ListTag pos = list.getCompound(0).getList("Pos", Tag.TAG_DOUBLE);
                if (pos.size() == 3) release = ctx.versions.chunk(dim, (int) Math.floor(pos.getDouble(0)) >> 4, (int) Math.floor(pos.getDouble(2)) >> 4);
            }
            ctx.release(release);
            try {
                ctx.entities(list, where);
            } finally {
                ctx.release(null);
            }
        };
    }

    /** The port's one radiation value per chunk, set in the live phase in each section of the chunk. */
    private static boolean radiation(NeoCtx ctx, String dim, CompoundTag chunk) {
        if (!chunk.contains(RADIATION_KEY)) return false;
        float value = chunk.getFloat(RADIATION_KEY);
        chunk.remove(RADIATION_KEY);
        if (value <= 0) return true;
        CompoundTag record = new CompoundTag();
        record.putString("dim", dim);
        record.putLong("pos", new ChunkPos(chunk.getInt("xPos"), chunk.getInt("zPos")).toLong());
        record.putFloat("rad", value);
        ctx.add(NeoSource.RADIATION, record);
        ctx.count("chunks with radiation", 1);
        return true;
    }

    /** Sets the chunk's radiation in every pocket of every section, as the port read one value anywhere in the chunk. */
    static void applyRadiation(TableCtx ctx, ServerLevel level, CompoundTag record) {
        ChunkPos chunk = new ChunkPos(record.getLong("pos"));
        ChunkRadiation.chunk(level, chunk.x, chunk.z, record.getFloat("rad"), false);
        ctx.count("chunk radiation set", 1);
    }

    /** Proxy cells hold only flags and their core's position, which Continuum's cells work out from the core. */
    private static void dropProxies(NeoCtx ctx, CompoundTag chunk) {
        ListTag bes = chunk.getList("block_entities", Tag.TAG_COMPOUND);
        for (int i = bes.size() - 1; i >= 0; i--) {
            if (!bes.getCompound(i).getString("id").equals("hbmsntm:proxy_combo")) continue;
            bes.remove(i);
            ctx.count("multiblock proxy cells rebuilt from their core", 1);
        }
    }

    /** Copies a bobblehead's or plushie's state onto its block entity, whose mapper reads the type from it. */
    private static void stateIntoBlockEntities(CompoundTag chunk) {
        ListTag bes = chunk.getList("block_entities", Tag.TAG_COMPOUND);
        if (bes.isEmpty()) return;
        Map<Long, CompoundTag> byPos = new HashMap<>();
        for (Tag t : bes) {
            CompoundTag be = (CompoundTag) t;
            byPos.put(BlockPos.asLong(be.getInt("x"), be.getInt("y"), be.getInt("z")), be);
        }
        int cx = chunk.getInt("xPos"), cz = chunk.getInt("zPos");
        for (Tag s : chunk.getList("sections", Tag.TAG_COMPOUND)) {
            CompoundTag section = (CompoundTag) s;
            ListTag palette = section.getCompound("block_states").getList("palette", Tag.TAG_COMPOUND);
            boolean any = false;
            for (Tag p : palette) any |= STATE_IN_BE.contains(((CompoundTag) p).getString("Name"));
            if (!any) continue;
            PackedSection packed = new PackedSection(section.getCompound("block_states"));
            int sy = section.getByte("Y");
            for (int b = 0; b < PackedSection.SIZE; b++) {
                CompoundTag entry = palette.getCompound(packed.index[b]);
                if (!STATE_IN_BE.contains(entry.getString("Name"))) continue;
                CompoundTag be = byPos.get(BlockPos.asLong(cx * 16 + (b & 15), sy * 16 + (b >> 8), cz * 16 + ((b >> 4) & 15)));
                if (be == null) continue;
                CompoundTag state = entry.getCompound("Properties").copy();
                state.putString("block", entry.getString("Name"));
                be.put(NeoBlockEntities.STATE, state);
            }
        }
    }

    /**
     * 188A left a second launcher core where the launcher was placed, four blocks under the real one in the same column; it
     * keeps the placer's facing, which may be east too, so it is told by position. Its block becomes a plain cell, and its
     * block entity, which can hold what the player loaded, moves into the real core when the real one is empty.
     */
    private static void soyuzCores(NeoCtx ctx, CompoundTag chunk) {
        ListTag bes = chunk.getList("block_entities", Tag.TAG_COMPOUND);
        Map<Long, CompoundTag> cores = new HashMap<>();
        for (Tag t : bes) {
            CompoundTag be = (CompoundTag) t;
            if (be.getString("id").equals("hbmsntm:soyuz_launcher")) cores.put(BlockPos.asLong(be.getInt("x"), be.getInt("y"), be.getInt("z")), be);
        }
        if (cores.size() < 2) return;
        for (CompoundTag stray : List.copyOf(cores.values())) {
            int x = stray.getInt("x"), y = stray.getInt("y"), z = stray.getInt("z");
            CompoundTag core = cores.get(BlockPos.asLong(x, y + SOYUZ_HEIGHT, z));
            if (core == null || !strayToCell(chunk, x, y, z)) continue;
            ctx.count("stray launcher cores", 1);
            if (!emptyLauncher(core)) continue;
            for (String key : stray.getAllKeys()) if (!NeoBlockEntities.POSITION.contains(key)) core.put(key, stray.get(key).copy());
            bes.remove(stray);
            ctx.count("launcher contents moved to the real core", 1);
        }
    }

    /** Rewrites the stray core's block to a launcher cell; false when the block there is not a launcher core. */
    private static boolean strayToCell(CompoundTag chunk, int x, int y, int z) {
        for (Tag s : chunk.getList("sections", Tag.TAG_COMPOUND)) {
            CompoundTag section = (CompoundTag) s;
            if (section.getByte("Y") != y >> 4) continue;
            CompoundTag states = section.getCompound("block_states");
            PackedSection packed = new PackedSection(states);
            int b = PackedSection.indexOf(x, y, z);
            CompoundTag entry = packed.palette.getCompound(packed.index[b]);
            if (!entry.getString("Name").equals("hbmsntm:soyuz_launcher") || !entry.getCompound("Properties").getString("type").equals("core")) return false;
            CompoundTag cell = entry.copy();
            cell.getCompound("Properties").putString("type", "extra");
            packed.palette.add(cell);
            packed.index[b] = packed.palette.size() - 1;
            packed.store(states);
            return true;
        }
        return false;
    }

    private static boolean emptyLauncher(CompoundTag be) {
        return be.getList("Items", Tag.TAG_COMPOUND).isEmpty() && be.getInt("fuel") == 0 && be.getInt("oxidizer") == 0 && be.getLong("power") == 0;
    }

    @Override
    protected @Nullable CompoundTag blockEntity(TableCtx table, String dim, CompoundTag be, BlockTable.@Nullable Result result) {
        NeoCtx ctx = (NeoCtx) table;
        String where = dim + " " + be.getInt("x") + "," + be.getInt("y") + "," + be.getInt("z");
        if (ctx.tables.isSource(be.getString("id")) && result != null && empty(be)) {
            String type = Continuum.blockEntityType(result.state().getString("Name"), result.state().getCompound("Properties"));
            if (type == null) {
                ctx.count("empty block entities dropped (the Continuum block keeps none)", 1);
                return null;
            }
        }
        CompoundTag out = super.blockEntity(table, dim, be, result);
        if (out != null && result != null && !out.getString("id").equals(be.getString("id"))) check(ctx, out, result.state(), where, be.getString("id"));
        return out;
    }

    /** No data beyond the position, the packing flag and switches left at their defaults. */
    private static boolean empty(CompoundTag be) {
        for (String key : be.getAllKeys()) {
            if (NeoBlockEntities.POSITION.contains(key) || key.equals(NeoBlockEntities.STATE)) continue;
            if ((key.equals("muffled") || key.equals("Muffled") || key.equals("tilted")) && !be.getBoolean(key)) continue;
            return false;
        }
        return !be.contains(NeoBlockEntities.STATE);
    }

    /** Loads the converted block entity into Continuum's and saves it again; whatever it did not keep is parked. */
    private static void check(NeoCtx ctx, CompoundTag tag, CompoundTag entry, String where, String portId) {
        if (ctx.server == null) return;
        BlockPos pos = new BlockPos(tag.getInt("x"), tag.getInt("y"), tag.getInt("z"));
        try {
            BlockState state = Continuum.state(entry);
            if (!(state.getBlock() instanceof EntityBlock entityBlock)) return;
            BlockEntity fresh = entityBlock.newBlockEntity(pos, state);
            CompoundTag shape = fresh == null ? new CompoundTag() : fresh.saveWithoutMetadata(ctx.registries);
            Map<String, Tag> lost = NbtDiff.conformNumbers(tag, shape);
            BlockEntity loaded = BlockEntity.loadStatic(pos, state, tag.copy(), ctx.registries);
            if (loaded == null) {
                lost = NbtDiff.everything(tag, CHECK_IGNORED);
            } else {
                lost.putAll(NbtDiff.withoutDefaults(NbtDiff.lost(tag, loaded.saveWithoutMetadata(ctx.registries), CHECK_IGNORED), shape));
            }
            for (Map.Entry<String, Tag> field : lost.entrySet()) ctx.park("block_entity_field", where + " " + field.getKey(), portId, field.getValue());
            ctx.count("block entities checked", 1);
            ctx.count("block entity fields Continuum did not keep", lost.size());
        } catch (RuntimeException e) {
            // a block entity whose load or save needs a level; counted, its data stays as converted
            ctx.count("block entities unchecked", 1);
        }
    }
}
