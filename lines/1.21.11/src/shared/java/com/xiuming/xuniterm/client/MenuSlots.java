package com.xiuming.xuniterm.client;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class MenuSlots {
    private MenuSlots() {}

    private static boolean inventoryMenu(AbstractContainerMenu menu) {
        return menu instanceof InventoryMenu;
    }

    public static int mainBase(AbstractContainerMenu menu) {
        if (menu == null) return -1;
        if (!inventoryMenu(menu) && menu.slots.size() < 36) return -1;
        return inventoryMenu(menu) ? 9 : menu.slots.size() - 36;
    }

    public static int hotbarBase(AbstractContainerMenu menu) {
        if (menu == null) return -1;
        if (!inventoryMenu(menu) && menu.slots.size() < 36) return -1;
        return inventoryMenu(menu) ? 36 : menu.slots.size() - 9;
    }

    public static int menuSlotForInv(AbstractContainerMenu menu, int invIndex) {
        if (menu == null || invIndex < 0 || invIndex > 35) return -1;

        final Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            for (int i = 0; i < menu.slots.size(); i++) {
                final Slot slot = menu.slots.get(i);
                if (slot.container == mc.player.getInventory() && slot.getContainerSlot() == invIndex) return i;
            }
        }
        if (invIndex <= 8) {
            final int base = hotbarBase(menu);
            return base < 0 ? -1 : base + invIndex;
        }
        final int base = mainBase(menu);
        return base < 0 ? -1 : base + (invIndex - 9);
    }

    public static int invIndexForMenuSlot(AbstractContainerMenu menu, int menuSlot) {
        if (menu == null || menuSlot < 0 || menuSlot >= menu.slots.size()) return -1;
        final int main = mainBase(menu);
        final int hot = hotbarBase(menu);
        if (main >= 0 && menuSlot >= main && menuSlot < main + 27) return 9 + (menuSlot - main);
        if (hot >= 0 && menuSlot >= hot && menuSlot < hot + 9) return menuSlot - hot;
        return -1;
    }

    public static boolean isPlayerSlot(AbstractContainerMenu menu, int menuSlot) {
        return invIndexForMenuSlot(menu, menuSlot) >= 0;
    }

    public static boolean isStorageSlot(Minecraft mc, Slot slot) {
        return slot != null && slot.container != null
                && (mc == null || mc.player == null || slot.container != mc.player.getInventory())
                && !(slot.container instanceof CraftingContainer)
                && !(slot instanceof ResultSlot);
    }

    public static List<Integer> storageSlots(Minecraft mc, AbstractContainerMenu menu) {
        final List<Integer> out = new ArrayList<>();
        if (menu == null) return out;
        for (int i = 0; i < menu.slots.size(); i++) {
            if (isStorageSlot(mc, menu.slots.get(i))) out.add(i);
        }
        return out;
    }

    public static ItemStack carried(Minecraft mc) {
        if (mc == null || mc.player == null || mc.player.containerMenu == null) return ItemStack.EMPTY;
        final ItemStack s = mc.player.containerMenu.getCarried();
        return s == null ? ItemStack.EMPTY : s;
    }

    public static void clickScreenSlot(Minecraft mc, Screen host, AbstractContainerMenu menu, int menuSlot,
                                       int button, ClickType type) {
        if (mc == null || mc.player == null || menu == null) return;

        if (menu != mc.player.containerMenu) return;

        if (menuSlot != -999 && (menuSlot < 0 || menuSlot >= menu.slots.size())) return;
        if (host instanceof AbstractContainerScreen<?> && menuSlot >= 0) {
            try {
                Method method = null;
                for (Class<?> c = host.getClass(); c != null && method == null; c = c.getSuperclass()) {
                    try {
                        method = c.getDeclaredMethod("slotClicked", Slot.class, int.class, int.class, ClickType.class);
                    } catch (NoSuchMethodException ignored) {

                    }
                }

                if (method != null && hostMenu(host) == menu) {
                    method.setAccessible(true);
                    final Slot slot = menuSlot >= 0 && menuSlot < menu.slots.size() ? menu.slots.get(menuSlot) : null;
                    method.invoke(host, slot, menuSlot, button, type);
                    return;
                }
            } catch (Throwable ignored) {

            }
        }
        final int slotIndex = menuSlot == -999 ? -999 : menu.slots.get(menuSlot).index;
        mc.gameMode.handleInventoryMouseClick(menu.containerId, slotIndex, button, type, mc.player);
    }

    private static java.lang.reflect.Field hostMenuField;
    private static boolean hostMenuFieldSearched;

    private static AbstractContainerMenu hostMenu(Screen host) {
        if (host == null) return null;
        try {
            if (!hostMenuFieldSearched) {
                hostMenuFieldSearched = true;
                for (Class<?> c = host.getClass(); c != null && hostMenuField == null; c = c.getSuperclass()) {
                    try {
                        final java.lang.reflect.Field f = c.getDeclaredField("menu");
                        f.setAccessible(true);
                        hostMenuField = f;
                    } catch (NoSuchFieldException ignored) {

                    }
                }
            }
            if (hostMenuField != null) {
                final Object v = hostMenuField.get(host);
                if (v instanceof AbstractContainerMenu m) return m;
            }
        } catch (Throwable ignored) {

        }
        return null;
    }
}
