package com.hbm.gametest.portimport.reinhardt;

import com.hbm.Constants;
import dev.golem.core.gametest.GameTests;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

/** The {@code hbm:reinhardtimport_*} GameTests; release jars drop this package. */
@EventBusSubscriber(modid = Constants.MOD_ID)
public final class ReinhardtImportGameTestsNeoForge {
    private ReinhardtImportGameTestsNeoForge() {}

    @SubscribeEvent
    public static void register(RegisterGameTestsEvent event) {
        GameTests.register(event, ReinhardtImportGameTests.TESTS);
        GameTests.register(event, ReinhardtFixtureGameTests.TESTS);
    }
}
