package com.hbm.portimport.toolkit;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

/**
 * Items: {@code port_id  match  continuum_id  components  note  count}. The rows of one port id are tried in order; the
 * first whose {@code match} holds wins ({@code *} or empty matches any, else {@code path=value,...} against
 * {@link PortStack#data}). {@code components} is a JSON object in the 26.1 component spelling, such as
 * {@code {"hbm:fluid":"hbm:oil"}}; Golem Core writes it as each node keeps item data. An empty Continuum id or
 * {@code park} keeps the stack in the leftovers. {@code count} is {@code n/d} (or {@code n}): every {@code d} port items
 * become {@code n} Continuum items, and the port items left over are parked.
 */
public final class ItemTable {
    public record Row(String portId, Map<String, String> match, String target, JsonObject components, int gives, int takes) {
        public Row(String portId, Map<String, String> match, String target, JsonObject components) {
            this(portId, match, target, components, 1, 1);
        }

        boolean matches(PortStack stack) {
            for (Map.Entry<String, String> e : match.entrySet()) {
                Tag value = stack.data(e.getKey());
                if (value == null || !e.getValue().equals(value.getAsString())) return false;
            }
            return true;
        }

        public boolean parks() {
            return target.isEmpty() || target.equals(IdTable.PARK);
        }
    }

    private final Map<String, List<Row>> rows = new LinkedHashMap<>();

    public static ItemTable load(String resource) {
        return load(Tsv.class, resource);
    }

    public static ItemTable load(Class<?> anchor, String resource) {
        ItemTable table = new ItemTable();
        for (String[] r : Tsv.read(anchor, resource, 6)) {
            int[] ratio = ratio(r[5]);
            table.add(new Row(r[0], BlockTable.pairs(r[1]), r[2], r[3].isEmpty() ? new JsonObject() : JsonParser.parseString(r[3]).getAsJsonObject(), ratio[0], ratio[1]));
        }
        return table;
    }

    /** {@code n/d} or {@code n} as {@code {n, d}}; empty is one for one. */
    static int[] ratio(String text) {
        if (text.isEmpty()) return new int[] {1, 1};
        int slash = text.indexOf('/');
        if (slash < 0) return new int[] {Integer.parseInt(text), 1};
        return new int[] {Integer.parseInt(text.substring(0, slash)), Integer.parseInt(text.substring(slash + 1))};
    }

    public ItemTable add(Row row) {
        rows.computeIfAbsent(row.portId(), k -> new ArrayList<>()).add(row);
        return this;
    }

    /** Every row, by port id, in table order. */
    public Map<String, List<Row>> rows() {
        return rows;
    }

    public @Nullable Row find(PortStack stack) {
        for (Row row : rows.getOrDefault(stack.id(), List.of())) if (row.matches(stack)) return row;
        return null;
    }

    /** The Continuum item a port id stands for whatever its data, for stats; null when it has none. */
    public @Nullable String targetOf(String id) {
        for (Row row : rows.getOrDefault(id, List.of())) if (row.match().isEmpty() && !row.parks()) return row.target();
        return null;
    }
}
