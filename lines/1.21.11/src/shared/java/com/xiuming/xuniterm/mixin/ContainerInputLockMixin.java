package com.xiuming.xuniterm.mixin;

import com.xiuming.xuniterm.client.GlobalSortService;
import com.xiuming.xuniterm.client.InteractionEngine;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
public abstract class ContainerInputLockMixin {
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void xuniterm$lockClick(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (InteractionEngine.inputLocked()) cir.setReturnValue(false);
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void xuniterm$lockRelease(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (InteractionEngine.inputLocked()) cir.setReturnValue(false);
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void xuniterm$lockDrag(MouseButtonEvent event, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
        if (InteractionEngine.inputLocked()) cir.setReturnValue(false);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void xuniterm$lockKey(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (!InteractionEngine.inputLocked()) return;
        if (event.key() == 256) GlobalSortService.requestStop();
        cir.setReturnValue(true);
    }
}
