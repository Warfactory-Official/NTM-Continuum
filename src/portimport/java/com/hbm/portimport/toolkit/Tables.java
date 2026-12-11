package com.hbm.portimport.toolkit;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * One port's tables, loaded from a classpath folder: {@code blocks.tsv}, {@code items.tsv}, {@code block_entities.tsv},
 * {@code entities.tsv}, {@code biomes.tsv}, {@code advancements.tsv}, {@code dimensions.tsv}, {@code fluids.tsv}; a
 * missing file is an empty table. Block-entity mappers and stack hooks are code, registered on the tables.
 */
public final class Tables {
    /** Converts one port block entity whose type has a mapper; returns Continuum's block entity, or null to park it. */
    public interface BlockEntityMapper {
        @Nullable CompoundTag map(CompoundTag portBe, String continuumType, TableCtx ctx, String where);

        /** With the converted block's state ({@code {Name, Properties}}), for a mapper that builds Continuum's block entity. */
        default @Nullable CompoundTag map(CompoundTag portBe, String continuumType, CompoundTag state, TableCtx ctx, String where) {
            return map(portBe, continuumType, ctx, where);
        }
    }

    /** Continuum components for a stack beyond its row's own, from the port stack's data. */
    public interface StackHook {
        void components(PortStack stack, ItemTable.Row row, JsonObject components, TableCtx ctx, String where);

        /** Edits the built stack through Continuum's own components, after {@link #components}; false parks the stack. */
        default boolean edit(PortStack stack, ItemStack built, TableCtx ctx, String where) {
            return true;
        }
    }

    public final List<String> namespaces;
    public final BlockTable blocks;
    public final ItemTable items;
    public final IdTable blockEntities;
    public final IdTable entities;
    public final IdTable biomes;
    public final IdTable advancements;
    /** Port dimension ids an addon takes over under its own name. */
    public final IdTable dimensions;
    public final FluidTable fluids;
    public final Map<String, BlockEntityMapper> mappers = new HashMap<>();
    public @Nullable StackHook stackHook;

    public Tables(List<String> namespaces, String folder) {
        this(namespaces, folder, Tables.class);
    }

    /** Tables read through {@code anchor}'s class loader, such as an addon's from its own jar. */
    public Tables(List<String> namespaces, String folder, Class<?> anchor) {
        this.namespaces = namespaces;
        String base = folder.endsWith("/") ? folder : folder + "/";
        blocks = BlockTable.load(anchor, base + "blocks.tsv");
        items = ItemTable.load(anchor, base + "items.tsv");
        blockEntities = IdTable.load(anchor, base + "block_entities.tsv");
        entities = IdTable.load(anchor, base + "entities.tsv");
        biomes = IdTable.load(anchor, base + "biomes.tsv");
        advancements = IdTable.load(anchor, base + "advancements.tsv");
        dimensions = IdTable.load(anchor, base + "dimensions.tsv");
        fluids = FluidTable.load(anchor, base + "fluids.tsv");
    }

    /**
     * Adds another folder's rows to these tables, such as an addon's. For an id both have, the added rows are tried
     * first: an addon takes over single values of a split this table parks without it.
     */
    public void merge(String folder, Class<?> anchor) {
        Tables other = new Tables(namespaces, folder, anchor);
        other.blocks.rows().forEach((id, rows) -> blocks.rows().computeIfAbsent(id, k -> new ArrayList<>()).addAll(0, rows));
        other.items.rows().forEach((id, rows) -> items.rows().computeIfAbsent(id, k -> new ArrayList<>()).addAll(0, rows));
        other.blockEntities.rows().forEach(blockEntities.rows()::putIfAbsent);
        other.entities.rows().forEach(entities.rows()::putIfAbsent);
        other.biomes.rows().forEach(biomes.rows()::putIfAbsent);
        other.advancements.rows().forEach(advancements.rows()::putIfAbsent);
        other.dimensions.rows().forEach(dimensions.rows()::putIfAbsent);
        fluids.merge(other.fluids);
    }

    /** Whether the port wrote this id: its namespace is one of the port's. */
    public boolean isSource(String id) {
        int colon = id.indexOf(':');
        return colon > 0 && namespaces.contains(id.substring(0, colon));
    }
}
