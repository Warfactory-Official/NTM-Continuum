package com.hbm.mixin;

import com.hbm.api.environment.Environment;
import com.hbm.handler.EntityEffectHandler;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public class MixinLivingEntity {

    @Inject(method = "tick", at = @At("HEAD"))
    private void hbm$tickStart(CallbackInfo ci) {
        Environment.livingTickStart((LivingEntity) (Object) this);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void hbm$tick(CallbackInfo ci) {
        EntityEffectHandler.onUpdate((LivingEntity) (Object) this);
    }
}
