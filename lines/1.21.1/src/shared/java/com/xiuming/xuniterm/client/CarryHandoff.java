package com.xiuming.xuniterm.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

public final class CarryHandoff {
    private static boolean parked;
    private static int parkedInv = -1;
    private static String parkedKey = "";
    private static int parkedCount;
    private static boolean consumed;
    private static boolean restorePending;
    private static int restoreDelay;
    private static boolean deliverPending;
    private static int deliverInv = -1;
    private static String deliverKey = "";
    private static int deliverCount;
    private static int attempts;

    private CarryHandoff() {}

    public static void clear() {
        parked = false;
        parkedInv = -1;
        parkedKey = "";
        parkedCount = 0;
        consumed = false;
        restorePending = false;
        restoreDelay = 0;
        deliverPending = false;
        deliverInv = -1;
        deliverKey = "";
        deliverCount = 0;
        attempts = 0;
    }

    public static boolean parkedThisSession() { return parked; }
    public static boolean parkedConsumed() { return parked && consumed; }
    public static int parkedInv() { return parked && !consumed ? parkedInv : -1; }
    public static String parkedKey() { return parked && !consumed ? parkedKey : ""; }
    public static int parkedCount() { return parked && !consumed ? parkedCount : 0; }
    public static int deliveringInv() { return deliverPending ? deliverInv : -1; }
    public static String deliveringKey() { return deliverPending ? deliverKey : ""; }
    public static int deliveringCount() { return deliverPending ? deliverCount : 0; }
    public static boolean hasPendingRestore() { return restorePending; }
    public static boolean hasPendingDelivery() { return deliverPending; }

    public static void settleConsumed() {
        if (parked && consumed) {
            parked = false;
            consumed = false;
            parkedInv = -1;
            parkedKey = "";
            parkedCount = 0;
        }
    }

    public static int firstEmptyInventorySlot(Minecraft mc, AbstractContainerMenu menu) {
        if (mc == null || mc.player == null || menu == null) return -1;
        for (int inv : new int[] { 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26,
                27, 28, 29, 30, 31, 32, 33, 34, 35, 0, 1, 2, 3, 4, 5, 6, 7, 8 }) {
            if (inv == (parked && !consumed ? parkedInv : -1)) continue;
            final int slot = MenuSlots.menuSlotForInv(menu, inv);
            if (slot < 0) continue;
            if (menu.slots.get(slot).getItem().isEmpty()) return inv;
        }
        return -1;
    }

    public static boolean hasEmptyInventorySlot(Minecraft mc, AbstractContainerMenu menu) {
        return firstEmptyInventorySlot(mc, menu) >= 0;
    }

    public static boolean beforeOpen(Minecraft mc) {

        final boolean keepDelivery = deliverPending;
        final int keepDeliverInv = deliverInv;
        final String keepDeliverKey = deliverKey;
        final int keepDeliverCount = deliverCount;
        clear();
        deliverPending = keepDelivery;
        deliverInv = keepDeliverInv;
        deliverKey = keepDeliverKey;
        deliverCount = keepDeliverCount;
        if (mc == null || mc.player == null) return false;
        final AbstractContainerMenu menu = mc.player.containerMenu;
        if (menu == null) return false;
        final ItemStack carried = menu.getCarried();
        if (carried.isEmpty()) return true;
        final int inv = firstEmptyInventorySlot(mc, menu);
        if (inv < 0) {
            XutLog.warn("carry handoff: no empty player slot to park cursor stack");
            return false;
        }
        final int slot = MenuSlots.menuSlotForInv(menu, inv);
        if (slot < 0) return false;
        final String key = StackIds.identityKey(carried);
        final int count = carried.getCount();
        InventoryOps.click(mc, menu, slot, 0);
        if (!menu.getCarried().isEmpty()) {
            XutLog.warn("carry handoff: parking click left items on cursor");
            return false;
        }
        parked = true;
        parkedInv = inv;
        parkedKey = key;
        parkedCount = count;
        consumed = false;
        XutLog.debug("carry handoff: parked cursor stack at inv " + inv + " count=" + count);
        return true;
    }

    public static boolean pickParkedToCursor(InteractionEngine.Session s) {
        if (!parked || consumed || s == null || s.menu() == null) return false;
        final AbstractContainerMenu menu = s.menu();
        if (!menu.getCarried().isEmpty()) return false;
        final int slot = MenuSlots.menuSlotForInv(menu, parkedInv);
        if (slot < 0) return false;
        final ItemStack stack = menu.slots.get(slot).getItem();
        if (stack.isEmpty() || !parkedKey.equals(StackIds.identityKey(stack))) return false;
        s.clickSlot(slot, 0);
        final ItemStack now = menu.getCarried();
        if (now.isEmpty() || !parkedKey.equals(StackIds.identityKey(now))) return false;
        consumed = true;
        XutLog.debug("carry handoff: picked parked stack to hidden cursor count=" + now.getCount());
        return true;
    }

    public static boolean stageCursor(InteractionEngine.Session s) {
        if (s == null) return false;
        return stageCursor(s.mc(), s.menu());
    }

