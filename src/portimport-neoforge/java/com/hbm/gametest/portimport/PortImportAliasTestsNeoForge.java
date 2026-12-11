package com.hbm.gametest.portimport;

import com.hbm.Constants;
import com.hbm.portimport.PortImport;
import com.hbm.portimport.Source;
import dev.golem.core.gametest.GameTests;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;

/** The NeoForge registry aliases behind the sources' renames: every port id resolves to its Continuum entry. */
public final class PortImportAliasTestsNeoForge {
    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);

    static {
        TESTS.function("portimport_neoforge_aliases", 20, () -> PortImportAliasTestsNeoForge::aliases);
    }

    private PortImportAliasTestsNeoForge() {}

    private static void aliases(GameTestHelper helper) {
        int checked = 0;
        for (Source<?> source : PortImport.sources()) {
            for (Source.Alias alias : source.aliases()) {
                Registry<?> registry = BuiltInRegistries.REGISTRY.get(ResourceLocation.withDefaultNamespace(alias.registry()));
                helper.assertTrue(registry != null, "the alias's registry " + alias.registry() + " is found");
                check(helper, registry, alias);
                checked++;
            }
        }
        helper.assertTrue(checked > 0, "the 1.21.1 sources declare aliases");
        helper.succeed();
    }

    private static <T> void check(GameTestHelper helper, Registry<T> registry, Source.Alias alias) {
        T found = registry.get(ResourceLocation.parse(alias.from()));
        helper.assertTrue(found != null && alias.to().equals(String.valueOf(registry.getKey(found))),
                alias.registry() + " " + alias.from() + " is an alias of " + alias.to() + ", found " + (found == null ? null : registry.getKey(found)));
    }
}
