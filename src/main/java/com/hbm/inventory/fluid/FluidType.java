package com.hbm.inventory.fluid;

import com.hbm.Constants;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Minimal FluidType for the bomb fluid cells (SAS3, Deuterium, Tritium, Antimatter, Anti-Schrabidium, UF6, PUF6). */
public class FluidType {

    private final String namespace;
    private final String name;
    private final String key;
    private final int id;
    private final int color;
    private final int temperature;

    public FluidType(String name, int color, int id) {
        this(Constants.MOD_ID, name, color, id, 20);
    }

    public FluidType(String namespace, String name, int color, int id, int temperature) {
        this.namespace = namespace;
        this.name = name;
        this.key = name.toLowerCase(Locale.US);
        this.color = color;
        this.id = id;
        this.temperature = temperature;
    }

    public String getNamespace() { return namespace; }
    public String getName() { return name; }
    public String getKey() { return key; }
    public String getRegistryName() { return namespace + ":" + key; }
    public int getID() { return id; }
    public int getColor() { return color; }
    public int getTemperature() { return temperature; }
    public String getUnlocalizedName() { return "hbmfluid." + key; }
    public String getTranslationKey() { return getUnlocalizedName(); }
    public String getFallbackName() { return name; }
    public MutableComponent getLocalizedName() { return Component.translatable(getUnlocalizedName()); }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof FluidType other)) return false;
        return namespace.equals(other.namespace) && key.equals(other.key);
    }

    @Override
    public int hashCode() {
        return 31 * namespace.hashCode() + key.hashCode();
    }

    @Override
    public String toString() { return getRegistryName(); }
}
