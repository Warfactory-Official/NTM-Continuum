package com.hbm.gametest.portimport.reinhardt;

import com.hbm.api.energymk2.IEnergyHandlerMK2;
import com.hbm.api.fluidmk2.IFluidUserMK2;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import com.hbm.portimport.target.Continuum;
import com.hbm.saveddata.satellites.SatelliteType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The running game's registries as the table generator reads them ({@code port-tools/port_import}): one line per id, tab
 * separated, with a block's properties, multiblock core flag and block-entity type, and each block entity's slot count,
 * energy buffer and tank fluids.
 */
public final class RegistryDump {
    private RegistryDump() {}

    public static void write(MinecraftServer server, Path file) throws IOException {
        List<String> lines = new ArrayList<>();
        for (Map.Entry<ResourceKey<Block>, Block> e : BuiltInRegistries.BLOCK.entrySet()) {
            ResourceLocation id = e.getKey().location();
            String block = id.toString();
            StringBuilder props = new StringBuilder();
            Continuum.properties(block).forEach((name, values) -> props.append(props.isEmpty() ? "" : ",").append(name).append('=').append(String.join("|", values)));
            String be = Continuum.blockEntityType(block, NbtUtils.writeBlockState(e.getValue().defaultBlockState()).getCompound("Properties"));
            lines.add("block\t" + block + "\t" + props + "\t" + (Continuum.isMultiblockCore(block) ? 1 : 0) + "\t" + (be == null ? "" : be)
                    + "\t" + machine(e.getValue().defaultBlockState()));
        }
        ids(lines, "item", BuiltInRegistries.ITEM);
        ids(lines, "entity", BuiltInRegistries.ENTITY_TYPE);
        ids(lines, "block_entity", BuiltInRegistries.BLOCK_ENTITY_TYPE);
        ids(lines, "effect", BuiltInRegistries.MOB_EFFECT);
        ids(lines, "component", BuiltInRegistries.DATA_COMPONENT_TYPE);
        ids(lines, "biome", server.registryAccess().registryOrThrow(Registries.BIOME));
        for (FluidType type : Fluids.getAll()) lines.add("fluid\t" + type.getRegistryName());
        server.getAdvancements().getAllAdvancements().forEach(a -> lines.add("advancement\t" + a.id()));
        server.levelKeys().forEach(k -> lines.add("dimension\t" + k.location()));
        for (SatelliteType type : SatelliteType.values()) lines.add("satellite\t" + type.name());
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            String keys = entityKeys(type, server.overworld());
            if (keys != null) lines.add("entity_keys\t" + BuiltInRegistries.ENTITY_TYPE.getKey(type) + "\t" + keys);
        }
        Files.createDirectories(file.getParent());
        Files.write(file, lines);
    }

    /** Slot count, energy buffer and tank fluids of the block's block entity; empty without one. */
    private static String machine(BlockState state) {
        if (!(state.getBlock() instanceof EntityBlock entity)) return "";
        BlockEntity be;
        try {
            be = entity.newBlockEntity(BlockPos.ZERO, state);
        } catch (RuntimeException e) {
            // a block entity that needs a level to exist: reported, not dumped
            return "error";
        }
        if (be == null) return "";
        List<String> tanks = new ArrayList<>();
        if (be instanceof IFluidUserMK2 user) for (FluidTankNTM tank : user.getAllTanks()) tanks.add(tank.getTankType().getRegistryName() + "/" + tank.getMaxFill());
        return (be instanceof Container c ? c.getContainerSize() : -1) + "\t" + (be instanceof IEnergyHandlerMK2 e ? e.getMaxPower() : -1) + "\t" + String.join(",", tanks);
    }

    /** The top-level keys a fresh entity of this type saves, or null when it cannot be made outside the world. */
    private static String entityKeys(EntityType<?> type, ServerLevel level) {
        try {
            Entity entity = type.create(level);
            if (entity == null) return null;
            List<String> keys = new ArrayList<>(entity.saveWithoutId(new CompoundTag()).getAllKeys());
            keys.sort(null);
            entity.discard();
            return String.join(",", keys);
        } catch (RuntimeException e) {
            // an entity that needs more than a level to exist
            return null;
        }
    }

    private static <T> void ids(List<String> lines, String kind, Registry<T> registry) {
        for (ResourceLocation id : registry.keySet()) lines.add(kind + "\t" + id);
    }
}
