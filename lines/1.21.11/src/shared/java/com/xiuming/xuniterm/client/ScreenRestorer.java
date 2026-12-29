package com.xiuming.xuniterm.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;

public final class ScreenRestorer {
    private record Saved(int menuSlot, String itemId, String identityKey, int count) {}
    private static Screen underlying;
    private static BlockPos block;
    private static boolean crafting;
    private static List<Saved> grid = List.of();
    private static boolean pendingReopen;
    private static boolean reopenSent;
    private static int reopenTicks;
    private static int restoreTicks;
    private static int restoreIndex;
    private static Screen returnScreen;

    private ScreenRestorer() {}

    public static void capture(Minecraft mc) {
        underlying = mc == null ? null : mc.screen;
        block = null;
        crafting = false;
        grid = List.of();
        pendingReopen = false;
        reopenSent = false;
        returnScreen = null;
        if (mc == null || mc.player == null) return;
        if (!(underlying instanceof AbstractContainerScreen<?>)) return;
        if (underlying instanceof InventoryScreen || mc.player.containerMenu instanceof InventoryMenu) return;
        block = ContainerRecorder.lastBlockPos();
        if (block == null || mc.level == null || mc.level.getBlockState(block).isAir()) return;
        if (!(mc.player.containerMenu instanceof CraftingMenu menu)) return;
        crafting = true;
        final List<Saved> list = new ArrayList<>();
        for (int slot = 1; slot <= 9 && slot < menu.slots.size(); slot++) {
            final ItemStack s = menu.slots.get(slot).getItem();
            if (!s.isEmpty()) list.add(new Saved(slot, StackIds.itemId(s), StackIds.identityKey(s), s.getCount()));
        }
        grid = List.copyOf(list);
    }

    public static Screen underlying() { return underlying; }
    public static boolean hasUnderlyingContainer() { return underlying instanceof AbstractContainerScreen<?>; }

    public static void requestReturn(Minecraft mc, Screen parent) {
        if (parent == null) {
            mc.setScreen(null);
            return;
        }
        if (parent instanceof InventoryScreen) {
            mc.setScreen(new InventoryScreen(mc.player));
            clear();
            return;
        }
        if (parent instanceof AbstractContainerScreen<?> && block != null && isReopenable(parent)) {
            mc.setScreen(null);
            returnScreen = parent;
            pendingReopen = true;
            reopenSent = false;
            reopenTicks = 0;
            restoreTicks = 0;
            restoreIndex = 0;
            if (InteractionEngine.isBusy()) return;
            sendOpen(mc);
            return;
        }
        if (parent instanceof AbstractContainerScreen<?>) {
            if (mc.player != null) {
                mc.player.displayClientMessage(net.minecraft.network.chat.Component.translatable("xuniterm.ui.restore.failed"), false);
            }
            mc.setScreen(new InventoryScreen(mc.player));
            clear();
            return;
        }
        mc.setScreen(parent);
        clear();
    }

    public static void tick(Minecraft mc) {
        if (mc == null || mc.player == null) return;
        if (pendingReopen) {
            if (!reopenSent) {
                if (InteractionEngine.isBusy()) return;
                sendOpen(mc);
                return;
            }
            reopenTicks++;
            if (mc.screen instanceof AbstractContainerScreen<?>) {
                if (mc.player.containerMenu != mc.player.inventoryMenu) {
                    pendingReopen = false;
                    restoreTicks = 0;
                    if (crafting && !grid.isEmpty()) {

                    }
                }
            } else if (reopenTicks > 60) {
                pendingReopen = false;
                mc.player.displayClientMessage(net.minecraft.network.chat.Component.translatable("xuniterm.ui.restore.failed"), false);
                mc.setScreen(new InventoryScreen(mc.player));
            }
            return;
        }
        if (restoreIndex >= grid.size()) return;
        if (!(mc.screen instanceof AbstractContainerScreen<?>)) return;
        final AbstractContainerMenu menu = mc.player.containerMenu;
        if (menu instanceof InventoryMenu || menu == null) return;
        restoreTicks++;
        if (restoreTicks < 4) return;
        restoreTicks = 0;
        final Saved saved = grid.get(restoreIndex);
        final int target = saved.menuSlot;
        if (target < 0 || target >= menu.slots.size()) { restoreIndex++; return; }
        if (!menu.slots.get(target).getItem().isEmpty()) { restoreIndex++; return; }
        int src = -1;
        for (int inv = 9; inv <= 44; inv++) {
            final int slot = MenuSlots.menuSlotForInv(menu, inv);
            if (slot < 0) continue;
            final ItemStack s = menu.slots.get(slot).getItem();
            if (!s.isEmpty() && saved.identityKey.equals(StackIds.identityKey(s))) { src = slot; break; }
        }
        if (src < 0) {
            mc.player.displayClientMessage(net.minecraft.network.chat.Component.translatable("xuniterm.ui.restore.material_missing",
                    net.minecraft.network.chat.Component.literal(saved.itemId)), false);
            restoreIndex++;
            return;
        }
        if (InventoryOps.moveExact(mc, menu, src, target, saved.count)) {
            restoreIndex++;
        } else {
            restoreIndex++;
        }
    }

    private static void sendOpen(Minecraft mc) {
        reopenSent = true;
        try {
            StealthBackend.blockUseOpener(block).run();
        } catch (Throwable t) {
            XutLog.warn("screen restore open failed: " + t);
        }
    }

    private static boolean isReopenable(Screen screen) {
        final String n = screen.getClass().getSimpleName();
        return n.endsWith("CraftingScreen") || n.endsWith("ChestScreen") || n.endsWith("ShulkerBoxScreen")
                || n.endsWith("HopperScreen") || n.endsWith("DispenserScreen") || n.endsWith("FurnaceScreen")
                || n.endsWith("SmokerScreen") || n.endsWith("BlastFurnaceScreen") || n.endsWith("BrewingStandScreen")
                || n.endsWith("BeaconScreen") || n.endsWith("AnvilScreen") || n.endsWith("EnchantmentScreen")
                || n.endsWith("GrindstoneScreen") || n.endsWith("LoomScreen") || n.endsWith("StonecutterScreen")
                || n.endsWith("CartographyTableScreen") || n.endsWith("SmithingScreen") || n.endsWith("CrafterScreen");
    }

    public static void clear() {
        underlying = null;
        block = null;
        crafting = false;
        grid = List.of();
        pendingReopen = false;
        reopenSent = false;
        reopenTicks = 0;
        restoreTicks = 0;
        restoreIndex = 0;
        returnScreen = null;
    }
}
