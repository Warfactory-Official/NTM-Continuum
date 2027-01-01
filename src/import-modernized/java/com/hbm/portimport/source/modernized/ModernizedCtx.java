package com.hbm.portimport.source.modernized;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.portimport.Source;
import com.hbm.portimport.engine.RegionIo;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.portimport.toolkit.Tables;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/** The import's context: the cells each port controller placed, by dimension, and the cores of the chunk in hand. */
public final class ModernizedCtx extends TableCtx {
    private final Map<String, Map<Long, List<Long>>> cells = new ConcurrentHashMap<>();
    private final ThreadLocal<List<long[]>> chunkCores = ThreadLocal.withInitial(ArrayList::new);

    public ModernizedCtx(Source<?> source, Path world, List<String> kinds, Tables tables, @Nullable MinecraftServer server) throws IOException {
        super(source, world, kinds, tables, server);
    }

    @Override
    protected boolean carryComponent(CompoundTag components, String key) {
        return !ModernizedStacks.hasModuleAttributes(components, key);
    }

    /**
     * A cell's block entity holds only its controller's position, its role and the side masks the controller's structure
     * gives it: Continuum rebuilds every cell from the core with its own, so cell data is counted, not parked.
     */
    @Override
    public void park(String kind, String where, String id, @Nullable Tag nbt) {
        Long controller = nbt instanceof CompoundTag be ? controller(be) : null;
        if (kind.equals("block_entity") && controller != null
                && controller != BlockPos.asLong(((CompoundTag) nbt).getInt("x"), ((CompoundTag) nbt).getInt("y"), ((CompoundTag) nbt).getInt("z"))) {
            report.count("multiblock cell data rebuilt from cores");
            return;
        }
        super.park(kind, where, id, nbt);
    }

    @Override
    public void core(String dim, long pos, String block) {
        super.core(dim, pos, block);
        chunkCores.get().add(new long[]{pos});
    }

    /** The cores recorded since the last call, on this thread. */
    List<long[]> takeCores() {
        List<long[]> out = new ArrayList<>(chunkCores.get());
        chunkCores.get().clear();
        return out;
    }

    /**
     * Every port controller's cells in a dimension, read once before its chunks change: machine parts name their
     * controller as {@code ControllerPos}, door cells as {@code controllerPos}.
     */
    Map<Long, List<Long>> cells(String dim, Path folder) {
        return cells.computeIfAbsent(dim, d -> {
            Map<Long, List<Long>> out = new HashMap<>();
            try {
                Path region = folder.resolve("region");
                if (!Files.isDirectory(region)) return out;
                for (Path file : RegionIo.regionFiles(region)) {
                    RegionIo.readOnly(file, (pos, chunk) -> {
                        for (Tag t : chunk.getList("block_entities", Tag.TAG_COMPOUND)) {
                            CompoundTag be = (CompoundTag) t;
                            Long controller = controller(be);
                            if (controller == null) continue;
                            out.computeIfAbsent(controller, k -> new ArrayList<>()).add(BlockPos.asLong(be.getInt("x"), be.getInt("y"), be.getInt("z")));
                        }
                        return true;
                    });
                }
            } catch (IOException e) {
                // without the scan every core keeps the facing its table row gives
                report.line("cell scan of " + dim + " failed (" + e + "); multiblock cores keep their saved facing");
            }
            return out;
        });
    }

    private static @Nullable Long controller(CompoundTag be) {
        String id = be.getString("id");
        if (id.equals("hbm_m:universal_machine_part_be") && be.contains("ControllerPos", Tag.TAG_COMPOUND)) {
            CompoundTag c = be.getCompound("ControllerPos");
            return BlockPos.asLong(c.getInt("X"), c.getInt("Y"), c.getInt("Z"));
        }
        if (id.equals("hbm_m:door") && be.contains("controllerPos", Tag.TAG_LONG)) return be.getLong("controllerPos");
        return null;
    }

    /**
     * Continuum's fluid for a port fluid id; the port saves {@code hbm_m:<name>}, vanilla ids, and in 0.2.0 tanks a bare
     * {@code <name>}. Empty, {@code none} and an unknown id are {@link Fluids#NONE}, the last also null.
     */
    @Nullable FluidType fluid(String id) {
        if (id.isEmpty() || id.equals("minecraft:empty") || id.equals("none") || id.equals("hbm_m:none")) return Fluids.NONE;
        String full = id.contains(":") ? id : "hbm_m:" + id;
        if (full.equals("minecraft:water") || full.equals("minecraft:lava")) return Fluids.byRegistryName(full);
        String to = tables.fluids.byName(full.endsWith("_flowing") ? full.substring(0, full.length() - "_flowing".length()) : full);
        return to == null || to.isEmpty() ? null : Fluids.byRegistryName(to);
    }
}
