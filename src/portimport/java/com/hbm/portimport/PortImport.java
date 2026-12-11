package com.hbm.portimport;

import com.hbm.Constants;
import com.hbm.portimport.engine.Ctx;
import com.hbm.portimport.engine.ImportState;
import com.hbm.portimport.engine.Pipeline;
import com.hbm.portimport.engine.Step;
import com.hbm.portimport.steps.LiveStep;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.Nullable;

/**
 * Converts worlds of the {@link Source}s found on this node, called by the loader root's listeners. A world with a
 * finished state file is left alone; any other is asked of each source, which converts it when it holds its data.
 * Files convert when the server is about to start, before any level loads; the live phase runs in tick slices.
 */
public final class PortImport {
    /** The live phase's share of each server tick: keeps the dedicated server's watchdog fed while it runs. */
    private static final long LIVE_BUDGET_NANOS = 25_000_000L;
    private static final String UNKNOWN = "unknown";
    /** Mod versions the loader reported changed, by world folder, then mod id. */
    private static final Map<Path, Map<String, String>> MISMATCHES = new ConcurrentHashMap<>();
    private static final Deque<Run<?>> RUNS = new ArrayDeque<>();
    private static final List<String> ANNOUNCEMENTS = new CopyOnWriteArrayList<>();
    private static @Nullable List<Source<?>> sources;

    private PortImport() {}

    /** Every source on this node, lowest order first. */
    public static synchronized List<Source<?>> sources() {
        if (sources == null) {
            List<Source<?>> found = new ArrayList<>();
            for (Source<?> source : ServiceLoader.load(Source.class, Source.class.getClassLoader())) found.add(source);
            found.sort(Comparator.comparingInt((Source<?> s) -> s.order()).thenComparing(Source::id));
            sources = List.copyOf(found);
        }
        return sources;
    }

    public static @Nullable Source<?> source(String id) {
        for (Source<?> source : sources()) if (source.id().equals(id)) return source;
        return null;
    }

    /** The loader saw {@code modId} at {@code oldVersion} in the world at {@code world}, another version now. */
    public static void mismatch(Path world, String modId, String oldVersion) {
        MISMATCHES.computeIfAbsent(world.toAbsolutePath().normalize(), w -> new ConcurrentHashMap<>()).put(modId, oldVersion);
    }

    public static Path world(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
    }

    /** Runs the files phase of every source that applies, in order; their live phases follow tick by tick. */
    public static void start(MinecraftServer server) {
        Path world = world(server);
        Map<String, String> previous = MISMATCHES.remove(world);
        Env env = Env.running(previous == null ? Map.of() : previous);
        if ("off".equals(System.getProperty("hbm.portimport"))) {
            for (Source<?> source : sources()) remember(source, world, env);
            return;
        }
        for (Source<?> source : sources()) {
            Run<?> run = start(source, world, server, env);
            if (run != null) RUNS.add(run);
        }
    }

    /** The files phase of one source; the run that finishes it, or null when the world is not this source's to convert. */
    public static <C extends Ctx> @Nullable Run<C> start(Source<C> source, Path world, @Nullable MinecraftServer server, Env env) {
        if ("off".equals(System.getProperty("hbm." + source.id() + "import"))) {
            remember(source, world, env);
            return null;
        }
        String modId = source.modId();
        // the port is installed: the world is still the port's
        if (modId != null && env.loaded(modId)) return null;
        Names names = source.names();
        String label = source.shortName() + " import";
        try {
            ImportState state = ImportState.exists(world, names) ? ImportState.read(world, names) : null;
            if (state == null) {
                // asked on every start without a state file: the world may have been opened once without the importer
                Source.Detection found = prefer(source.detect(world, env), seen(world, names));
                if (!found.found()) return null;
                String refusal = source.refuse(world, found, env);
                if (refusal != null) throw new IllegalStateException(refusal);
                Constants.LOG.info("{}: converting {} ({})", label, world, found.why());
                state = ImportState.create(world, names, found.version(), found.dataVersion(), env.importerVersion());
                source.started(state, world, env);
                state.save();
            } else if ("declined".equals(state.status())) {
                return null;
            } else {
                boolean reopen = hasNewSteps(source, state);
                String missing = reopen || !state.finished() ? source.refuseResume(state, env) : null;
                if (missing != null) throw new IllegalStateException(missing);
                String warning = source.warning(world, state, env, reopen);
                if (warning != null) {
                    Constants.LOG.warn("{}: {}", label, warning);
                    ANNOUNCEMENTS.add(warning);
                }
                if (reopen) {
                    Constants.LOG.info("{}: running the steps added since this world was imported", label);
                    state.status("running");
                    state.save();
                } else if (state.finished()) {
                    return null;
                }
            }
            C ctx = source.context(world, server);
            source.prepare(state, ctx);
            Pipeline<C> pipeline = new Pipeline<>(source.steps(), env.modLoaded());
            pipeline.run(Step.Phase.FILES, state, ctx, server);
            return new Run<>(world, state, ctx, pipeline, source.live());
        } catch (IOException e) {
            throw new UncheckedIOException(label + " failed; the world was not loaded. The backup is next to it.", e);
        }
    }

