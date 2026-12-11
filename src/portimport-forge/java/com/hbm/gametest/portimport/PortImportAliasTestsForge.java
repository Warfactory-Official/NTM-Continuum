package com.hbm.gametest.portimport;

import com.hbm.Constants;
import com.hbm.portimport.forge.PortImportForge;
import dev.golem.core.gametest.GameTests;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;

/** The Forge remap behind the sources' aliases: every rename finds its registry and its registered target, never air. */
public final class PortImportAliasTestsForge {
    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);

    static {
        TESTS.function("portimport_forge_aliases", 20, () -> PortImportAliasTestsForge::aliases);
    }

    private PortImportAliasTestsForge() {}

    private static void aliases(GameTestHelper helper) {
        Map<String, Map<String, String>> renames = PortImportForge.renames();
        helper.assertTrue(!renames.isEmpty(), "the 1.20.1 sources declare renames");
        renames.forEach((name, byId) -> {
            Registry<?> registry = BuiltInRegistries.REGISTRY.get(new ResourceLocation(name));
            helper.assertTrue(registry != null, "the renames' registry " + name + " is found");
            check(helper, name, registry, byId);
        });
        Map<ResourceLocation, ?> absent = PortImportForge.targets(BuiltInRegistries.BLOCK, Map.of("hbm_test:gone", "hbm:no_such_block"));
        helper.assertTrue(absent.isEmpty(), "a rename to an absent block is no remap to air: " + absent);
        helper.succeed();
    }

    private static <T> void check(GameTestHelper helper, String name, Registry<T> registry, Map<String, String> byId) {
        Map<ResourceLocation, T> targets = PortImportForge.targets(registry, byId);
        byId.forEach((from, to) -> {
            T target = targets.get(new ResourceLocation(from));
            helper.assertTrue(target != null && to.equals(String.valueOf(registry.getKey(target))), name + " " + from + " remaps to " + to);
        });
    }
}
