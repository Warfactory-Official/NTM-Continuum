package com.hbm.handler.jei;

//? if jei && fabric {

/*import com.hbm.Constants;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IExtraIngredientRegistration;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import net.minecraft.resources.Identifier;

/^*
 * Fabric {@code @JeiPlugin} entrypoint. Thin by design, all category/recipe/catalyst logic lives in
 * {@link HbmJeiPluginCommon} (compiled against {@code jei-*-common-api}), so both loaders share it and only
 * the annotated entrypoint is per-module (JEI discovers {@code @JeiPlugin} by classpath annotation scan,
 * and the loader APIs differ). Mirrors the {@code HbmClient}/{@code HbmClientNeoForge} split.
 ^/
@JeiPlugin
public class HbmJeiPluginFabric implements IModPlugin {

    protected static final Identifier UID = dev.golem.core.Ids.of(Constants.MOD_ID, "jei_plugin");

    @Override
    public Identifier getPluginUid() {
        return UID;
    }

    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        HbmJeiPluginCommon.registerItemSubtypes(registration);
    }

    @Override
    public void registerExtraIngredients(IExtraIngredientRegistration registration) {
        HbmJeiPluginCommon.registerExtraIngredients(registration);
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        HbmJeiPluginCommon.registerCategories(registration);
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        HbmJeiPluginCommon.registerRecipes(registration);
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        HbmJeiPluginCommon.registerGuiHandlers(registration);
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        HbmJeiPluginCommon.registerRecipeTransferHandlers(registration);
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        HbmJeiPluginCommon.registerCatalysts(registration);
    }

    @Override
    public void onRuntimeAvailable(mezz.jei.api.runtime.IJeiRuntime runtime) {
        HbmJeiPluginCommon.onRuntimeAvailable(runtime);
    }
}
*///?}
