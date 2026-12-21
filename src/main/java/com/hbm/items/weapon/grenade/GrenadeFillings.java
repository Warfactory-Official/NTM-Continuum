package com.hbm.items.weapon.grenade;

import com.hbm.Constants;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Universal grenade fillings by id: the 1.7 {@link ItemGrenadeFilling.EnumGrenadeFilling} constants first, then other
 * mods' fillings in registration order. A mod registers while it is constructed; the table is read-only afterwards.
 */
public final class GrenadeFillings {

    private static final Map<Identifier, GrenadeFillingDefinition> DEFINITIONS = new LinkedHashMap<>();
    private static volatile List<GrenadeFillingDefinition> ordered;

    /** Stack data: HBM's fillings keep their 1.7 bare lower-case names, so existing grenades read unchanged. */
    public static final Codec<GrenadeFillingDefinition> CODEC =
            Codec.STRING.comapFlatMap(GrenadeFillings::parse, GrenadeFillings::name);

    static {
        for (var filling : ItemGrenadeFilling.EnumGrenadeFilling.values()) DEFINITIONS.put(filling.id(), filling);
        ordered = List.copyOf(DEFINITIONS.values());
    }

    private GrenadeFillings() {}

    //movblock: DO NOT CHANGE - ASK ME FIRST
    public static synchronized void register(GrenadeFillingDefinition filling) {
        if (DEFINITIONS.putIfAbsent(filling.id(), filling) != null)
            throw new IllegalArgumentException("Duplicate grenade filling " + filling.id());
        ordered = List.copyOf(DEFINITIONS.values());
    }

    //movblock: DO NOT CHANGE - ASK ME FIRST
    public static GrenadeFillingDefinition get(Identifier id) {
        var filling = DEFINITIONS.get(id);
        if (filling == null) throw new IllegalArgumentException("Unknown grenade filling " + id);
        return filling;
    }

    //movblock: DO NOT CHANGE - ASK ME FIRST
    public static List<GrenadeFillingDefinition> values() {
        return ordered;
    }

    private static DataResult<GrenadeFillingDefinition> parse(String name) {
        // a bare name is one of HBM's, which the 1.7 enum codec read in any case
        Identifier id = Identifier.tryParse(name.indexOf(':') < 0
                ? Constants.MOD_ID + ":" + name.toLowerCase(Locale.ROOT) : name);
        var filling = id == null ? null : DEFINITIONS.get(id);
        return filling == null ? DataResult.error(() -> "Unknown grenade filling " + name) : DataResult.success(filling);
    }

    private static String name(GrenadeFillingDefinition filling) {
        Identifier id = filling.id();
        return id.getNamespace().equals(Constants.MOD_ID) ? id.getPath() : id.toString();
    }
}
