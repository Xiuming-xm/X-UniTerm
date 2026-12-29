package com.xiuming.xuniterm.client;

import com.xiuming.xuniterm.api.compat.QuickShulkerMode;
import com.xiuming.xuniterm.api.compat.QuickShulkerPolicy;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;

public final class QuickShulkerService {
    private static boolean checked;
    private static boolean enabled;
    private static boolean available;
    private static boolean fallbackNotified;
    private static int ticks;

    private QuickShulkerService() {}

    public static void reset() {
        checked = false;
        enabled = false;
        available = false;
        fallbackNotified = false;
        ticks = 0;
    }

    public static void tick(Minecraft mc) {
        if (mc == null || mc.player == null || mc.getConnection() == null) return;
        if (!checked || ++ticks % 40 == 0) refresh(mc);
    }

    public static void refresh(Minecraft mc) {
        final QuickShulkerMode mode = mode();
        available = ClientHooks.get().supportsQuickShulker();
        final QuickShulkerPolicy.Resolution res = QuickShulkerPolicy.resolve(mode, available);
        enabled = res.enabled();
        checked = true;
        if (mode == QuickShulkerMode.ON) {
            if (res.fallbackOff()) {
                UniTermConfig.setEnum("compat.quick_shulker", QuickShulkerMode.OFF.ordinal());
                enabled = false;
                if (!fallbackNotified) {
                    fallbackNotified = true;
                    if (mc != null && mc.player != null) {
                        mc.player.displayClientMessage(Component.translatable("xuniterm.compat.quickshulker.unavailable"), false);
                    }
                }
            } else {
                fallbackNotified = false;
            }
        } else {
            fallbackNotified = false;
        }
    }

    public static boolean enabled() {
        return enabled;
    }

    public static boolean isShulkerStack(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof BlockItem bi
                && bi.getBlock() instanceof ShulkerBoxBlock;
    }

    public static boolean isOpenableShulker(ItemStack stack) {
        if (!isShulkerStack(stack) || stack.getCount() != 1) return false;
        final ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        return contents != null && contents.nonEmptyStream().findAny().isPresent();
    }

    public static int menuSlotForInventory(Minecraft mc, int invIndex) {
        if (mc == null || mc.player == null || invIndex < 0 || invIndex > 40) return -1;
        for (Slot slot : mc.player.containerMenu.slots) {
            if (slot.container == mc.player.getInventory() && slot.getContainerSlot() == invIndex) return slot.index;
        }
        return -1;
    }

    public static boolean openInventoryIndex(Minecraft mc, int invIndex) {
        if (mc == null || mc.player == null) return false;
        if (!checked) refresh(mc);
        if (!enabled) return false;
        final ItemStack stack = invIndex >= 0 && invIndex <= 40 ? mc.player.getInventory().getItem(invIndex) : ItemStack.EMPTY;
        if (!isOpenableShulker(stack)) return false;
        final int menuSlot = menuSlotForInventory(mc, invIndex);
        if (menuSlot < 0) return false;
        final boolean sent = ClientHooks.get().sendQuickShulker(menuSlot);
        if (!sent) {
            enabled = false;
            final QuickShulkerMode mode = mode();
            if (QuickShulkerPolicy.resolve(mode, available).fallbackOff() || mode == QuickShulkerMode.ON) {
                UniTermConfig.setEnum("compat.quick_shulker", QuickShulkerMode.OFF.ordinal());
                enabled = false;
                if (mc.player != null) {
                    mc.player.displayClientMessage(Component.translatable("xuniterm.compat.quickshulker.failed"), false);
                }
            }
        }
        return sent;
    }

    private static QuickShulkerMode mode() {
        final int i = UniTermConfig.enumIndex("compat.quick_shulker");
        final QuickShulkerMode[] values = QuickShulkerMode.values();
        return i >= 0 && i < values.length ? values[i] : QuickShulkerMode.AUTO;
    }
}
