package com.xiuming.xuniterm.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.xiuming.xuniterm.client.RecipeViewerOverlay;
import com.xiuming.xuniterm.client.UniTermScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

@Pseudo
@Mixin(targets = "dev.emi.emi.api.EmiApi", remap = false)
public abstract class EmiApiMixin {
    @Inject(method = "getHandledScreen", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void xuniterm$terminalHandledScreen(CallbackInfoReturnable<AbstractContainerScreen<?>> cir) {
        final AbstractContainerScreen<?> proxy = RecipeViewerOverlay.handledScreenProxy();
        if (proxy != null) cir.setReturnValue(proxy);
    }

    @Inject(method = "setPages(Ljava/util/Map;Ldev/emi/emi/api/stack/EmiIngredient;)V",
            at = @At("HEAD"), remap = false, require = 0)
    private static void xuniterm$terminalSetPages(CallbackInfo ci) {
        final Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.screen instanceof UniTermScreen s && !s.isMini() && !s.isOverlayAttached()) {
            final AbstractContainerScreen<?> proxy = RecipeViewerOverlay.handledScreenProxy();
            if (proxy != null) mc.screen = proxy;
        }
    }
}