    /**
     * A start that skips the import still notes a world the source would convert: saving it rewrites level.dat's mod
     * list, the port's own trace, and the next start could no longer tell. A later skipped start refreshes the note.
     */
    private static void remember(Source<?> source, Path world, Env env) {
        Names names = source.names();
        if (source.modId() != null && env.loaded(source.modId()) || ImportState.exists(world, names)) return;
        try {
            Source.Detection fresh = source.detect(world, env);
            if (!fresh.found()) return;
            Source.Detection found = prefer(fresh, seen(world, names));
            Files.writeString(world.resolve(names.seen()), String.join("\n", found.version(), String.valueOf(found.dataVersion()), fresh.why()));
        } catch (IOException | RuntimeException e) {
            Constants.LOG.warn("{} import: could not note {} as its world", source.shortName(), world, e);
        }
    }

    /**
     * What the world holds now wins; the note fills in only what a fresh detection cannot read any more (a version
     * level.dat no longer names, a data version), or stands in when nothing is found.
     */
    private static Source.Detection prefer(Source.Detection fresh, Source.@Nullable Detection noted) {
        if (noted == null) return fresh;
        if (!fresh.found()) return noted;
        String version = UNKNOWN.equals(fresh.version()) && !UNKNOWN.equals(noted.version()) ? noted.version() : fresh.version();
        int dataVersion = fresh.dataVersion() > 0 ? fresh.dataVersion() : Math.max(fresh.dataVersion(), noted.dataVersion());
        return new Source.Detection(true, version, dataVersion, fresh.why());
    }

    /** The detection a skipped start noted, or null. */
    private static Source.@Nullable Detection seen(Path world, Names names) throws IOException {
        Path file = world.resolve(names.seen());
        if (!Files.isRegularFile(file)) return null;
        List<String> lines = Files.readAllLines(file);
        if (lines.size() < 3) return null;
        return new Source.Detection(true, lines.get(0), Integer.parseInt(lines.get(1).trim()), lines.get(2) + ", noted when an earlier start skipped the import");
    }

    /** A world imported by an earlier importer, with steps this one added since. */
    public static boolean hasNewSteps(Source<?> source, ImportState state) {
        return "done".equals(state.status()) && source.steps().stream().anyMatch(s -> !state.knows(s.id()) && !state.ranEarlier(s.id()));
    }

    /**
     * One tick's share of the live phases, one source after another. Never in one go: both server events come after
     * the dedicated server's watchdog starts, and a long phase there would halt the server on every start.
     */
    public static void tick(MinecraftServer server) {
        Run<?> current = RUNS.peek();
        if (current == null) return;
        try {
            if (!current.advance(server, System.nanoTime() + LIVE_BUDGET_NANOS)) return;
            RUNS.poll();
            String summary = current.ctx.report.summary();
            // steps a later importer added that found nothing to do in this world
            if (!summary.isEmpty())
                ANNOUNCEMENTS.add("This world was converted from " + current.ctx.source.displayName() + ": " + summary
                        + ". Details in " + current.ctx.names.report() + ".");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static boolean running(Source<?> source) {
        for (Run<?> run : RUNS) if (run.ctx.source.id().equals(source.id())) return true;
        return false;
    }

    public static void stopped() {
        RUNS.clear();
        for (Source<?> source : sources()) source.live().reset();
        ANNOUNCEMENTS.clear();
    }

    public static List<String> takeAnnouncements() {
        List<String> out = List.copyOf(ANNOUNCEMENTS);
        ANNOUNCEMENTS.removeAll(out);
        return out;
    }

    public static final class Run<C extends Ctx> {
        final Path world;
        final ImportState state;
        final C ctx;
        final Pipeline<C> pipeline;
        private final LiveStep<C> live;
        private boolean prepared;

        public Run(Path world, ImportState state, C ctx, Pipeline<C> pipeline, LiveStep<C> live) {
            this.world = world;
            this.state = state;
            this.ctx = ctx;
            this.pipeline = pipeline;
            this.live = live;
        }

        /**
         * One tick's share of the live phase; true once the import is finished. The other live steps run first, in
         * the first tick: a source's settings step may decide what the rebuild places.
         */
        public boolean advance(MinecraftServer server, long deadline) throws IOException {
            if (!prepared) {
                pipeline.run(Step.Phase.LIVE, state, ctx, server, step -> step != live);
                prepared = true;
            }
            if (!live.slice(ctx, server, deadline)) return false;
            pipeline.run(Step.Phase.LIVE, state, ctx, server);
            pipeline.finish(state, ctx, world);
            ctx.source.finished(state);
            live.reset();
            return true;
        }
    }
}
