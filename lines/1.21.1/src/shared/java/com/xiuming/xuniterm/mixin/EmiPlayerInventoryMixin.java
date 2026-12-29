package com.xiuming.xuniterm.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.xiuming.xuniterm.client.RecipeViewerBridge;

@Pseudo
@Mixin(targets = "dev.emi.emi.api.recipe.EmiPlayerInventory", remap = false)
public abstract class EmiPlayerInventoryMixin {
    @Unique
    private boolean xuniterm$terminalItemsAdded;

    @Inject(method = "<init>", at = @At("RETURN"), remap = false, require = 0)
    private void xuniterm$addTerminalItemsOnCreate(CallbackInfo ci) {
        if (!xuniterm$terminalItemsAdded) {
            xuniterm$terminalItemsAdded = RecipeViewerBridge.addTerminalStacksToEmi((Object) this);
        }
    }

    @Inject(method = "of", at = @At("RETURN"), remap = false, require = 0)
    private static void xuniterm$addTerminalItemsOnOf(CallbackInfoReturnable cir) {
        RecipeViewerBridge.addTerminalStacksToEmi(cir.getReturnValue());
    }

    @Inject(method = "getCraftables", at = @At("HEAD"), remap = false, require = 0)
    private void xuniterm$addTerminalItems(CallbackInfoReturnable cir) {
        if (!xuniterm$terminalItemsAdded) {
            xuniterm$terminalItemsAdded = RecipeViewerBridge.addTerminalStacksToEmi((Object) this);
        }
    }
}
