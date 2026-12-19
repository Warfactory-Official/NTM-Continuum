package com.hbm.api.data;

import com.hbm.Constants;
import com.hbm.tileentity.bomb.TileEntityNukeCustom.EnumBombType;
import com.hbm.tileentity.bomb.TileEntityNukeCustom.EnumEntryType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.golem.core.data.DataMaps;
import dev.golem.core.data.DataMaps.DataMap;
import java.util.Locale;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.Fluid;

/**
 * Custom nuke item and fluid-cell data maps ({@code data/hbm/value_maps/{item,fluid}/custom_nuke.json}).
 */
public final class MachineDataMaps {

    private MachineDataMaps() {}

    private static <E extends Enum<E>> Codec<E> lowerEnum(Class<E> cls) {
        return Codec.STRING.comapFlatMap(name -> {
            try {
                return DataResult.success(Enum.valueOf(cls, name.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                return DataResult.error(() -> "Unknown " + cls.getSimpleName() + ": " + name);
            }
        }, e -> e.name().toLowerCase(Locale.ROOT));
    }

    private static <V> DataMap<Item, V> item(String name, Codec<V> codec) {
        return DataMaps.map(MachineDataMaps.class, Constants.MOD_ID, name, "item", () -> BuiltInRegistries.ITEM, codec);
    }

    private static <V> DataMap<Fluid, V> fluid(String name, Codec<V> codec) {
        return DataMaps.map(MachineDataMaps.class, Constants.MOD_ID, name, "fluid", () -> BuiltInRegistries.FLUID, codec);
    }

    public record NukeEntry(EnumBombType type, float value, EnumEntryType op) {

        public static final Codec<NukeEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
                lowerEnum(EnumBombType.class).fieldOf("type").forGetter(NukeEntry::type),
                Codec.FLOAT.fieldOf("value").forGetter(NukeEntry::value),
                lowerEnum(EnumEntryType.class).optionalFieldOf("op", EnumEntryType.ADD).forGetter(NukeEntry::op)
        ).apply(i, NukeEntry::new));
    }

    public static final DataMap<Item, NukeEntry> CUSTOM_NUKE = item("custom_nuke", NukeEntry.CODEC);
    public static final DataMap<Fluid, NukeEntry> CUSTOM_NUKE_CELL = fluid("custom_nuke", NukeEntry.CODEC);

    public static void declare() {}
}
