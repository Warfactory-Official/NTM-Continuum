package com.hbm.portimport;

import java.nio.file.Path;
import java.util.Locale;

/**
 * Every file and key one source's import writes, all derived from its id and prefix so two sources never share one.
 * For DE (id {@code de}, prefix {@code hbm_de}) these are {@code hbm_de_*} and {@code .deimport}.
 */
public record Names(String id, String prefix) {
    public static Names of(String id) {
        return new Names(id, "hbm_" + id);
    }

    public String stateFile() {
        return prefix + "_import.json";
    }

    public String journal() {
        return prefix + "_import.journal";
    }

    public String report() {
        return prefix + "_import_report.txt";
    }

    public String leftovers() {
        return "data/" + prefix + "_leftovers.dat";
    }

    public String shards() {
        return "data/" + prefix + "_pending";
    }

    /** The single pending file an earlier importer wrote before shards existed. */
    public String pending() {
        return "data/" + prefix + "_pending.dat";
    }

    /** In the world: a detection a start that skipped the import noted, for the next start. */
    public String seen() {
        return prefix + "_seen.txt";
    }

    /** In the world: the folder name of the finished backup. */
    public String backupRecord() {
        return prefix + "_backup.txt";
    }

    public Path backupFolder(Path world, String stamp) {
        return world.resolveSibling(world.getFileName() + "_" + id.toUpperCase(Locale.ROOT) + "_backup_" + stamp);
    }

    /** Scratch folders and temporary file suffixes. */
    public String scratch() {
        return "." + id + "import";
    }

    /** On a converted store that has no stamp of its own (a player file, an entity chunk). */
    public String converted() {
        return prefix + "_converted";
    }

    /** On a block entity live work filled, in the loader's persistent data: the record that did it. */
    public String liveMark() {
        return prefix + "_live";
    }
}
