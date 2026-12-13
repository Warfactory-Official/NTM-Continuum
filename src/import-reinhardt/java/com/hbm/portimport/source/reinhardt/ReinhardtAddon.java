package com.hbm.portimport.source.reinhardt;

import com.hbm.portimport.engine.Step;
import com.hbm.portimport.steps.SavedDataStep;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.portimport.toolkit.Tables;
import java.util.List;
import java.util.Map;

/**
 * A mod that takes over part of the port's content, such as NTM: Space for its bodies, stations and celestial ores.
 * Listed in its own {@code META-INF/services/com.hbm.portimport.source.reinhardt.ReinhardtAddon} and used only while
 * {@link #modId()} is loaded.
 */
public interface ReinhardtAddon {
    String modId();

    /** A classpath folder whose tables are added after the port's own. */
    String tablesFolder();

    /** Block-entity mappers and the like for the addon's rows. */
    default void configure(Tables tables) {}

    /** Inserts the addon's steps into the import's step list. */
    default void steps(List<Step<? super TableCtx>> steps) {}

    /** Converters for the port's saved-data files the addon owns, by file name without {@code .dat}. */
    default Map<String, SavedDataStep.Handler<TableCtx>> savedData() {
        return Map.of();
    }

    /** Whether the addon converts this port dimension ({@code reinhardtshbm:<body>}). */
    default boolean ownsDimension(String dim) {
        return false;
    }
}
