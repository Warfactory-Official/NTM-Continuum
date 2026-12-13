package com.hbm.portimport.toolkit;

import java.util.HashMap;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * Fluids: {@code version  port_id  port_name  continuum_fluid}. A port that saves fluids by number renumbered them per
 * release, so a numeric row belongs to one {@code version} ({@code *} for all); a port that saves names needs only
 * {@code port_name}. {@code continuum_fluid} is Continuum's registry name, such as {@code hbm:oil} or
 * {@code minecraft:water}.
 */
public final class FluidTable {
    private final Map<String, String> byName = new HashMap<>();
    private final Map<String, Map<Integer, String>> byId = new HashMap<>();

    public static FluidTable load(String resource) {
        return load(Tsv.class, resource);
    }

    public static FluidTable load(Class<?> anchor, String resource) {
        FluidTable table = new FluidTable();
        for (String[] r : Tsv.read(anchor, resource, 4)) {
            String version = r[0].isEmpty() ? "*" : r[0];
            if (!r[2].isEmpty()) table.byName.put(r[2], r[3]);
            if (!r[1].isEmpty()) table.byId.computeIfAbsent(version, v -> new HashMap<>()).put(Integer.parseInt(r[1]), r[3]);
        }
        return table;
    }

    /** Adds the other table's rows for names and numbers this one lacks. */
    public void merge(FluidTable other) {
        other.byName.forEach(byName::putIfAbsent);
        other.byId.forEach((version, ids) -> ids.forEach(byId.computeIfAbsent(version, v -> new HashMap<>())::putIfAbsent));
    }

    public @Nullable String byName(String name) {
        return byName.get(name);
    }

    /** The fluid a port of {@code version} saved as {@code id}; rows for every version answer when the version has none. */
    public @Nullable String byId(String version, int id) {
        String own = byId.getOrDefault(version, Map.of()).get(id);
        return own != null ? own : byId.getOrDefault("*", Map.of()).get(id);
    }
}
