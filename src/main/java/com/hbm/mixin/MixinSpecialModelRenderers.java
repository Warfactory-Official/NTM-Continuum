package com.hbm.mixin;

//? if fabric && >=1.21.11 {

/*import com.hbm.client.render.MachineItemModelRenderer;
import com.hbm.client.render.RBMKBlockColumnItemModelRenderer;
import com.hbm.client.render.RBMKColumnItemModelRenderer;
import com.hbm.client.jetpack.JetpackGliderItemModelRenderer;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.special.SpecialModelRenderers;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^*
 * Fabric has no API for registering custom item special-model renderers (NeoForge uses
 * {@code RegisterSpecialModelRendererEvent}). The codec id→{@code MapCodec} map lives in the private
 * static {@code SpecialModelRenderers.ID_MAPPER}, populated once in {@code bootstrap()}; we append our
 * machine renderer at the tail. This is the one place a mixin is genuinely required (no vanilla/Fabric
 * hook exists).
 ^/
@Mixin(SpecialModelRenderers.class)
public class MixinSpecialModelRenderers {

    @Shadow
    @Final
    private static ExtraCodecs.LateBoundIdMapper<Identifier, MapCodec<? extends SpecialModelRenderer.Unbaked<?>>> ID_MAPPER;

    @Inject(method = "bootstrap", at = @At("TAIL"))
    private static void hbm$registerMachineRenderer(CallbackInfo ci) {
        ID_MAPPER.put(MachineItemModelRenderer.ID, MachineItemModelRenderer.Unbaked.Special.CODEC);
        ID_MAPPER.put(RBMKColumnItemModelRenderer.ID, RBMKColumnItemModelRenderer.Unbaked.MAP_CODEC);
        ID_MAPPER.put(RBMKBlockColumnItemModelRenderer.ID, RBMKBlockColumnItemModelRenderer.Unbaked.MAP_CODEC);
        ID_MAPPER.put(JetpackGliderItemModelRenderer.ID, JetpackGliderItemModelRenderer.Unbaked.Special.CODEC);
    }
}
*///?}
