package com.hbm.deimport;

import com.hbm.Constants;
import com.hbm.deimport.engine.DeCtx;
import com.hbm.deimport.gate.Signature;
import com.hbm.deimport.steps.Steps;
import com.hbm.deimport.target.ContinuumTarget;
import com.hbm.delegacy.DeAddons;
import com.hbm.delegacy.legacy.LegacyStacks;
import com.hbm.portimport.Env;
import com.hbm.portimport.Names;
import com.hbm.portimport.Source;
import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.engine.ImportState;
import com.hbm.portimport.engine.Journal;
import com.hbm.portimport.engine.Parking;
import com.hbm.portimport.engine.Report;
import com.hbm.portimport.engine.Step;
import com.hbm.portimport.steps.LiveStep;
import dev.golem.core.platform.Platform;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/**
 * NTM: Decentralized Edition as a source. DE's mod id is Continuum's own, so a DE world is found by DE's own files
 * ({@link Signature}), never by its mod list. Its files are named {@code hbm_de_*}.
 */
public final class DeImport implements Source<DeCtx> {
    public static final DeImport SOURCE = new DeImport();
    public static final Names NAMES = Names.of("de");
    /** State keys: DE addons the import began with, those it left in DE's shape, and those of them converting until done. */
    private static final String ADDONS = "addons", DEFERRED = "deferred_addons", CONVERTING = "converting_addons";
    /** State key: this import converts the chunks DE saved without its stamp (see {@link DeCtx#unstampedChunks}). */
    private static final String UNSTAMPED = "unstamped_chunks";

    @Override
    public String id() {
        return "de";
    }

    @Override
    public String displayName() {
        return "NTM: Decentralized Edition";
    }

    @Override
    public String shortName() {
        return "DE";
    }

    @Override
    public Names names() {
        return NAMES;
    }

    @Override
    public int order() {
        return 0;
    }

    @Override
    public @Nullable String modId() {
        return null;
    }

    /** Checked on every start without a state file, not only on a version change: Continuum may have opened it once. */
    @Override
    public Detection detect(Path world, Env env) throws IOException {
        String previous = env.previousVersion(Constants.MOD_ID);
        Signature.Result signature = Signature.check(world, previous);
        if (!signature.de()) return Detection.NONE;
        return new Detection(true, previous == null ? "unknown" : previous, signature.dataVersion(), signature.why());
    }

    @Override
    public @Nullable String refuse(Path world, Detection found, Env env) {
        if (found.dataVersion() > Signature.NEWEST_DATA_VERSION)
            return "This world was saved by a newer NTM: Decentralized Edition (data version " + found.dataVersion()
                    + ") than this importer converts (" + Signature.NEWEST_DATA_VERSION
                    + "). Nothing was changed. Update NTM - Continuum or go back to DE.";
        return unconvertedAddon(world);
    }

    @Override
    public void started(ImportState state, Path world, Env env) {
        List<String> addons = Signature.addons(world, DeAddons.KNOWN.keySet());
        state.put(ADDONS, String.join(",", addons.stream().filter(DeAddons::has).toList()));
        state.put(DEFERRED, String.join(",", addons.stream().filter(id -> !DeAddons.has(id)).toList()));
        state.put(UNSTAMPED, "true");
    }

    @Override
    public @Nullable String refuseResume(ImportState state, Env env) {
        return missingAddon(state);
    }

    @Override
    public @Nullable String warning(Path world, ImportState state, Env env, boolean reopened) {
        String warning = outdatedAddon(world, state);
        if (warning == null && !reopened) warning = reopenedByDe(state, env.previousVersion(Constants.MOD_ID));
        return warning;
    }

    @Override
    public DeCtx context(Path world, @Nullable MinecraftServer server) throws IOException {
        return new DeCtx(world, new ContinuumTarget(server), new Parking(world, NAMES), new Report(), new Journal(world, NAMES));
    }

    @Override
    public void prepare(ImportState state, DeCtx ctx) throws IOException {
        ctx.unstampedChunks = state.get(UNSTAMPED) != null;
        deferred(state, ctx);
    }

    @Override
    public List<Step<? super DeCtx>> steps() {
        return Steps.all();
    }

    @Override
    public LiveStep<DeCtx> live() {
        return Steps.LIVE;
    }

    @Override
    public void finished(ImportState state) throws IOException {
        if (state.finished() && state.get(CONVERTING) != null) {
            state.put(CONVERTING, "");
            state.save();
        }
    }

    @Override
    public String status(Path world) {
        CompoundTag legacy = AtomicNbt.read(world.resolve(LegacyStacks.LEFTOVERS));
        int later = legacy == null ? 0 : legacy.getList("records", Tag.TAG_COMPOUND).size();
        return ", parked from stacks loaded later: " + later;
    }

