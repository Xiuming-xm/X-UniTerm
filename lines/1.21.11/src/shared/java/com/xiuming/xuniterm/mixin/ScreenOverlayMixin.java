package com.xiuming.xuniterm.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.xiuming.xuniterm.client.MiniTerminalOverlay;
import com.xiuming.xuniterm.client.UniTermScreen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

@Mixin(Screen.class)
public abstract class ScreenOverlayMixin {
    @Inject(method = "renderWithTooltipAndSubtitles", at = @At("TAIL"), require = 0)
    private void xuniterm$renderOverlay(GuiGraphics gg, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        try {

            UniTermScreen.renderFilterPopupOverlay((Screen) (Object) this, gg, mouseX, mouseY, partialTick);
            MiniTerminalOverlay.renderOnScreen((Screen) (Object) this, gg, mouseX, mouseY, partialTick);
        } catch (Throwable ignored) {

        }
    }
}
