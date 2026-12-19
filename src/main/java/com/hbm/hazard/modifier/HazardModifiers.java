package com.hbm.hazard.modifier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import dev.golem.core.data.Codecs;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class HazardModifiers {

    private HazardModifiers() {}

    private static final Map<String, MapCodec<? extends IHazardModifier>> CODECS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, String> IDS = new ConcurrentHashMap<>();

    public static <M extends IHazardModifier> void register(String id, Class<M> type, MapCodec<M> codec) {
        if (CODECS.putIfAbsent(id, codec) != null) throw new IllegalStateException("Hazard modifier " + id + " registered twice");
        IDS.put(type, id);
    }

    public static final Codec<IHazardModifier> CODEC = Codecs.<String, IHazardModifier>partialDispatch(Codec.STRING, "type",
            modifier -> {
                String id = IDS.get(modifier.getClass());
                return id != null ? DataResult.success(id) : DataResult.error(() -> "Unnamed hazard modifier " + modifier.getClass());
            },
            id -> {
                MapCodec<? extends IHazardModifier> codec = CODECS.get(id);
                if (codec == null) return DataResult.<MapCodec<? extends IHazardModifier>>error(() -> "Unknown hazard modifier " + id);
                return DataResult.<MapCodec<? extends IHazardModifier>>success(codec);
            });
}
