package com.hbm.portimport.toolkit;

import java.util.LinkedHashMap;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * One-to-one renames: {@code port_id  continuum_id  note}. An empty Continuum id, or {@code park}, keeps the thing in the
 * leftovers; {@code derived} (block entities of cells only) drops data Continuum rebuilds. A row {@code *} is the
 * fallback for ids no other row names.
 */
public final class IdTable {
    public static final String PARK = "park";
    /** A block entity holding only what Continuum rebuilds, such as a multiblock cell's link to its core. */
    public static final String DERIVED = "derived";
    private final Map<String, String> rows = new LinkedHashMap<>();

    public static IdTable load(String resource) {
        return load(Tsv.class, resource);
    }

    public static IdTable load(Class<?> anchor, String resource) {
        IdTable table = new IdTable();
        for (String[] row : Tsv.read(anchor, resource, 3)) table.rows.put(row[0], row[1].isEmpty() ? PARK : row[1]);
        return table;
    }

    public IdTable put(String from, String to) {
        rows.put(from, to);
        return this;
    }

    /** Continuum's id, {@link #PARK}, or null when the table has no row and no fallback. */
    public @Nullable String get(String id) {
        String to = rows.get(id);
        return to != null ? to : rows.get("*");
    }

    public Map<String, String> rows() {
        return rows;
    }
}
