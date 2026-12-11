package com.hbm.gametest.portimport.neo;

import com.hbm.Constants;
import dev.golem.core.gametest.GameTests;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

/** The {@code hbm:neoimport_*} GameTests, found by annotation; release jars drop this package. */
@EventBusSubscriber(modid = Constants.MOD_ID)
public final class NeoImportGameTestsNeoForge {
    private NeoImportGameTestsNeoForge() {}

    @SubscribeEvent
    public static void register(RegisterGameTestsEvent event) {
        GameTests.register(event, NeoImportGameTests.TESTS);
    }
}
