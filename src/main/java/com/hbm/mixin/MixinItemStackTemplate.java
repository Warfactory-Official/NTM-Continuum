package com.hbm.mixin;

//? if >=26.1 {
import com.hbm.items.weapon.sedna.GunTimers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Container items (bundles, shulker boxes) keep their contents as templates, which carry components and nothing else:
 * a gun stored there takes its counters' projection along, as persistent serialization does ({@link GunTimers}).
 */
@Mixin(ItemStackTemplate.class)
public abstract class MixinItemStackTemplate {

    @Inject(method = "fromNonEmptyStack", at = @At("RETURN"), cancellable = true)
    private static void hbm$storeGunTimers(ItemStack stack, CallbackInfoReturnable<ItemStackTemplate> cir) {
        ItemStack stored = GunTimers.forSave(stack);
        if (stored != stack) {
            cir.setReturnValue(new ItemStackTemplate(stored.typeHolder(), stored.getCount(), stored.getComponentsPatch()));
        }
    }
}
//?}
