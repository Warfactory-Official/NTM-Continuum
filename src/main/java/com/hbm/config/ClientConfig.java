package com.hbm.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ClientConfig extends RunningConfig {

    private ClientConfig() {}

    public static boolean NUKE_HUD_FLASH = true;
    public static boolean NUKE_HUD_SHAKE = true;
    public static int GEIGER_OFFSET_HORIZONTAL = 0;
    public static int GEIGER_OFFSET_VERTICAL = 0;

    public static final Map<String, ConfigWrapper<?>> configMap = new LinkedHashMap<>();
    private static final String FILE = "hbmClient.json";

    private static synchronized void initDefaults() {
        if (!configMap.isEmpty()) return;
        configMap.put("GEIGER_OFFSET_HORIZONTAL", ConfigWrapper.bound(() -> GEIGER_OFFSET_HORIZONTAL, v -> GEIGER_OFFSET_HORIZONTAL = v));
        configMap.put("GEIGER_OFFSET_VERTICAL", ConfigWrapper.bound(() -> GEIGER_OFFSET_VERTICAL, v -> GEIGER_OFFSET_VERTICAL = v));
        configMap.put("NUKE_HUD_FLASH", ConfigWrapper.bound(() -> NUKE_HUD_FLASH, v -> NUKE_HUD_FLASH = v));
        configMap.put("NUKE_HUD_SHAKE", ConfigWrapper.bound(() -> NUKE_HUD_SHAKE, v -> NUKE_HUD_SHAKE = v));
    }

    public static void initConfig() {
        initDefaults();
        Path config = getConfig(FILE);
        if (Files.exists(config)) readConfig(config, configMap);
        refresh();
    }

    public static void refresh() {
        writeConfig(getConfig(FILE), configMap, "Client configuration.");
    }

    public static void reload() {
        Path config = getConfig(FILE);
        if (Files.exists(config)) readConfig(config, configMap);
    }
}
