package com.xiuming.xuniterm.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.xiuming.xuniterm.client.MiniTerminalOverlay;
import com.xiuming.xuniterm.client.UniTermScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerCloseGuardMixin {
    @Redirect(
            method = "clientSideCloseContainer",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/Minecraft;setScreen(Lnet/minecraft/client/gui/screens/Screen;)V"),
            require = 0)
    private void xuniterm$keepTerminalOnServerClose(Minecraft mc, Screen screen) {
        if (screen == null && (mc.screen instanceof UniTermScreen || MiniTerminalOverlay.activePanel() != null)) {
            return;
        }
        mc.setScreen(screen);
    }
}
