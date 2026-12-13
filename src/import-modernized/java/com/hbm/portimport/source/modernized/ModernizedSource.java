package com.hbm.portimport.source.modernized;

import com.hbm.portimport.steps.SavedDataStep;
import com.hbm.portimport.target.Continuum;
import com.hbm.portimport.toolkit.BlockTable;
import com.hbm.portimport.toolkit.IdTable;
import com.hbm.portimport.toolkit.TableChunks;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.portimport.toolkit.TableSource;
import com.hbm.portimport.toolkit.Tables;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/**
 * HBM's Nuclear Tech Modernized ({@code hbm_m}, 1.20.1 Forge, 0.2.0 and 0.2.1): blocks, items and entities through the
 * generated tables, machines through {@link Machines}, item data through {@link ModernizedStacks}, chunk and living
 * radiation, satellites. Multiblock cores take the facing their own cells show.
 */
public final class ModernizedSource extends TableSource {
    public static final String ID = "modernized";
    static final String RADIATION = "radiation";
    static final String SATELLITES = "satellites";
    static final String LOOT = "loot";
    static final IdTable EFFECTS = IdTable.load("/hbm_portimport/modernized/effects.tsv");
    static final IdTable LOOT_TABLES = IdTable.load("/hbm_portimport/modernized/loot_tables.tsv");

    public ModernizedSource() {
        super(ID, "HBM's Nuclear Tech Modernized", "Modernized", "hbm_m", List.of("hbm_m"), "/hbm_portimport/modernized");
    }

    @Override
    protected void configure(Tables tables) {
        tables.stackHook = ModernizedStacks.INSTANCE;
        // a Continuum multiblock core needs its cells placed, whatever the row says
        for (Map.Entry<String, List<BlockTable.Row>> e : tables.blocks.rows().entrySet()) {
            List<BlockTable.Row> rows = e.getValue();
            for (int i = 0; i < rows.size(); i++) {
                BlockTable.Row row = rows.get(i);
                if (row.action() == BlockTable.Action.MAP && Continuum.hasBlock(row.target()) && Continuum.isMultiblockCore(row.target()))
                    rows.set(i, new BlockTable.Row(row.portId(), row.match(), BlockTable.Action.CORE, row.target(), row.state()));
            }
        }
    }

    @Override
    protected List<String> dataPrefixes() {
        return List.of("hbm_modernized_");
    }

    @Override
    protected Map<String, SavedDataStep.Handler<TableCtx>> savedData() {
        return Map.of("hbm_modernized_satellites", ModernizedLive::satellites,
                // Continuum rebuilds its power graph from the cables it loads
                "hbm_modernized_energy_networks", (ctx, dim, folder, content) -> ctx.report.count("energy network files left to Continuum's graph"));
    }

    @Override
    protected TableChunks<TableCtx> chunks() {
        return new ModernizedChunks();
    }

    /** One port block entity as Continuum's block entity of the converted block {@code state} ({@code {Name, Properties}}); null parks it. */
    public static @Nullable CompoundTag blockEntity(TableCtx ctx, CompoundTag portBe, CompoundTag state, String where) {
        String type = Continuum.blockEntityType(state.getString("Name"), state.getCompound("Properties"));
        if (type == null) return null;
        BlockPos pos = new BlockPos(portBe.getInt("x"), portBe.getInt("y"), portBe.getInt("z"));
        return Machines.get(portBe.getString("id")).map((ModernizedCtx) ctx, portBe, type, Continuum.state(state), pos, where);
    }

    @Override
    public TableCtx context(Path world, @Nullable MinecraftServer server) throws IOException {
        return new ModernizedCtx(this, world, liveOrder(), tables(), server);
    }

    @Override
    protected List<String> liveKinds() {
        return List.of(RADIATION, SATELLITES, LOOT);
    }

    @Override
    protected void live(TableCtx ctx, ServerLevel level, String kind, CompoundTag record) {
        ModernizedLive.apply(ctx, level, kind, record);
    }

    @Override
    protected void player(TableCtx ctx, CompoundTag player, String where) {
        Living.player(ctx, player, where);
        super.player(ctx, player, where);
    }
}
