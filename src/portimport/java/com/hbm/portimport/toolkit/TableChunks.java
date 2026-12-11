package com.hbm.portimport.toolkit;

import com.google.gson.JsonObject;
import com.hbm.portimport.engine.PackedSection;
import com.hbm.portimport.steps.RegionsStep;
import com.hbm.portimport.target.Continuum;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * Converts chunks through a port's tables. A chunk that names nothing of the port's is left as it is, so a run after a
 * crash, or a rerun, changes nothing. Block states go through {@link BlockTable}; a refunded block becomes a chest
 * holding its item, a parked one air with its state and block entity kept. Block entities of mapped blocks take
 * Continuum's type (a registered {@link Tables.BlockEntityMapper} converts their data), and every block entity's stacks
 * are converted. Entity chunks go through {@link TableCtx#entities}.
 */
public class TableChunks<C extends TableCtx> implements RegionsStep.Chunks<C> {
    @Override
    public UnaryOperator<CompoundTag> terrain(C ctx, String dim) {
        return chunk -> convert(ctx, dim, chunk);
    }

    @Override
    public BiConsumer<ListTag, String> entities(C ctx, String dim) {
        return (list, where) -> ctx.entities(list, where);
    }

    /** The converted chunk, or null when it holds nothing of the port's. */
    public @Nullable CompoundTag convert(C ctx, String dim, CompoundTag chunk) {
        if (!ctx.mentions(chunk)) return null;
        int cx = chunk.getInt("xPos"), cz = chunk.getInt("zPos");
        ListTag blockEntities = chunk.getList("block_entities", Tag.TAG_COMPOUND);
        Map<Long, CompoundTag> bes = new HashMap<>();
        for (Tag t : blockEntities) {
            CompoundTag be = (CompoundTag) t;
            bes.put(BlockPos.asLong(be.getInt("x"), be.getInt("y"), be.getInt("z")), be);
        }
        // the new state of every port block, by position, for its block entity
        Map<Long, BlockTable.Result> placed = new HashMap<>();
        for (Tag s : chunk.getList("sections", Tag.TAG_COMPOUND)) {
            CompoundTag section = (CompoundTag) s;
            if (section.contains("block_states", Tag.TAG_COMPOUND)) blocks(ctx, dim, cx, section.getByte("Y"), cz, section.getCompound("block_states"), bes, placed);
            if (section.contains("biomes", Tag.TAG_COMPOUND)) biomes(ctx, section.getCompound("biomes"));
        }
        ListTag out = new ListTag();
        for (CompoundTag be : bes.values()) {
            long pos = BlockPos.asLong(be.getInt("x"), be.getInt("y"), be.getInt("z"));
            CompoundTag kept = blockEntity(ctx, dim, be, placed.get(pos));
            if (kept != null) out.add(kept);
        }
        chunk.put("block_entities", out);
        ticks(ctx, chunk);
        structures(ctx, dim, cx, cz, chunk.getCompound("structures"));
        ctx.report.count("chunks converted");
        return chunk;
    }

    private void blocks(C ctx, String dim, int cx, int sy, int cz, CompoundTag states, Map<Long, CompoundTag> bes, Map<Long, BlockTable.Result> placed) {
        ListTag palette = states.getList("palette", Tag.TAG_COMPOUND);
        BlockTable.Result[] results = new BlockTable.Result[palette.size()];
        boolean any = false;
        for (int i = 0; i < palette.size(); i++) {
            if (!ctx.tables.isSource(palette.getCompound(i).getString("Name"))) continue;
            results[i] = ctx.tables.blocks.convert(palette.getCompound(i));
            any = true;
        }
        if (!any) return;
        PackedSection packed = new PackedSection(states);
        int chest = -1;
        for (int b = 0; b < PackedSection.SIZE; b++) {
            BlockTable.Result result = results[packed.index[b]];
            if (result == null) continue;
            int x = cx * 16 + (b & 15), y = sy * 16 + (b >> 8), z = cz * 16 + ((b >> 4) & 15);
            long pos = BlockPos.asLong(x, y, z);
            String where = dim + " " + x + "," + y + "," + z;
            CompoundTag original = palette.getCompound(packed.index[b]);
            switch (result.action()) {
                case CORE -> ctx.core(dim, pos, result.state().getString("Name"));
                case REFUND -> {
                    if (chest < 0) {
                        palette.add(Continuum.refundChest());
                        chest = palette.size() - 1;
                    }
                    packed.index[b] = chest;
                    CompoundTag refunded = refund(ctx, original, result.refund(), result.count(), x, y, z, where);
                    CompoundTag old = bes.put(pos, refunded);
                    if (old != null) ctx.park("block_entity", where, old.getString("id"), old);
                    ctx.report.count("blocks refunded");
                    continue;
                }
                case PARK -> {
                    CompoundTag kept = new CompoundTag();
                    kept.put("state", original.copy());
                    CompoundTag be = bes.remove(pos);
                    if (be != null) kept.put("block_entity", be);
                    ctx.park("block", where, original.getString("Name"), kept);
                    ctx.report.count("blocks parked");
                }
                case CELL, AIR -> {
                    CompoundTag be = bes.remove(pos);
                    // a cell's link to its core: the live phase places Continuum's own cell
                    if (be != null && IdTable.DERIVED.equals(ctx.tables.blockEntities.get(be.getString("id")))) ctx.report.count("cell links rebuilt from their cores");
                    else if (be != null) ctx.park("block_entity", where, be.getString("id"), be);
                }
                default -> {}
            }
            placed.put(pos, result);
        }
        for (int i = 0; i < results.length; i++) if (results[i] != null) palette.set(i, results[i].state());
        packed.store(states);
        ctx.report.count("sections converted");
    }

    /** A chest holding the refunded block's items; with no item here, the block is kept in the leftovers instead. */
    private CompoundTag refund(C ctx, CompoundTag original, @Nullable String item, int count, int x, int y, int z, String where) {
        CompoundTag chest = new CompoundTag();
        chest.putString("id", "minecraft:chest");
        chest.putInt("x", x);
        chest.putInt("y", y);
        chest.putInt("z", z);
        ListTag items = new ListTag();
        int max = item == null ? 0 : Math.max(1, Continuum.maxStackSize(item));
        for (int slot = 0, left = count; item != null && left > 0 && slot < 27; slot++, left -= max) {
            CompoundTag stack = PortStacks.write(item, Math.min(left, max), new JsonObject(), ctx.registries);
            if (stack == null) break;
            stack.putByte("Slot", (byte) slot);
            items.add(stack);
        }
        if (items.isEmpty()) ctx.park("block", where, original.getString("Name"), original.copy());
        chest.put("Items", items);
        return chest;
    }

    /** A block entity holding only its id and place, which loader attachments aside say nothing. */
    private static boolean dataless(CompoundTag be) {
        for (String key : be.getAllKeys())
            if (!List.of("id", "x", "y", "z", "keepPacked", "components").contains(key)) return false;
        return true;
    }

    /**
     * Scheduled ticks name their block or fluid: a port tick takes its Continuum block's or fluid's id, or is dropped with
     * its block, as vanilla drops a tick whose id it does not know.
     */
    private void ticks(C ctx, CompoundTag chunk) {
        for (String key : List.of("block_ticks", "fluid_ticks")) {
            ListTag ticks = chunk.getList(key, Tag.TAG_COMPOUND);
            for (int i = ticks.size() - 1; i >= 0; i--) {
                CompoundTag tick = ticks.getCompound(i);
                String id = tick.getString("i");
                if (!ctx.tables.isSource(id)) continue;
                String to = key.equals("block_ticks") ? ctx.tables.blocks.targetOf(id) : fluid(ctx.tables.fluids.byName(id));
                if (to != null) {
                    tick.putString("i", to);
                } else {
                    ticks.remove(i);
                    ctx.report.count("scheduled ticks dropped");
                }
            }
        }
    }

    /** A Continuum fluid id that is a registered fluid, else null. */
    private static @Nullable String fluid(@Nullable String id) {
        ResourceLocation rl = id == null ? null : ResourceLocation.tryParse(id);
        return rl != null && BuiltInRegistries.FLUID.containsKey(rl) ? id : null;
    }

    /**
     * The port's structures: a start names the port's structure and piece types, which no registry here reads, so it is
     * kept in the leftovers; references only point at starts, and go with them. The blocks stay where they are.
     */
    private void structures(C ctx, String dim, int cx, int cz, CompoundTag structures) {
        CompoundTag starts = structures.getCompound("starts");
        for (String id : List.copyOf(starts.getAllKeys())) {
            if (!ctx.tables.isSource(id)) continue;
            ctx.park("structure_start", dim + " chunk " + cx + "," + cz, id, starts.get(id));
            starts.remove(id);
        }
        CompoundTag references = structures.getCompound("References");
        for (String id : List.copyOf(references.getAllKeys())) if (ctx.tables.isSource(id)) references.remove(id);
    }

    private void biomes(C ctx, CompoundTag biomes) {
        ListTag palette = biomes.getList("palette", Tag.TAG_STRING);
        for (int i = 0; i < palette.size(); i++) {
            String id = palette.getString(i);
            if (!ctx.tables.isSource(id)) continue;
            String to = ctx.tables.biomes.get(id);
            palette.set(i, StringTag.valueOf(to == null || to.equals(IdTable.PARK) ? "minecraft:plains" : to));
            ctx.report.count("biomes renamed");
        }
    }

    /**
     * A block entity after its block was converted: a port block entity on a mapped block takes Continuum's type (its
     * mapper converts its data), any other port block entity is parked; every block entity's stacks are converted.
     */
    protected @Nullable CompoundTag blockEntity(C ctx, String dim, CompoundTag be, @Nullable BlockTable.Result result) {
        String where = dim + " " + be.getInt("x") + "," + be.getInt("y") + "," + be.getInt("z");
        String id = be.getString("id");
        // worldgen's placeholder, without data: vanilla builds the block entity of the block that stands there on load
        if (id.equals("DUMMY"))
            return result == null || result.action() == BlockTable.Action.MAP || result.action() == BlockTable.Action.CORE ? be : null;
        if (ctx.tables.isSource(id) || result != null && result.action() != BlockTable.Action.REFUND) {
            String type = result == null ? null : Continuum.blockEntityType(result.state().getString("Name"), result.state().getCompound("Properties"));
            Tables.BlockEntityMapper mapper = ctx.tables.mappers.get(id);
            String renamed = ctx.tables.blockEntities.get(id);
            CompoundTag out = null;
            if (type != null && mapper != null) {
                out = mapper.map(be, type, result.state(), ctx, where);
            } else if (type != null && renamed != null && renamed.equals(type)) {
                out = be.copy();
                out.putString("id", type);
            }
            if (out == null && type == null && (IdTable.DERIVED.equals(renamed) || dataless(be))) {
                // Continuum's block keeps nothing here, and the port's block entity held nothing but its own place
                ctx.report.count("block entities with nothing to keep dropped");
                return null;
            }
            if (out == null) {
                String why = type == null ? "its block makes no block entity" : mapper != null ? "its mapper refused it"
                        : renamed == null ? "no row" : "Continuum's block makes " + type;
                ctx.park("block_entity", where + " (" + why + ")", id, be);
                ctx.report.count("block entities parked");
                return null;
            }
            out.putInt("x", be.getInt("x"));
            out.putInt("y", be.getInt("y"));
            out.putInt("z", be.getInt("z"));
            ctx.held(out, where);
            ctx.report.count("block entities converted");
            return out;
        }
        ctx.held(be, where);
        return be;
    }
}