    /** Why the world waits for a Continuum addon (a DE addon's blocks would load as air), or null. */
    public static @Nullable String unconvertedAddon(Path world) {
        List<String> without = List.of(System.getProperty("hbm.deimport.without", "").split(","));
        for (String id : Signature.addons(world, DeAddons.KNOWN.keySet())) {
            if (DeAddons.has(id) || without.contains(id)) continue;
            DeAddons.Known known = DeAddons.KNOWN.get(id);
            if (Platform.isModLoaded(known.modId()))
                return "This NTM: Decentralized Edition world was saved with its " + id + " addon, and the installed " + known.name()
                        + " cannot convert it. Update " + known.name() + ". Nothing was changed.";
            return "This NTM: Decentralized Edition world was saved with its " + id + " addon. Install " + known.name()
                    + " for NTM - Continuum so its blocks, items and dimensions convert too. Nothing was changed. To convert "
                    + "without it, start with -Dhbm.deimport.without=" + id + ": its dimensions then stay as DE saved them until "
                    + known.name() + " is installed, and its blocks and items anywhere else are lost.";
        }
        return null;
    }

    /** Why an import converting with a DE addon cannot go on without it, -Dhbm.deimport.without or not; else null. */
    public static @Nullable String missingAddon(ImportState state) {
        List<String> ids = Stream.of(state.get(ADDONS), state.get(CONVERTING)).filter(Objects::nonNull).flatMap(s -> Stream.of(s.split(","))).toList();
        for (String id : ids) {
            DeAddons.Known known = DeAddons.KNOWN.get(id);
            if (known == null || DeAddons.has(id)) continue;
            String how = Platform.isModLoaded(known.modId()) ? ", and the installed " + known.name() + " cannot convert it. Update "
                    + known.name() : ". Install " + known.name() + " again";
            return "This world's import from NTM: Decentralized Edition is converting with " + known.name() + " and has not finished"
                    + how + " to finish the import. Nothing more was changed. To convert without it, put back the backup next to "
                    + "the world and start with -Dhbm.deimport.without=" + id + ".";
        }
        return null;
    }

    /**
     * A warning while a DE addon's data waits in an imported world (left for later, or imported before the importer
     * knew the addon) and its Continuum addon is installed in a version that cannot convert it; else null.
     */
    public static @Nullable String outdatedAddon(Path world, ImportState state) {
        String deferred = state.get(DEFERRED);
        List<String> waiting = state.get(ADDONS) == null ? Signature.addons(world, DeAddons.KNOWN.keySet())
                : deferred == null || deferred.isEmpty() ? List.of() : List.of(deferred.split(","));
        for (String id : waiting) {
            DeAddons.Known known = DeAddons.KNOWN.get(id);
            if (known == null || DeAddons.has(id) || !Platform.isModLoaded(known.modId())) continue;
            return "This world still holds NTM: Decentralized Edition's " + id + " data, which the installed " + known.name()
                    + " cannot convert. Update " + known.name() + " before building on its dimensions: when it converts them, "
                    + "the converted ones replace those it generated, which are then kept in hbm_de_kept.";
        }
        return null;
    }

    /**
     * The DE addons this import left in DE's shape that still have no converter; one installed since converts now. An
     * earlier importer recorded no addons, so every converter the world's data now meets counts as converting.
     */
    public static void deferred(ImportState state, DeCtx ctx) throws IOException {
        if (state.get(ADDONS) == null && state.get(CONVERTING) == null) {
            List<String> found = Signature.addons(ctx.world, DeAddons.KNOWN.keySet()).stream().filter(DeAddons::has).toList();
            if (!found.isEmpty()) {
                state.put(CONVERTING, String.join(",", found));
                state.save();
            }
        }
        String recorded = state.get(DEFERRED);
        if (recorded == null || recorded.isEmpty()) return;
        List<String> still = Stream.of(recorded.split(",")).filter(id -> !DeAddons.has(id)).toList();
        ctx.deferredAddons.addAll(still);
        if (still.size() == recorded.split(",").length) return;
        String now = String.join(",", Stream.of(recorded.split(",")).filter(id -> !still.contains(id)).toList());
        String converting = state.get(CONVERTING);
        state.put(CONVERTING, converting == null || converting.isEmpty() ? now : converting + "," + now);
        state.put(DEFERRED, String.join(",", still));
        state.save();
    }

    /** The warning for an imported world that DE opened again since, whose new saves are not converted; else null. */
    public static @Nullable String reopenedByDe(ImportState state, @Nullable String previous) {
        if (!"done".equals(state.status()) || !Signature.deVersion(previous)) return null;
        return "NTM: Decentralized Edition " + previous + " opened this world after it was converted. What DE saved since then "
                + "is not converted; the backup made by the import is next to the world.";
    }
}
