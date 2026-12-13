package com.hbm.portimport;

import com.hbm.portimport.engine.Ctx;
import com.hbm.portimport.engine.ImportState;
import com.hbm.portimport.engine.Step;
import com.hbm.portimport.steps.LiveStep;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/**
 * One mod whose worlds convert to Continuum. Listed in {@code META-INF/services/com.hbm.portimport.Source} of its source
 * root and found with {@link java.util.ServiceLoader}, so it needs no loader event; keep it stateless. Each source has
 * its own state file ({@link Names}), so several may convert one world, in {@link #order()}.
 */
public interface Source<C extends Ctx> {
    /** Short and stable: it names every file of this source's import. */
    String id();

    String displayName();

    /** For log lines and the report heading, such as {@code DE}. */
    String shortName();

    default Names names() {
        return Names.of(id());
    }

    default int order() {
        return 100;
    }

    /** While this mod is loaded the world is left alone. Null for a source whose mod id Continuum itself uses. */
    @Nullable String modId();

    /** Read-only: does the world hold this source's data? Asked only while no state file exists. */
    Detection detect(Path world, Env env) throws IOException;

    /** Before a fresh import writes anything: why the world must not load, or null. */
    default @Nullable String refuse(Path world, Detection found, Env env) {
        return null;
    }

    default void started(ImportState state, Path world, Env env) {}

    /** Before an unfinished or reopened import goes on: why the world must not load, or null. */
    default @Nullable String refuseResume(ImportState state, Env env) {
        return null;
    }

    /** For an existing import: a warning for the first operator to join, or null. */
    default @Nullable String warning(Path world, ImportState state, Env env, boolean reopened) {
        return null;
    }

    /** A fresh context for one start. {@code server} has no levels yet. */
    C context(Path world, @Nullable MinecraftServer server) throws IOException;

    default void prepare(ImportState state, C ctx) throws IOException {}

    /** Every step in run order, {@link #live()} included. A done step never runs again. */
    List<Step<? super C>> steps();

    /** Also in {@link #steps()}; the importer drives it tick by tick. */
    LiveStep<C> live();

    default void finished(ImportState state) throws IOException {}

    /** One-to-one renames applied as registry aliases, so the port's ids load where no step reaches. */
    default List<Alias> aliases() {
        return List.of();
    }

    default String status(Path world) {
        return "";
    }

    /** {@code registry}: the registry's path, such as {@code item} or {@code block}. */
    record Alias(String registry, String from, String to) {}

    /** What {@link #detect} found. {@code version} is the port's mod version, {@code "unknown"} when not recorded. */
    record Detection(boolean found, String version, int dataVersion, String why) {
        public static final Detection NONE = new Detection(false, "", -1, "nothing");

        public static Detection of(String version, String why) {
            return new Detection(true, version, 0, why);
        }
    }
}
