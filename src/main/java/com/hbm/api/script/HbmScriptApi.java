package com.hbm.api.script;

import com.hbm.capability.HbmLivingProps;
import com.hbm.handler.HazmatRegistry;
import com.hbm.handler.radiation.ChunkRadiationManager;
import com.hbm.hazard.HazardEntry;
import com.hbm.hazard.HazardRegistry;
import com.hbm.hazard.HazardSystem;
import com.hbm.hazard.modifier.IHazardModifier;
import com.hbm.hazard.type.IHazardType;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.util.ContaminationUtil;
import dev.golem.core.Ids;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.DoubleSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * The {@code HBM} script global (KubeJS): facade over HBM's radiation, contamination, chunk radiation,
 * item hazards, and bomb fluid registries.
 */
public final class HbmScriptApi {

    public static final HbmScriptApi INSTANCE = new HbmScriptApi();

    private HbmScriptApi() {}

    // Entities (HbmLivingProps)

    public double getRadiation(LivingEntity entity) {
        return HbmLivingProps.getRadiation(entity);
    }

    public void setRadiation(LivingEntity entity, double rad) {
        if (server(entity)) HbmLivingProps.setRadiation(entity, rad);
    }

    public void addRadiation(LivingEntity entity, double rad) {
        if (server(entity)) HbmLivingProps.incrementRadiation(entity, rad);
    }

    public double getNeutron(LivingEntity entity) {
        return HbmLivingProps.getNeutron(entity);
    }

    public void setNeutron(LivingEntity entity, double rad) {
        if (server(entity)) HbmLivingProps.setNeutron(entity, rad);
    }

    public double getDigamma(LivingEntity entity) {
        return HbmLivingProps.getDigamma(entity);
    }

    public void setDigamma(LivingEntity entity, double digamma) {
        if (server(entity)) HbmLivingProps.setDigamma(entity, digamma);
    }

    public void addDigamma(LivingEntity entity, double digamma) {
        if (server(entity)) HbmLivingProps.incrementDigamma(entity, digamma);
    }

    public int getAsbestos(LivingEntity entity) {
        return HbmLivingProps.getAsbestos(entity);
    }

    public void setAsbestos(LivingEntity entity, int asbestos) {
        if (server(entity)) HbmLivingProps.setAsbestos(entity, asbestos);
    }

    public void addAsbestos(LivingEntity entity, int asbestos) {
        if (server(entity)) HbmLivingProps.incrementAsbestos(entity, asbestos);
    }

    public int getMaxAsbestos() {
        return HbmLivingProps.maxAsbestos;
    }

    public int getBlackLung(LivingEntity entity) {
        return HbmLivingProps.getBlackLung(entity);
    }

    public void setBlackLung(LivingEntity entity, int blackLung) {
        if (server(entity)) HbmLivingProps.setBlackLung(entity, blackLung);
    }

    public void addBlackLung(LivingEntity entity, int blackLung) {
        if (server(entity)) HbmLivingProps.incrementBlackLung(entity, blackLung);
    }

    public int getMaxBlackLung() {
        return HbmLivingProps.maxBlacklung;
    }

    public boolean contaminate(LivingEntity entity, String hazardType, String contaminationType, double amount) {
        if (!server(entity)) return false;
        ContaminationUtil.HazardType hazard = enumOrNull(ContaminationUtil.HazardType.class, hazardType);
        ContaminationUtil.ContaminationType cont = enumOrNull(ContaminationUtil.ContaminationType.class, contaminationType);
        if (hazard == null || cont == null) return false;
        return ContaminationUtil.contaminate(entity, hazard, cont, amount);
    }

    public boolean isRadImmune(Entity entity) {
        return ContaminationUtil.isRadImmune(entity);
    }

    public double getRadiationResistance(LivingEntity entity) {
        return HazmatRegistry.getResistance(entity);
    }

    public double getRadiationMultiplier(LivingEntity entity) {
        return ContaminationUtil.calculateRadiationMod(entity);
    }

    public double getRadiationResistance(ItemStack stack) {
        return HazmatRegistry.getResistance(stack);
    }

    // Chunk radiation (RadiationSystemNT; server levels only, 0 / no-op on a client)

    public double getChunkRadiation(Level level, BlockPos pos) {
        return onServerThread(level, () -> ChunkRadiationManager.proxy.getRadiation(level, pos));
    }

    public double getChunkRadiation(Level level, double x, double y, double z) {
        return getChunkRadiation(level, BlockPos.containing(x, y, z));
    }

    public void setChunkRadiation(Level level, BlockPos pos, double rad) {
        onServerThread(level, () -> ChunkRadiationManager.proxy.setRadiation(level, pos, rad));
    }

    public void setChunkRadiation(Level level, double x, double y, double z, double rad) {
        setChunkRadiation(level, BlockPos.containing(x, y, z), rad);
    }

