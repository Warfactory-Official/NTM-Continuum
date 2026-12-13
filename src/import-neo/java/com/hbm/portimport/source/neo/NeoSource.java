package com.hbm.portimport.source.neo;

import com.hbm.portimport.Env;
import com.hbm.portimport.engine.ImportState;
import com.hbm.portimport.steps.SavedDataStep;
import com.hbm.portimport.toolkit.PortDetection;
import com.hbm.portimport.toolkit.TableChunks;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.portimport.toolkit.TableSource;
import com.hbm.portimport.toolkit.Tables;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/**
 * Hbm's Nuclear Tech: Neo Edition ({@code hbmsntm}, 1.21.1 NeoForge, releases 128A, 188A and 198A). Its FluidType
 * numbers changed with every release, so each chunk is read with the release that last saved it ({@link NeoVersions}).
 */
public final class NeoSource extends TableSource {
    public static final NeoSource SOURCE = new NeoSource();
    static final String RADIATION = "radiation";
    static final String SATELLITES = "satellites";
    static final String ENTITIES = "entities";

    public NeoSource() {
        super("neo", "Hbm's Nuclear Tech: Neo Edition", "Neo", "hbmsntm", List.of("hbmsntm"), "/hbm_portimport/neo");
    }

    /**
     * Also by the port's ids in its chunks: NeoForge writes level.dat's mod list anew on every save and the port keeps
     * no folder or saved data of its own name, so after one start without the importer only the chunks still tell.
     */
    @Override
    public Detection detect(Path world, Env env) throws IOException {
        Detection found = super.detect(world, env);
        if (found.found() || env.loaded(modId())) return found;
        return PortDetection.inChunks(world, "hbmsntm:") ? Detection.of("unknown", "hbmsntm ids in its chunks") : Detection.NONE;
    }

    @Override
    protected void configure(Tables tables) {
        NeoBlockEntities.register(tables);
        tables.stackHook = NeoStacks::components;
    }

    @Override
    public TableCtx context(Path world, @Nullable MinecraftServer server) throws IOException {
        return new NeoCtx(this, world, liveOrder(), tables(), server);
    }

    @Override
    public void prepare(ImportState state, TableCtx ctx) throws IOException {
        super.prepare(state, ctx);
        ((NeoCtx) ctx).versions = NeoVersions.load(ctx, state.sourceVersion());
    }

    @Override
    protected TableChunks<TableCtx> chunks() {
        return new NeoChunks();
    }

    @Override
    protected Map<String, SavedDataStep.Handler<TableCtx>> savedData() {
        return Map.of("satellites", NeoSatellites::convert);
    }

    @Override
    protected void player(TableCtx ctx, CompoundTag player, String where) {
        NeoEntities.living((NeoCtx) ctx, player, where);
        super.player(ctx, player, where);
        ((NeoCtx) ctx).walkNested(player, where);
    }

    @Override
    protected List<String> liveKinds() {
        return List.of(RADIATION, SATELLITES, ENTITIES);
    }

    @Override
    protected void live(TableCtx ctx, ServerLevel level, String kind, CompoundTag record) {
        switch (kind) {
            case RADIATION -> NeoChunks.applyRadiation(ctx, level, record);
            case SATELLITES -> NeoSatellites.apply(ctx, level, record);
            case ENTITIES -> NeoEntities.check(ctx, level, record);
            default -> throw new IllegalStateException(kind);
        }
    }
}
