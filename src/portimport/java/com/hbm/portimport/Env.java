package com.hbm.portimport;

import com.hbm.Constants;
import dev.golem.core.platform.Platform;
import java.util.Map;
import java.util.function.Predicate;
import org.jetbrains.annotations.Nullable;

/**
 * What a source may ask about the running game while it decides. {@code previousVersions}: the version of each mod
 * the loader reported changed since the world was last saved, by mod id. Tests build their own.
 */
public record Env(Predicate<String> modLoaded, Map<String, String> previousVersions, String importerVersion) {
    public static Env running(Map<String, String> previousVersions) {
        String version = Platform.modVersion(Constants.MOD_ID);
        return new Env(Platform::isModLoaded, previousVersions, version == null ? "unknown" : version);
    }

    public boolean loaded(String modId) {
        return modLoaded.test(modId);
    }

    public @Nullable String previousVersion(String modId) {
        return previousVersions.get(modId);
    }
}