    public void addChunkRadiation(Level level, BlockPos pos, double rad) {
        onServerThread(level, () -> ChunkRadiationManager.proxy.incrementRad(level, pos, rad));
    }

    public void addChunkRadiation(Level level, double x, double y, double z, double rad) {
        addChunkRadiation(level, BlockPos.containing(x, y, z), rad);
    }

    public void addChunkRadiationCapped(Level level, BlockPos pos, double rad, double max) {
        onServerThread(level, () -> ChunkRadiationManager.proxy.incrementRad(level, pos, rad, max));
    }

    public void removeChunkRadiation(Level level, BlockPos pos, double rad) {
        onServerThread(level, () -> ChunkRadiationManager.proxy.decrementRad(level, pos, rad));
    }

    public void removeChunkRadiation(Level level, double x, double y, double z, double rad) {
        removeChunkRadiation(level, BlockPos.containing(x, y, z), rad);
    }

    // Bomb Fluids

    public List<String> fluids() {
        List<String> ids = new ArrayList<>();
        for (FluidType fluid : Fluids.getAll()) if (fluid != Fluids.NONE) ids.add(fluid.getRegistryName());
        return Collections.unmodifiableList(ids);
    }

    public boolean hasFluid(String id) {
        return lookupFluid(id) != null;
    }

    public @Nullable Map<String, Object> fluid(String id) {
        FluidType fluid = lookupFluid(id);
        if (fluid == null) return null;
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("id", fluid.getRegistryName());
        info.put("name", fluid.getName());
        info.put("displayName", fluid.getLocalizedName().getString());
        info.put("color", fluid.getColor());
        info.put("temperature", fluid.getTemperature());
        return Collections.unmodifiableMap(info);
    }

    public int fluidTemperature(String id) {
        FluidType fluid = lookupFluid(id);
        return fluid == null ? 0 : fluid.getTemperature();
    }

    public int fluidColor(String id) {
        FluidType fluid = lookupFluid(id);
        return fluid == null ? 0 : fluid.getColor();
    }

    // Item hazards (HazardSystem)

    public List<Map<String, Object>> itemHazards(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return List.of();
        List<Map<String, Object>> hazards = new ArrayList<>();
        for (HazardEntry entry : HazardSystem.getHazardsFromStack(stack)) {
            Map<String, Object> hazard = new LinkedHashMap<>();
            hazard.put("type", hazardId(entry.type));
            hazard.put("level", IHazardModifier.evalAllModifiers(stack, null, entry.baseLevel, entry.mods));
            hazards.add(Collections.unmodifiableMap(hazard));
        }
        return Collections.unmodifiableList(hazards);
    }

    public double itemHazardLevel(ItemStack stack, String type) {
        if (stack == null || stack.isEmpty() || type == null) return 0D;
        IHazardType hazard;
        try {
            hazard = HazardRegistry.getType(Ids.parse(type.indexOf(':') < 0 ? "hbm:" + type : type));
        } catch (RuntimeException invalid) {
            return 0D;
        }
        return hazard == null ? 0D : HazardSystem.getHazardLevelFromStack(stack, hazard);
    }

    public double itemRadiation(ItemStack stack) {
        return stack == null || stack.isEmpty() ? 0D : HazardSystem.getRawRadsFromStack(stack);
    }

    public List<String> hazardTypes() {
        List<String> ids = new ArrayList<>();
        for (var id : HazardRegistry.types().keySet()) ids.add(id.toString());
        return Collections.unmodifiableList(ids);
    }

    private static boolean server(Entity entity) {
        return entity != null && !entity.level().isClientSide();
    }

    private static <E extends Enum<E>> @Nullable E enumOrNull(Class<E> type, @Nullable String name) {
        if (name == null) return null;
        try {
            return Enum.valueOf(type, name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static @Nullable FluidType lookupFluid(@Nullable String id) {
        if (id == null || id.isBlank()) return null;
        String full = id.indexOf(':') < 0 ? "hbm:" + id.toLowerCase(Locale.ROOT) : id.toLowerCase(Locale.ROOT);
        for (FluidType fluid : Fluids.getAll()) {
            if (fluid.getRegistryName().equals(full)) {
                return fluid == Fluids.NONE ? null : fluid;
            }
        }
        return null;
    }

    private static String hazardId(IHazardType type) {
        var id = HazardRegistry.getTypeId(type);
        return id == null ? type.getClass().getSimpleName() : id.toString();
    }

    private static void onServerThread(Level level, Runnable work) {
        if (level instanceof ServerLevel server && !server.getServer().isSameThread()) {
            server.getServer().execute(work);
        } else {
            work.run();
        }
    }

    private static double onServerThread(Level level, DoubleSupplier read) {
        if (level instanceof ServerLevel server && !server.getServer().isSameThread()) {
            return server.getServer().submit(read::getAsDouble).join();
        }
        return read.getAsDouble();
    }
}
