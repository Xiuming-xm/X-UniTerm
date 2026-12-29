package com.xiuming.xuniterm.mixin;

import com.xiuming.xuniterm.client.ContainerRecorder;
import com.xiuming.xuniterm.client.InteractionEngine;
import com.xiuming.xuniterm.client.StealthBackend;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Redirect(
            method = "handleOpenScreen",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/screens/MenuScreens;create(Lnet/minecraft/world/inventory/MenuType;Lnet/minecraft/client/Minecraft;ILnet/minecraft/network/chat/Component;)V"))
    private void xuniterm$openScreen(MenuType<?> type, Minecraft mc, int containerId, Component title) {
        if (StealthBackend.shouldSuppress()) {
            StealthBackend.onOpenScreen(type, containerId, mc);
            return;
        }
        MenuScreens.create(type, mc, containerId, title);
        if (StealthBackend.visibleOpening()) StealthBackend.onVisibleOpen(mc);
    }

    @Inject(method = "handleContainerContent", at = @At("TAIL"))
    private void xuniterm$containerContent(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        InteractionEngine.onServerContent(Minecraft.getInstance());
    }

    @Inject(method = "handleContainerSetSlot", at = @At("TAIL"))
    private void xuniterm$containerSlot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        InteractionEngine.onServerSlot(Minecraft.getInstance());
    }
    @Inject(method = "handleContainerClose", at = @At("HEAD"))
    private void xuniterm$containerClose(ClientboundContainerClosePacket packet, CallbackInfo ci) {
        ContainerRecorder.onContainerClose(Minecraft.getInstance());
    }
}
