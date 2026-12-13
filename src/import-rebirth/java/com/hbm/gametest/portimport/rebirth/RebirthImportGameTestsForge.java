package com.hbm.gametest.portimport.rebirth;

import com.hbm.Constants;
import dev.golem.core.gametest.GameTests;
import net.minecraftforge.event.RegisterGameTestsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The {@code hbm:rebirthimport_*} GameTests, found by annotation; release jars drop this package. */
@Mod.EventBusSubscriber(modid = Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class RebirthImportGameTestsForge {
    private RebirthImportGameTestsForge() {}

    @SubscribeEvent
    public static void register(RegisterGameTestsEvent event) {
        GameTests.register(event, RebirthImportGameTests.TESTS);
    }
}
