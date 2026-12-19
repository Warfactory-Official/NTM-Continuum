package com.hbm.main;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.ModBombs2Content;
import com.hbm.blocks.ModFalloutBlocks;
import com.hbm.blocks.bomb.ModBombBlocks;
import com.hbm.config.BombConfig;
import com.hbm.config.Configuration;
import com.hbm.config.GeneralConfig;
import com.hbm.config.PotionConfig;
import com.hbm.config.RadiationConfig;
import com.hbm.config.WeaponConfig;
import com.hbm.config.WorldConfig;
import com.hbm.creativetabs.ModTabs;
import com.hbm.entity.ModEntities;
import com.hbm.entity.ModNtmEntities;
import com.hbm.extprop.HbmPlayerProps;
import com.hbm.handler.radiation.RadiationFog;
import com.hbm.handler.radiation.RadiationWalls;
import com.hbm.inventory.ModMenus;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ModBombItems;
import com.hbm.items.ModDataComponents;
import com.hbm.items.ModExplosivesItems;
import com.hbm.items.ModItems;
import com.hbm.items.ModMissileItems;
import com.hbm.items.ModNuclearMiscItems;
import com.hbm.items.ModSingularityItems;
import com.hbm.lib.ModDamageTypes;
import com.hbm.particle.HbmParticles;
import com.hbm.potion.ModEffects;
import com.hbm.sound.ModSounds;
import com.hbm.tileentity.ModBlockEntities;
import com.hbm.util.ChunkUtil;
import com.hbm.util.Owners;
import com.hbm.world.biome.ModBiomes;
import com.hbm.world.chunk.ChunkLoadingManager;
import dev.golem.core.platform.ConfigFiles;
import dev.golem.core.platform.Lifecycle;
import java.nio.file.Path;

public final class MainRegistry {

    private MainRegistry() {}

    public static Path configFile() {
        return ConfigFiles.configDir().resolve("hbm.cfg");
    }

    public static void loadConfig(Configuration config) {
        config.load();
        GeneralConfig.loadFromConfig(config);
        WorldConfig.loadFromConfig(config);
        BombConfig.loadFromConfig(config);
        RadiationConfig.loadFromConfig(config);
        PotionConfig.loadFromConfig(config);
        WeaponConfig.loadFromConfig(config);
        config.save();
    }

    public static void bootstrap() {
        loadConfig(new Configuration(configFile()));
        Fluids.init();
        Fluids.declareVanilla();

        ModBlocks.init();
        ModDamageTypes.declare();
        ModBombBlocks.init();
        ModBombs2Content.init();
        ModFalloutBlocks.init();

        ModDataComponents.init();
        ModItems.init();
        ModSingularityItems.init();
        ModBombItems.init();
        ModNuclearMiscItems.init();
        ModExplosivesItems.init();
        ModMissileItems.init();

        ModBiomes.init();
        ModBlockEntities.init();
        ModMenus.init();
        ModEntities.init();
        ModNtmEntities.init();
        HbmParticles.init();
        ModEffects.init();
        ModSounds.init();
        ModTabs.init();

        HbmPlayerProps.init();
        Owners.init();
        RadiationFog.init();
        RadiationWalls.init();
        ChunkLoadingManager.init();

        Lifecycle.onServerStopping(server -> ChunkUtil.onServerStopped());
    }
}
