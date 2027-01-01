package com.hbm.mixin;

//? if fabric && >=1.21.11 {

/*import com.hbm.client.render.MachineItemModelRenderer;
 import com.hbm.client.jetpack.JetpackGliderItemModelRenderer;
 import com.hbm.client.render.weapon.GunItemModel;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModels;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^*
 * Fabric has no API for registering a custom item-model type (NeoForge uses
 * {@code RegisterItemModelsEvent}). The id→{@code MapCodec} map is the private static
 * {@code ItemModels.ID_MAPPER}, populated once in {@code bootstrap()}; the gun and glider models are
 * appended at the tail. Sibling of {@link MixinSpecialModelRenderers}, and required for the same reason:
 * no vanilla or Fabric hook exists.
 ^/
@Mixin(ItemModels.class)
public class MixinItemModels {

    @Shadow
    @Final
    private static ExtraCodecs.LateBoundIdMapper<Identifier, MapCodec<? extends ItemModel.Unbaked>> ID_MAPPER;

    @Inject(method = "bootstrap", at = @At("TAIL"))
    private static void hbm$registerGunModel(CallbackInfo ci) {
        ID_MAPPER.put(dev.golem.core.Ids.of("hbm", "gun"), GunItemModel.Unbaked.MAP_CODEC);
        ID_MAPPER.put(MachineItemModelRenderer.ID, MachineItemModelRenderer.Unbaked.MAP_CODEC);
        ID_MAPPER.put(JetpackGliderItemModelRenderer.ID, JetpackGliderItemModelRenderer.Unbaked.MAP_CODEC);
        ID_MAPPER.put(com.hbm.client.render.MachineItemModelRenderer.CustomItem.ID,
                com.hbm.client.render.MachineItemModelRenderer.CustomItem.Unbaked.MAP_CODEC);
    }
}
*///?}
