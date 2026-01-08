package com.jack.uepatch.mixin;

import com.jack.uepatch.UEJsonRules;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Runs before other mods that may veto enchant applicability.
 * If UE JSON rules say it’s allowed, we return true and cancel.
 */
@Mixin(value = Enchantment.class, priority = 10000)
public class EnchantmentMixin {

    @Inject(
            method = "canEnchant(Lnet/minecraft/world/item/ItemStack;)Z",
            at = @At("HEAD"),
            cancellable = true
    )
    private void uepatch$canEnchant(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        Enchantment ench = (Enchantment)(Object)this;

        // Optional: enforce UE incompatibilities here if you want.
        // If enabled, you'd likely return false when incompatible.
        // By default: we only force-allow, we do not force-deny.

        if (UEJsonRules.ueAllows(ench, stack)) {
            cir.setReturnValue(true);
            cir.cancel();
        }
    }

    /*
    @Inject(
            method = "canApplyAtEnchantingTable(Lnet/minecraft/world/item/ItemStack;)Z",
            at = @At("HEAD"),
            cancellable = true
    )
    private void uepatch$canApplyAtEnchantingTable(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        Enchantment ench = (Enchantment)(Object)this;

        if (UEJsonRules.ueAllows(ench, stack)) {
            cir.setReturnValue(true);
            cir.cancel();
        }
    }
    */
}
