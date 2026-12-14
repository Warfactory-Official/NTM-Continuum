package com.hbm.items.weapon.grenade;

import com.hbm.Constants;
import com.hbm.api.registry.NamedRegistry;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.Identifier;

import java.util.Locale;

/** Universal grenade fillings: the 1.7 constants first, then other mods', registered while they are constructed. */
public final class GrenadeFillings {

    public static final NamedRegistry<GrenadeFillingDefinition> REGISTRY =
            new NamedRegistry<>("grenade filling", GrenadeFillings::name);

    /** Stack data: HBM's fillings keep their 1.7 bare names, read in any case like the 1.7 enum codec. */
    public static final Codec<GrenadeFillingDefinition> CODEC = Codec.STRING.comapFlatMap(name -> {
        var filling = REGISTRY.get(name.indexOf(':') < 0 ? name.toLowerCase(Locale.ROOT) : name);
        return filling == null ? DataResult.error(() -> "Unknown grenade filling " + name) : DataResult.success(filling);
    }, REGISTRY::name);

    static {
        for (var filling : ItemGrenadeFilling.EnumGrenadeFilling.values()) REGISTRY.register(filling);
    }

    private GrenadeFillings() {}

    private static String name(GrenadeFillingDefinition filling) {
        Identifier id = filling.id();
        return id.getNamespace().equals(Constants.MOD_ID) ? id.getPath() : id.toString();
    }
}
