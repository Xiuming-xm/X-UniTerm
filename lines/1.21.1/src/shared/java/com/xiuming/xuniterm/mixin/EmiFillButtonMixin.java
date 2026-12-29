package com.xiuming.xuniterm.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.xiuming.xuniterm.client.RecipeViewerBridge;

@Pseudo
@Mixin(targets = "dev.emi.emi.api.widget.RecipeFillButtonWidget", remap = false)
public abstract class EmiFillButtonMixin {
    @Inject(method = "getTooltip(II)Ljava/util/List;", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void xuniterm$fillTooltip(int x, int y, CallbackInfoReturnable<List<?>> cir) {
        final List<?> patched = RecipeViewerBridge.emiFillTooltip(this);
        if (patched != null) cir.setReturnValue(patched);
    }

    @Inject(method = "mouseClicked(III)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void xuniterm$fill(int mouseX, int mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        if (RecipeViewerBridge.captureEmiButton(this)) cir.setReturnValue(Boolean.TRUE);
    }
}
