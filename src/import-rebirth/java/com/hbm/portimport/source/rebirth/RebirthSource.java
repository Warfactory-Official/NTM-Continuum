package com.hbm.portimport.source.rebirth;

import com.hbm.inventory.material.Mats;
import com.hbm.inventory.material.NTMMaterial;
import com.hbm.portimport.steps.SavedDataStep;
import com.hbm.portimport.toolkit.IdTable;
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
 * HBM-NTM: Rebirth ({@code hbm_ntm_rebirth}, a 1.20.1 Forge port of 1.7). Its blocks, items and entities mostly keep
 * 1.7's ids and its block entities 1.7's keys, so the tables carry the ids and {@link Machines} the block entities;
 * fluids in tanks are 1.7's numbers. Radiation, pollution, satellites and the like go through Continuum's own saved data
 * in the live phase.
 */
public final class RebirthSource extends TableSource {
    public static final String MOD = "hbm_ntm_rebirth";
    public static final String FOLDER = "/hbm_portimport/rebirth";
    static final IdTable EFFECTS = IdTable.load(FOLDER + "/effects.tsv");
    /** Rebirth's material numbers (1.7's) by Continuum material name. */
    static final IdTable MATERIALS = IdTable.load(FOLDER + "/materials.tsv");

    public RebirthSource() {
        super("rebirth", "HBM-NTM: Rebirth", "Rebirth", MOD, List.of(MOD), FOLDER);
    }

    /** The Continuum material a Rebirth material number names; null when it has none. */
    static @Nullable NTMMaterial material(int id) {
        String name = MATERIALS.get(Integer.toString(id));
        return name == null || name.equals(IdTable.PARK) ? null : Mats.byName(name);
    }

    @Override
    protected void configure(Tables tables) {
        tables.blockEntities.rows().forEach((port, continuum) -> {
            if (!port.equals("*") && !continuum.equals(IdTable.PARK) && !continuum.equals(IdTable.DERIVED)) tables.mappers.put(port, Machines::map);
        });
        tables.stackHook = Stacks::components;
    }

    @Override
    public TableCtx context(Path world, @Nullable MinecraftServer server) throws IOException {
        return new RebirthCtx(this, world, liveOrder(), tables(), server);
    }

    @Override
    protected List<String> dataPrefixes() {
        return List.of("hbm_chunk_radiation", "hbm_crater_radiation", "hbmpollution");
    }

    @Override
    protected Map<String, SavedDataStep.Handler<TableCtx>> savedData() {
        return WorldData.handlers();
    }

    @Override
    protected TableChunks<TableCtx> chunks() {
        return new RebirthChunks();
    }

    @Override
    protected List<String> liveKinds() {
        return WorldData.KINDS;
    }

    @Override
    protected void live(TableCtx ctx, ServerLevel level, String kind, CompoundTag record) {
        WorldData.live(ctx, level, kind, record);
    }

    @Override
    protected void player(TableCtx ctx, CompoundTag player, String where) {
        Living.convert(ctx, player, where, true);
        super.player(ctx, player, where);
    }
}
