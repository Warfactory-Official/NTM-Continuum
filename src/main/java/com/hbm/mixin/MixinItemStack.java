package com.hbm.mixin;

import com.hbm.items.weapon.sedna.GunTickState;
import com.hbm.items.weapon.sedna.GunTimers;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Carries a gun's per-tick counters ({@link GunTimers}) on the stack object: copies take their own, and persistent
 * serialization stores their projection. Network codecs are left alone, so the counters never resync a slot.
 */
@Mixin(ItemStack.class)
public abstract class MixinItemStack implements GunTickState {

    @Unique
    private @Nullable GunTimers hbm$gunTimers;

    @Override
    public @Nullable GunTimers hbm$gunTimers() {
        return hbm$gunTimers;
    }

    @Override
    public void hbm$setGunTimers(@Nullable GunTimers timers) {
        hbm$gunTimers = timers;
    }

    @Inject(method = "copy", at = @At("RETURN"))
    private void hbm$copyGunTimers(CallbackInfoReturnable<ItemStack> cir) {
        ItemStack copy = cir.getReturnValue();
        if (hbm$gunTimers != null && !copy.isEmpty()) ((GunTickState) (Object) copy).hbm$setGunTimers(hbm$gunTimers.copy());
    }

    //? if >=26.1 {
    // MAP_CODEC is the persistent codec every save path and CODEC build on; the stream codecs are separate.
    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE",
            target = "Lcom/mojang/serialization/MapCodec;recursive(Ljava/lang/String;Ljava/util/function/Function;)Lcom/mojang/serialization/MapCodec;"))
    private static com.mojang.serialization.MapCodec<ItemStack> hbm$saveGunTimers(
            com.mojang.serialization.MapCodec<ItemStack> codec) {
        return codec.xmap(stack -> stack, GunTimers::forSave);
    }
    //?} elif >=1.20.5 {
    /*// CODEC and SINGLE_ITEM_CODEC, the persistent codecs; the stream codecs are separate.
    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE",
            target = "Lcom/mojang/serialization/Codec;lazyInitialized(Ljava/util/function/Supplier;)Lcom/mojang/serialization/Codec;"))
    private static com.mojang.serialization.Codec<ItemStack> hbm$saveGunTimers(
            com.mojang.serialization.Codec<ItemStack> codec) {
        return codec.xmap(stack -> stack, GunTimers::forSave);
    }
    *///?} else {
    /*// save(CompoundTag) is the persistent form; the network writes the stack tag directly.
    @Inject(method = "save", at = @At("RETURN"))
    private void hbm$saveGunTimers(net.minecraft.nbt.CompoundTag tag,
            CallbackInfoReturnable<net.minecraft.nbt.CompoundTag> cir) {
        ItemStack stored = GunTimers.forSave((ItemStack) (Object) this);
        if (stored != (Object) this) cir.getReturnValue().put("tag", stored.getTag().copy());
    }
    *///?}
}
