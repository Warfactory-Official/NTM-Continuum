package com.hbm.portimport.source.reinhardt;

import com.hbm.portimport.Env;
import com.hbm.portimport.engine.Dimensions;
import com.hbm.portimport.engine.ImportState;
import com.hbm.portimport.engine.Step;
import com.hbm.portimport.steps.SavedDataStep;
import com.hbm.portimport.toolkit.TableChunks;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.portimport.toolkit.TableSource;
import com.hbm.portimport.toolkit.Tables;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

/**
 * Reinhardt's HBM NeoforgePort ({@code reinhardtshbm}, 1.21.1 NeoForge) worlds. Its ids are converted by the generated
 * tables, its machines by {@link Machines}, its item data by {@link ReinhardtStacks}, its living data by
 * {@link Living} and its saved data by {@link SavedData}. The celestial bodies, stations and space machines belong to
 * NTM: Space, which joins through a {@link ReinhardtAddon}; without it a world holding them is refused.
 */
public final class ReinhardtSource extends TableSource {
    public static final String NAMESPACE = "reinhardtshbm";
    /** {@code -Dhbm.portimport.without=<addon mod id>} converts a world without that addon; its content is parked. */
    static final String WITHOUT = "hbm.portimport.without";
    private static final String SPACE_MOD = "ntmspace";
    private static final String DEFERRED = "deferred_addons";
    private @Nullable List<ReinhardtAddon> addons;

    public ReinhardtSource() {
        super("reinhardt", "Reinhardt's HBM NeoforgePort", "Reinhardt", NAMESPACE, List.of(NAMESPACE), "/hbm_portimport/reinhardt");
    }

    /** The addons on this game, found once. */
    public synchronized List<ReinhardtAddon> addons() {
        if (addons == null) {
            List<ReinhardtAddon> found = new ArrayList<>();
            ServiceLoader.load(ReinhardtAddon.class, ReinhardtAddon.class.getClassLoader()).forEach(found::add);
            addons = List.copyOf(found);
        }
        return addons;
    }

    boolean hasAddon(String modId) {
        return addons().stream().anyMatch(a -> a.modId().equals(modId));
    }

    @Override
    protected void configure(Tables tables) {
        for (ReinhardtAddon addon : addons()) tables.merge(addon.tablesFolder(), addon.getClass());
        Machines.register(tables);
        for (ReinhardtAddon addon : addons()) addon.configure(tables);
    }

    @Override
    protected List<String> dataPrefixes() {
        return List.of(NAMESPACE + "_");
    }

    @Override
    protected Map<String, SavedDataStep.Handler<TableCtx>> savedData() {
        Map<String, SavedDataStep.Handler<TableCtx>> out = new HashMap<>(SavedData.handlers());
        for (ReinhardtAddon addon : addons()) out.putAll(addon.savedData());
        return out;
    }

    @Override
    protected List<Step<? super TableCtx>> buildSteps() {
        List<Step<? super TableCtx>> steps = super.buildSteps();
        for (ReinhardtAddon addon : addons()) addon.steps(steps);
        return steps;
    }

    @Override
    protected TableChunks<TableCtx> chunks() {
        return new TableChunks<>() {
            @Override
            public Map<String, Path> dimensions(TableCtx ctx) throws IOException {
                Map<String, Path> dims = Dimensions.all(ctx.world);
                dims.keySet().removeIf(dim -> !convertsDimension(ctx, dim));
                return dims;
            }

            @Override
            public @Nullable CompoundTag convert(TableCtx ctx, String dim, CompoundTag chunk) {
                boolean cranes = CraneSides.apply(chunk);
                CompoundTag out = super.convert(ctx, dim, chunk);
                return out != null ? out : cranes ? chunk : null;
            }
        };
    }

    /** A body no addon converts stays in the port's shape, terrain and saved data, for a later import with the addon. */
    @Override
    protected boolean convertsDimension(TableCtx ctx, String dim) {
        return !dim.startsWith(NAMESPACE + ":") || addons().stream().anyMatch(a -> a.ownsDimension(dim));
    }

    /** Live work an earlier run recorded under a body's port name goes to the addon's level of that body. */
    @Override
    protected @Nullable ServerLevel liveLevel(MinecraftServer server, String dim) {
        ServerLevel level = super.liveLevel(server, dim);
        String renamed = tables().dimensions.rows().get(dim);
        return level != null || renamed == null ? level : super.liveLevel(server, renamed);
    }

