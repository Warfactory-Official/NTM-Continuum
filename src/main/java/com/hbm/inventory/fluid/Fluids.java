package com.hbm.inventory.fluid;

import com.hbm.Constants;
import com.mojang.serialization.Codec;
import dev.golem.core.fluid.TokenFluids;
import dev.golem.core.registry.RegistryObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.world.level.material.Fluid;

/**
 * Minimal fluid registry holding only the cell fluids used by The Prototype and Custom Nuke.
 */
public final class Fluids {

    private Fluids() {}

    private static final Map<String, FluidType> BY_REGISTRY = new HashMap<>();
    private static final Map<String, FluidType> BY_NAME = new HashMap<>();
    private static final List<FluidType> ALL = new ArrayList<>();
    private static final Map<FluidType, Supplier<Fluid>> VANILLA = new IdentityHashMap<>();
    private static boolean initialized = false;

    public static FluidType NONE;
    public static FluidType DEUTERIUM;
    public static FluidType TRITIUM;
    public static FluidType UF6;
    public static FluidType PUF6;
    public static FluidType SAS3;
    public static FluidType AMAT;
    public static FluidType ASCHRAB;

    public static final Codec<FluidType> EXACT_CODEC = Codec.STRING.xmap(
            Fluids::byRegistryName, FluidType::getRegistryName);

    public static synchronized void init() {
        if (initialized) return;
        initialized = true;
        NONE = reg("NONE", 0x888888, 0);
        DEUTERIUM = reg("DEUTERIUM", 0x0000FF, 8);
        TRITIUM = reg("TRITIUM", 0x000099, 9);
        UF6 = reg("UF6", 0xD1CEBE, 30);
        PUF6 = reg("PUF6", 0x4C4C4C, 31);
        SAS3 = reg("SAS3", 0x4FFFFC, 32);
        AMAT = reg("AMAT", 0x010101, 34);
        ASCHRAB = reg("ASCHRAB", 0xB50000, 35);
    }

    private static FluidType reg(String name, int color, int id) {
        FluidType ft = new FluidType(name, color, id);
        BY_REGISTRY.put(ft.getRegistryName(), ft);
        BY_NAME.put(name, ft);
        BY_NAME.put(name.toLowerCase(Locale.US), ft);
        ALL.add(ft);
        return ft;
    }

    public static List<FluidType> getAll() {
        init();
        return Collections.unmodifiableList(ALL);
    }

    public static FluidType byRegistryName(String name) {
        init();
        if (name == null) return NONE;
        FluidType found = BY_REGISTRY.get(name.toLowerCase(Locale.US));
        return found != null ? found : BY_NAME.getOrDefault(name, NONE);
    }

    public static FluidType fromName(String name) {
        init();
        return name == null ? NONE : BY_NAME.getOrDefault(name, NONE);
    }

    public static synchronized void declareVanilla() {
        init();
        List<FluidType> own = new ArrayList<>();
        for (FluidType fluid : ALL) {
            if (fluid != NONE) own.add(fluid);
        }
        List<TokenFluids.Spec> specs = new ArrayList<>();
        for (FluidType fluid : own) {
            specs.add(new TokenFluids.Spec(fluid.getKey(), fluid.getTranslationKey(), fluid.getFallbackName(),
                    Constants.MOD_ID + ":gui/fluids/" + fluid.getKey(), 0xFFFFFFFF, 293, 1000, 1000, false));
        }
        Map<String, RegistryObject<Fluid>> handles = TokenFluids.register(Constants.MOD_ID, specs);
        for (FluidType fluid : own) VANILLA.put(fluid, handles.get(fluid.getKey()));
    }

    public static Fluid toVanilla(FluidType fluid) {
        if (fluid == null || fluid == NONE) return net.minecraft.world.level.material.Fluids.EMPTY;
        Supplier<Fluid> handle = VANILLA.get(fluid);
        return handle == null ? net.minecraft.world.level.material.Fluids.EMPTY : handle.get();
    }
}
