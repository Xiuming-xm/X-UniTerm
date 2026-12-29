package com.xiuming.xuniterm.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.xiuming.xuniterm.client.RecipeViewerBridge;

@Pseudo
@Mixin(targets = "mezz.jei.gui.recipes.RecipeTransferButton", remap = false)
public abstract class JeiTransferButtonMixin {
    @Inject(method = "onMouseClicked(Lmezz/jei/gui/input/UserInput;)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void xuniterm$fill(Object input, CallbackInfoReturnable<Boolean> cir) {
        if (RecipeViewerBridge.captureJeiButton(this)) cir.setReturnValue(Boolean.TRUE);
    }
}
