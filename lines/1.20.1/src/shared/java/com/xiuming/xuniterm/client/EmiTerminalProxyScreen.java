package com.xiuming.xuniterm.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

public final class EmiTerminalProxyScreen extends AbstractContainerScreen<AbstractContainerMenu> {
    private final UniTermScreen terminal;
    private boolean redirected;

    public EmiTerminalProxyScreen(UniTermScreen terminal) {
        super(playerMenu(), playerInventory(), Component.literal("X-UniTerm"));
        this.terminal = terminal;
    }

    private static AbstractContainerMenu playerMenu() {
        return Minecraft.getInstance().player.inventoryMenu;
    }

    private static Inventory playerInventory() {
        return Minecraft.getInstance().player.getInventory();
    }

    public UniTermScreen terminalOwner() {
        return terminal;
    }

    @Override
    protected void init() {

        final Minecraft mc = Minecraft.getInstance();
        if (!redirected && mc != null && mc.screen == this) {
            redirected = true;
            mc.setScreen(terminal);
        }
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {

    }

    @Override
    public void removed() {

    }

    @Override
    protected void renderBg(GuiGraphics gg, float partialTick, int mouseX, int mouseY) {

    }
}
