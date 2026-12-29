package com.xiuming.xuniterm.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

public interface ClientHooks {

    default void addOverlayWidget(Screen screen, GuiEventListener widget) {}

    default void focusOverlayWidget(Screen screen, GuiEventListener widget) {}

    default void removeOverlayWidget(Screen screen, GuiEventListener widget) {}

    default void sendUseBlock(LocalPlayer player, InteractionHand hand, BlockHitResult hit) {}

    default boolean supportsQuickShulker() { return false; }

    default boolean sendQuickShulker(int menuSlotIndex) { return false; }

    default boolean hasRecipeViewer() { return false; }

    default String recipeViewerName() { return ""; }

    default boolean syncRecipeViewerSearch(String text) { return false; }

    default boolean openRecipeViewerUses(ItemStack stack) { return false; }

    default boolean openRecipeViewerRecipes(ItemStack stack) { return false; }

    default int[] recipeViewerReservedArea(Screen screen) { return null; }

    default boolean externalRelocationActive() { return false; }

    default void tick(Minecraft mc) {}

    ClientHooks NONE = new ClientHooks() {};

    static ClientHooks get() { return Holder.CURRENT; }

    static void install(ClientHooks hooks) { Holder.CURRENT = hooks == null ? NONE : hooks; }

    final class Holder {
        private static ClientHooks CURRENT = NONE;

        private Holder() {}
    }
}
