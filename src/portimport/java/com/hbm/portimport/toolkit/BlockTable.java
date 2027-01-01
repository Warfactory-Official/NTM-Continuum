package com.hbm.portimport.toolkit;

import com.hbm.portimport.target.Continuum;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.Nullable;

/**
 * Block states: {@code port_id  port_state  action  continuum_id  continuum_state  note}. The rows of one port id are
 * tried in order; the first whose {@code port_state} matches wins ({@code *} or empty matches any, else
 * {@code name=value,...}). {@code continuum_state} is {@code name=value,...}, where {@code $name} copies the port's
 * value; a property Continuum's block lacks, or a value it does not take, falls back to its default. A refund row's
 * {@code continuum_state} may give {@code count=N}, the number of items its chest holds.
 */
public final class BlockTable {
    /** What becomes of a port block. */
    public enum Action {
        /** Continuum's block in the given state. */
        MAP,
        /** A multiblock core: mapped, and its cells placed from Continuum's footprint in the live phase. */
        CORE,
        /** A multiblock cell: air, rebuilt from its core. */
        CELL,
        /** Air, with {@code continuum_id} (an item, {@code count} of it) put in a chest in its place. */
        REFUND,
        /** Air, or the block {@code continuum_id} names (an ore's host rock), the block and its block entity kept in the leftovers. */
        PARK,
        /** Air on purpose (a port-only technical block). */
        AIR
    }

    public record Row(String portId, Map<String, String> match, Action action, String target, Map<String, String> state) {
        boolean matches(CompoundTag properties) {
            for (Map.Entry<String, String> e : match.entrySet())
                if (!e.getValue().equals(properties.getString(e.getKey()))) return false;
            return true;
        }
    }

    /** One block converted: its Continuum state ({@code {Name, Properties}}), and for a refund the item and its count. */
    public record Result(Action action, CompoundTag state, @Nullable String refund, int count) {
        public Result(Action action, CompoundTag state, @Nullable String refund) {
            this(action, state, refund, 1);
        }
    }

    private static final CompoundTag AIR = Continuum.entry("minecraft:air", new CompoundTag());
    private final Map<String, List<Row>> rows = new LinkedHashMap<>();
    private boolean inferCores;

    public void inferCores() {
        inferCores = true;
    }

    public Action action(Row row) {
        if (inferCores && row.action() == Action.MAP && Continuum.isMultiblockCore(row.target())) return Action.CORE;
        return row.action();
    }

    public static BlockTable load(String resource) {
        return load(Tsv.class, resource);
    }

    public static BlockTable load(Class<?> anchor, String resource) {
        BlockTable table = new BlockTable();
        for (String[] r : Tsv.read(anchor, resource, 6)) {
            Action action = r[2].isEmpty() ? Action.MAP : Action.valueOf(r[2].toUpperCase(Locale.ROOT));
            table.add(new Row(r[0], pairs(r[1]), action, r[3], pairs(r[4])));
        }
        return table;
    }

    public BlockTable add(Row row) {
        rows.computeIfAbsent(row.portId(), k -> new ArrayList<>()).add(row);
        return this;
    }

    static Map<String, String> pairs(String text) {
        Map<String, String> out = new LinkedHashMap<>();
        if (text.isEmpty() || text.equals("*")) return out;
        for (String pair : text.split(",")) {
            int eq = pair.indexOf('=');
            if (eq > 0) out.put(pair.substring(0, eq).trim(), pair.substring(eq + 1).trim());
        }
        return out;
    }

    /** Every row, by port id, in table order. */
    public Map<String, List<Row>> rows() {
        return rows;
    }

    public @Nullable Row find(String id, CompoundTag properties) {
        for (Row row : rows.getOrDefault(id, List.of())) if (row.matches(properties)) return row;
        return null;
    }

    /** The Continuum block a port id stands for, ignoring its state; for stats and refunds. */
    public @Nullable String targetOf(String id) {
        for (Row row : rows.getOrDefault(id, List.of()))
            if ((row.action() == Action.MAP || row.action() == Action.CORE) && Continuum.hasBlock(row.target())) return row.target();
        return null;
    }

    /** A saved palette entry converted; no row, or a Continuum block that is not here, parks it. */
    public Result convert(CompoundTag entry) {
        CompoundTag properties = entry.getCompound("Properties");
        Row row = find(entry.getString("Name"), properties);
        if (row == null) return new Result(Action.PARK, AIR, null);
        switch (row.action()) {
            case MAP, CORE -> {
                if (!Continuum.hasBlock(row.target())) return new Result(Action.PARK, AIR, null);
                return new Result(action(row), Continuum.entry(row.target(), state(row, properties)), null);
            }
            case REFUND -> {
                int count = Integer.parseInt(row.state().getOrDefault("count", "1"));
                return new Result(Action.REFUND, AIR, Continuum.hasItem(row.target()) ? row.target() : null, count);
            }
            case PARK -> {
                boolean filler = !row.target().isEmpty() && Continuum.hasBlock(row.target());
                return new Result(Action.PARK, filler ? Continuum.entry(row.target(), state(row, properties)) : AIR, null);
            }
            default -> {
                return new Result(row.action(), AIR, null);
            }
        }
    }

    private static CompoundTag state(Row row, CompoundTag from) {
        Map<String, List<String>> valid = Continuum.properties(row.target());
        CompoundTag out = new CompoundTag();
        for (Map.Entry<String, String> e : row.state().entrySet()) {
            String value = e.getValue().startsWith("$") ? from.getString(e.getValue().substring(1)) : e.getValue();
            List<String> values = valid.get(e.getKey());
            if (values != null && values.contains(value)) out.putString(e.getKey(), value);
        }
        return out;
    }
}
