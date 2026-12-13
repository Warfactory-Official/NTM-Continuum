package com.hbm.gametest.portimport.modernized;

import com.hbm.Constants;
import dev.golem.core.gametest.GameTests;
import net.minecraftforge.event.RegisterGameTestsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The {@code hbm:modernizedimport_*} GameTests, found by annotation; release jars drop this package. */
@Mod.EventBusSubscriber(modid = Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ModernizedImportGameTestsForge {
    private ModernizedImportGameTestsForge() {}

    @SubscribeEvent
    public static void register(RegisterGameTestsEvent event) {
        GameTests.register(event, ModernizedImportGameTests.TESTS);
    }
}
