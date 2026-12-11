package com.hbm.portimport.source.reinhardt;

import com.hbm.portimport.toolkit.IdTable;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** The port's tables the engine has no slot for: its mob effects, recipe names, and the keys each Continuum entity saves. */
final class ReinhardtTables {
    static final String FOLDER = "/hbm_portimport/reinhardt/";
    private static IdTable effects;
    private static IdTable recipes;
    private static Map<String, Set<String>> entityKeys;

    private ReinhardtTables() {}

    static synchronized IdTable effects() {
        if (effects == null) effects = IdTable.load(FOLDER + "effects.tsv");
        return effects;
    }

    /** A port recipe id to 1.7's recipe name, which Continuum's machines select recipes by. */
    static synchronized IdTable recipes() {
        if (recipes == null) recipes = IdTable.load(FOLDER + "recipes.tsv");
        return recipes;
    }

    /** By Continuum or NTM: Space entity id, the top-level keys a fresh entity of it saves; absent for one that needs a world to exist. */
    static synchronized Map<String, Set<String>> entityKeys() {
        if (entityKeys == null) {
            entityKeys = new HashMap<>();
            IdTable.load(FOLDER + "entity_keys.tsv").rows().forEach((id, keys) -> entityKeys.put(id, Set.of(keys.split(","))));
        }
        return entityKeys;
    }
}
