package com.hbm.gametest;

import dev.golem.core.gametest.GameTests;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;

/**
 * HBM nuclear-bomb GameTest suites, plus optional extensions (Sable, Happy Ghast) loaded via {@link ServiceLoader}.
 */
public final class HbmGameTestSuites {

    private static List<GameTests.Suite> suites;

    private HbmGameTestSuites() {}

    public static synchronized List<GameTests.Suite> all() {
        if (suites == null) {
            NukeBombGameTests.init();
            List<GameTests.Suite> list = new ArrayList<>();
            list.add(NukeBombGameTests.TESTS);
            ServiceLoader.load(HbmGameTestExtension.class, HbmGameTestExtension.class.getClassLoader())
                    .forEach(extension -> list.addAll(extension.suites()));
            suites = List.copyOf(list);
        }
        return suites;
    }
}
