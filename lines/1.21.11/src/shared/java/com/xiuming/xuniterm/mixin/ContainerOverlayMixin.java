package com.xiuming.xuniterm.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.xiuming.xuniterm.client.MiniTerminalOverlay;
import com.xiuming.xuniterm.client.UniTermScreen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

@Mixin(AbstractContainerScreen.class)
public abstract class ContainerOverlayMixin {
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
    private void xuniterm$mouseClicked(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        try {
            if (MiniTerminalOverlay.mouseClicked((Screen) (Object) this, event.x(), event.y(), event.button())) {
                cir.setReturnValue(Boolean.TRUE);
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true, require = 0)
    private void xuniterm$mouseDragged(MouseButtonEvent event, double dragX, double dragY,
                                       CallbackInfoReturnable<Boolean> cir) {
        try {
            if (MiniTerminalOverlay.mouseDragged((Screen) (Object) this, event.x(), event.y(), event.button())) {
                cir.setReturnValue(Boolean.TRUE);
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true, require = 0)
    private void xuniterm$mouseReleased(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
        try {
            if (MiniTerminalOverlay.mouseReleased((Screen) (Object) this, event.x(), event.y(), event.button())) {
                cir.setReturnValue(Boolean.TRUE);
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true, require = 0)
    private void xuniterm$mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY,
                                        CallbackInfoReturnable<Boolean> cir) {
        try {
            if (MiniTerminalOverlay.mouseScrolled((Screen) (Object) this, mouseX, mouseY, scrollY)) {
                cir.setReturnValue(Boolean.TRUE);
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true, require = 0)
    private void xuniterm$keyPressed(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        try {
            final Screen self = (Screen) (Object) this;
            final UniTermScreen panel = MiniTerminalOverlay.overlayPanel(self);
            if (panel != null && panel.overlayKeyPressed(event)) {
                cir.setReturnValue(Boolean.TRUE);
            }
        } catch (Throwable ignored) {
        }
    }

    public boolean charTyped(CharacterEvent event) {
        try {
            final Screen self = (Screen) (Object) this;
            final UniTermScreen panel = MiniTerminalOverlay.overlayPanel(self);
            if (panel != null && panel.overlayCharTyped(event)) return true;
            final GuiEventListener focused = self.getFocused();
            return focused != null && focused.charTyped(event);
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Inject(method = "renderTooltip", at = @At("HEAD"), cancellable = true, require = 0)
    private void xuniterm$suppressTooltipUnderPanel(GuiGraphics gg, int mouseX, int mouseY, CallbackInfo ci) {
        if (MiniTerminalOverlay.coversMouse(mouseX, mouseY)) ci.cancel();
    }

}
