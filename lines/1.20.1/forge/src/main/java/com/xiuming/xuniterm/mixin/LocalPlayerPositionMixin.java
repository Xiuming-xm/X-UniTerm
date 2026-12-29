package com.xiuming.xuniterm.mixin;

import com.xiuming.xuniterm.client.ServerRelocation;

import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerPositionMixin {
    @Inject(method = "m_108640_", at = @At("HEAD"), cancellable = true, remap = false)
    private void xuniterm$suppressPosition(CallbackInfo ci) {
        if (ServerRelocation.suppressing((LocalPlayer) (Object) this)) ci.cancel();
    }
}