    @Override
    public @Nullable String refuse(Path world, Detection found, Env env) {
        String space = SpaceContent.find(world);
        if (space == null || hasAddon(SPACE_MOD) || without(SPACE_MOD)) return null;
        return "This world holds Reinhardt's HBM NeoforgePort space content (" + space + "), which converts to NTM: Space."
                + " Install NTM: Space, or start with -D" + WITHOUT + "=" + SPACE_MOD + " to convert the rest and keep that"
                + " content in the leftovers.";
    }

    /**
     * The addons this import began with, so it never goes on without one of them, and those it left out on purpose, whose
     * content a later start with the addon converts.
     */
    @Override
    public void started(ImportState state, Path world, Env env) {
        state.put("addons", String.join(",", addons().stream().map(ReinhardtAddon::modId).toList()));
        if (without(SPACE_MOD) && !hasAddon(SPACE_MOD)) state.put(DEFERRED, SPACE_MOD);
    }

    @Override
    public void prepare(ImportState state, TableCtx ctx) throws IOException {
        super.prepare(state, ctx);
        String deferred = state.get(DEFERRED);
        if (deferred != null && !deferred.isEmpty()) ((ReinhardtCtx) ctx).deferred = Set.of(deferred.split(","));
    }

    @Override
    public @Nullable String refuseResume(ImportState state, Env env) {
        String began = state.get("addons");
        if (began != null && List.of(began.split(",")).contains(SPACE_MOD) && !hasAddon(SPACE_MOD))
            return "This world's Reinhardt import began with NTM: Space; install it again to finish the import.";
        return null;
    }

    static boolean without(String modId) {
        String value = System.getProperty(WITHOUT, "");
        return List.of(value.split(",")).contains(modId);
    }

    @Override
    public TableCtx context(Path world, @Nullable MinecraftServer server) throws IOException {
        return new ReinhardtCtx(this, world, liveOrder(), tables(), server);
    }

    @Override
    protected List<String> liveKinds() {
        List<String> kinds = new ArrayList<>(List.of(Families.LIDS, Missiles.KIND));
        kinds.addAll(SavedData.kinds());
        return kinds;
    }

    @Override
    protected void live(TableCtx ctx, ServerLevel level, String kind, CompoundTag record) {
        if (kind.equals(Families.LIDS)) lid(ctx, level, record);
        else if (kind.equals(Missiles.KIND)) Missiles.live((ReinhardtCtx) ctx, level, record);
        else SavedData.live(ctx, level, kind, record);
    }

    /** An RBMK column's lid, which the port keeps in its block entity and Continuum in the block's state. */
    private static void lid(TableCtx ctx, ServerLevel level, CompoundTag record) {
        BlockPos pos = BlockPos.of(record.getLong("pos"));
        BlockState state = level.getBlockState(pos);
        for (Property<?> property : state.getProperties()) {
            if (!property.getName().equals("lid")) continue;
            BlockState lidded = with(state, property, record.getString("lid"));
            if (lidded != null) {
                level.setBlock(pos, lidded, Block.UPDATE_CLIENTS);
                ctx.report.count("RBMK lids set");
            }
            return;
        }
        ctx.park("rbmk_lid", record.getString("dim") + " " + pos.toShortString(), record.getString("lid"), record);
    }

    private static <T extends Comparable<T>> @Nullable BlockState with(BlockState state, Property<T> property, String value) {
        return property.getValue(value).map(v -> state.setValue(property, v)).orElse(null);
    }

    @Override
    protected void player(TableCtx ctx, CompoundTag player, String where) {
        Living.convert((ReinhardtCtx) ctx, player, where, true);
        ((ReinhardtCtx) ctx).dimensions(player);
        DeferredPlayers.setAside((ReinhardtCtx) ctx, player, where);
        recipeBook(ctx, player.getCompound("recipeBook"), where);
        super.player(ctx, player, where);
    }

    /** The port's recipe ids in the recipe book: Continuum's recipes are its own, under other ids. */
    private static void recipeBook(TableCtx ctx, CompoundTag book, String where) {
        for (String key : List.of("recipes", "toBeDisplayed")) {
            ListTag ids = book.getList(key, Tag.TAG_STRING);
            ListTag parked = new ListTag();
            for (int i = ids.size() - 1; i >= 0; i--) {
                if (!ctx.tables.isSource(ids.getString(i))) continue;
                parked.add(ids.remove(i));
            }
            if (!parked.isEmpty()) ctx.park("recipe_book", where + " " + key, NAMESPACE, parked);
        }
    }
}