    public static boolean stageCursor(Minecraft mc, AbstractContainerMenu menu) {
        if (menu == null) return false;
        final ItemStack carried = menu.getCarried();
        if (carried.isEmpty()) return true;
        final int inv = firstEmptyInventorySlot(mc, menu);
        if (inv < 0) return false;
        final int budget = Math.max(1, carried.getMaxStackSize());
        if (carried.getCount() > budget) return false;
        final int slot = MenuSlots.menuSlotForInv(menu, inv);
        if (slot < 0) return false;
        final String key = StackIds.identityKey(carried);
        final int count = carried.getCount();
        InventoryOps.click(mc, menu, slot, 0);
        if (!menu.getCarried().isEmpty()) {
            XutLog.warn("carry handoff: staging click left items on hidden cursor");
            return false;
        }
        deliverPending = true;
        deliverInv = inv;
        deliverKey = key;
        deliverCount = count;
        XutLog.debug("carry handoff: staged cursor stack at inv " + inv + " count=" + count);
        return true;
    }

    public static void afterSessionClosed() {
        final boolean needParked = parked && !consumed;
        if (!needParked && !deliverPending) {
            clear();
            return;
        }
        restorePending = true;
        restoreDelay = 2;
        attempts = 0;
    }

    public static boolean tick(Minecraft mc) {
        if (!restorePending) return true;
        if (mc == null || mc.player == null) return false;
        if (mc.player.containerMenu == null) return false;
        if (restoreDelay > 0) {
            restoreDelay--;
            return false;
        }
        final AbstractContainerMenu menu = mc.player.containerMenu;
        boolean progressed = false;
        if (parked && !consumed) {
            final int slot = MenuSlots.menuSlotForInv(menu, parkedInv);
            if (slot >= 0) {
                final ItemStack stack = menu.slots.get(slot).getItem();
                if (!stack.isEmpty() && parkedKey.equals(StackIds.identityKey(stack))) {
                    if (menu.getCarried().isEmpty()) {
                        InventoryOps.click(mc, menu, slot, 0);
                        if (!menu.getCarried().isEmpty() && parkedKey.equals(StackIds.identityKey(menu.getCarried()))) {
                            XutLog.debug("carry handoff: restored cursor stack count=" + menu.getCarried().getCount());
                            parked = false;
                            consumed = false;
                            progressed = true;
                        }
                    }
                } else if (stack.isEmpty()) {
                    XutLog.warn("carry handoff: parked slot is empty; item may have moved during session (will not lose)");
                    parked = false;
                    consumed = false;
                    progressed = true;
                } else {
                    XutLog.warn("carry handoff: parked slot contents changed; leaving item in inventory");
                    parked = false;
                    consumed = false;
                    progressed = true;
                }
            } else {
                parked = false;
                consumed = false;
                progressed = true;
            }
        }
        if (deliverPending) {
            final int slot = MenuSlots.menuSlotForInv(menu, deliverInv);
            if (slot >= 0) {
                final ItemStack stack = menu.slots.get(slot).getItem();
                if (!stack.isEmpty() && deliverKey.equals(StackIds.identityKey(stack))) {
                    if (!menu.getCarried().isEmpty()) {

                        XutLog.warn("carry handoff: cursor occupied during delivery; leaving staged item in inventory");
                        deliverPending = false;
                        progressed = true;
                    } else {
                        InventoryOps.click(mc, menu, slot, 0);
                        if (deliverKey.equals(StackIds.identityKey(menu.getCarried()))) {
                            XutLog.debug("carry handoff: delivered cursor stack count=" + menu.getCarried().getCount());
                            deliverPending = false;
                            progressed = true;
                        }
                    }
                } else {
                    XutLog.warn("carry handoff: delivery slot no longer contains the staged item");
                    deliverPending = false;
                    progressed = true;
                }
            } else {
                deliverPending = false;
                progressed = true;
            }
        }
        if (!parked && !deliverPending) {
            restorePending = false;
            attempts = 0;
            return true;
        }
        if (progressed) {
            restoreDelay = 1;
        } else if (++attempts > 40) {
            XutLog.warn("carry handoff: giving up restore after 40 ticks; items remain in inventory");
            clear();
            return true;
        }
        return false;
    }

    public static boolean flushCursorToInventory(Minecraft mc) {
        if (mc == null || mc.player == null) return false;
        final AbstractContainerMenu menu = mc.player.containerMenu;
        if (menu == null || menu.getCarried().isEmpty()) return false;
        final int[] invOrder = new int[] {9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25,
                26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 0, 1, 2, 3, 4, 5, 6, 7, 8};
        for (int attempt = 0; attempt < invOrder.length && !menu.getCarried().isEmpty(); attempt++) {
            final ItemStack carried = menu.getCarried();
            final String key = StackIds.identityKey(carried);
            int target = -1;
            for (int inv : invOrder) {
                final int slot = MenuSlots.menuSlotForInv(menu, inv);
                if (slot < 0 || slot >= menu.slots.size()) continue;
                final ItemStack st = menu.slots.get(slot).getItem();
                if (st.isEmpty()) { target = slot; break; }
                if (StackIds.identityKey(st).equals(key)
                        && st.getCount() + carried.getCount() <= st.getMaxStackSize()) {
                    target = slot;
                    break;
                }
            }
            if (target < 0) break;
            final int before = carried.getCount();
            if (!InteractionEngine.clickActiveSessionSlot(target, 0)) {
                InventoryOps.click(mc, menu, target, 0);
            }
            final ItemStack after = menu.getCarried();
            if (!after.isEmpty() && after.getCount() >= before) break;
        }
        return menu.getCarried().isEmpty();
    }
}
