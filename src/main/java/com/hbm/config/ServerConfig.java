package com.hbm.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ServerConfig extends RunningConfig {

    private ServerConfig() {}

    public static final Map<String, ConfigWrapper<?>> configMap = new LinkedHashMap<>();

    public static final ConfigWrapper<Boolean> DAMAGE_COMPATIBILITY_MODE = new ConfigWrapper<>(false);
    public static final ConfigWrapper<Boolean> ENTITY_TAINT_TRAILS = new ConfigWrapper<>(false);
    public static final ConfigWrapper<Integer> ITEM_HAZARD_DROP_TICKRATE = ConfigWrapper.bound(
            () -> RadiationConfig.itemHazardDropTickRate, v -> RadiationConfig.itemHazardDropTickRate = v);
    public static final ConfigWrapper<Boolean> ENABLE_MKU = new ConfigWrapper<>(true);

    private static final String FILE = "hbmServer.json";

    static {
        configMap.put("DAMAGE_COMPATIBILITY_MODE", DAMAGE_COMPATIBILITY_MODE);
        configMap.put("ENTITY_TAINT_TRAILS", ENTITY_TAINT_TRAILS);
        configMap.put("ITEM_HAZARD_DROP_TICKRATE", ITEM_HAZARD_DROP_TICKRATE);
        configMap.put("ENABLE_MKU", ENABLE_MKU);
    }

    public static void initConfig() {
        Path config = getConfig(FILE);
        if (Files.exists(config)) readConfig(config, configMap);
        refresh();
    }

    public static void refresh() {
        writeConfig(getConfig(FILE), configMap, "Server configuration.");
    }

    public static void reload() {
        Path config = getConfig(FILE);
        if (Files.exists(config)) readConfig(config, configMap);
    }
}
