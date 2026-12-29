package com.xiuming.xuniterm.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.xiuming.xuniterm.client.MiniTerminalOverlay;
import com.xiuming.xuniterm.client.UniTermScreen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

@Mixin(AbstractContainerScreen.class)
public abstract class ContainerOverlayMixin {
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
    private void xuniterm$mouseClicked(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        try {
            if (MiniTerminalOverlay.mouseClicked((Screen) (Object) this, mouseX, mouseY, button)) {
                cir.setReturnValue(Boolean.TRUE);
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true, require = 0)
    private void xuniterm$mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY,
                                       CallbackInfoReturnable<Boolean> cir) {
        try {
            if (MiniTerminalOverlay.mouseDragged((Screen) (Object) this, mouseX, mouseY, button)) {
                cir.setReturnValue(Boolean.TRUE);
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true, require = 0)
    private void xuniterm$mouseReleased(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        try {
            if (MiniTerminalOverlay.mouseReleased((Screen) (Object) this, mouseX, mouseY, button)) {
                cir.setReturnValue(Boolean.TRUE);
            }
        } catch (Throwable ignored) {
        }
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        try {
            return MiniTerminalOverlay.mouseScrolled((Screen) (Object) this, mouseX, mouseY, scrollY);
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true, require = 0)
    private void xuniterm$keyPressed(int keyCode, int scanCode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        try {
            final Screen self = (Screen) (Object) this;
            final com.xiuming.xuniterm.client.UniTermScreen panel = MiniTerminalOverlay.overlayPanel(self);
            if (panel != null && panel.overlayKeyPressed(keyCode, scanCode, modifiers)) {
                cir.setReturnValue(Boolean.TRUE);
            }
        } catch (Throwable ignored) {
        }
    }

    public boolean charTyped(char codePoint, int modifiers) {
        try {
            final Screen self = (Screen) (Object) this;
            final UniTermScreen panel = MiniTerminalOverlay.overlayPanel(self);
            if (panel != null && panel.overlayCharTyped(codePoint, modifiers)) return true;
            final GuiEventListener focused = self.getFocused();
            return focused != null && focused.charTyped(codePoint, modifiers);
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Inject(method = "renderTooltip", at = @At("HEAD"), cancellable = true, require = 0)
    private void xuniterm$suppressTooltipUnderPanel(GuiGraphics gg, int mouseX, int mouseY, CallbackInfo ci) {
        if (MiniTerminalOverlay.coversMouse(mouseX, mouseY)) ci.cancel();
    }

}
