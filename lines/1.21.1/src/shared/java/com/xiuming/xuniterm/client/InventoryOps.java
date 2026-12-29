package com.xiuming.xuniterm.client;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

public final class InventoryOps {
    private static long burstTick = -1L;
    private static int burstCount;

    private InventoryOps() {}

    public static int lastBurstCount() {
        return burstCount;
    }

    public static void click(Minecraft mc, AbstractContainerMenu menu, int slot, int button) {

        if (mc == null || mc.player == null || menu == null || mc.player.containerMenu != menu) return;
        if (slot < 0 || slot >= menu.slots.size()) return;
        final long tick = mc.level == null ? -1L : mc.level.getGameTime();
        if (tick != burstTick) {
            burstTick = tick;
            burstCount = 0;
        }
        burstCount++;
        mc.gameMode.handleInventoryMouseClick(menu.containerId, slot, button, ClickType.PICKUP, mc.player);
    }

    private static ItemStack stack(AbstractContainerMenu menu, int slot) {
        if (menu == null || slot < 0 || slot >= menu.slots.size()) return ItemStack.EMPTY;
        return menu.slots.get(slot).getItem();
    }

    private static boolean cursorEmpty(AbstractContainerMenu menu) {
        return menu == null || menu.getCarried().isEmpty();
    }

    public static int capacity(AbstractContainerMenu menu, int slot, String identityKey, int maxStack, boolean emptyAllowed) {
        final ItemStack s = stack(menu, slot);
        if (s.isEmpty()) return emptyAllowed ? Math.max(1, maxStack) : 0;
        if (identityKey != null && identityKey.equals(StackIds.identityKey(s))) {
            return Math.max(0, s.getMaxStackSize() - s.getCount());
        }
        return 0;
    }

    public static int totalCapacity(AbstractContainerMenu menu, List<Integer> slots, String identityKey, int maxStack, boolean emptyAllowed) {
        int total = 0;
        for (int slot : slots) total += capacity(menu, slot, identityKey, maxStack, emptyAllowed);
        return total;
    }

    public static int deposit(AbstractContainerMenu menu, Minecraft mc, int src, List<Integer> destSlots,
                              String identityKey, int maxStack, boolean emptyAllowed) {
        final ItemStack s = stack(menu, src);
        if (s.isEmpty() || identityKey == null || !identityKey.equals(StackIds.identityKey(s))) return 0;
        final int before = s.getCount();
        if (totalCapacity(menu, destSlots, identityKey, maxStack, emptyAllowed) <= 0) return 0;
        click(mc, menu, src, 0);
        if (cursorEmpty(menu)) return 0;
        for (int dest : destSlots) {
            if (cursorEmpty(menu)) break;
            if (capacity(menu, dest, identityKey, maxStack, emptyAllowed) <= 0) continue;
            click(mc, menu, dest, 0);
        }
        if (!cursorEmpty(menu)) click(mc, menu, src, 0);
        if (!cursorEmpty(menu)) click(mc, menu, src, 0);
        final ItemStack after = stack(menu, src);
        int moved = before - (after.isEmpty() ? 0 : after.getCount());
        if (moved < 0) moved = 0;
        return moved;
    }

    public static int depositPartial(AbstractContainerMenu menu, Minecraft mc, int src, List<Integer> destSlots,
                                     String identityKey, int maxStack, boolean emptyAllowed) {
        return deposit(menu, mc, src, destSlots, identityKey, maxStack, emptyAllowed);
    }

    public static boolean moveExact(Minecraft mc, AbstractContainerMenu menu, int src, int dst, int amount) {
        final ItemStack srcStack = stack(menu, src);
        if (srcStack.isEmpty() || amount <= 0 || amount > srcStack.getCount()) return false;
        final String key = StackIds.identityKey(srcStack);
        final int max = srcStack.getMaxStackSize();
        if (capacity(menu, dst, key, max, true) < amount) return false;
        final int srcCount = srcStack.getCount();
        click(mc, menu, src, 0);
        if (cursorEmpty(menu)) return false;
        if (amount == srcCount) {
            click(mc, menu, dst, 0);
            if (cursorEmpty(menu)) return true;
            click(mc, menu, src, 0);
            return false;
        }
        if (srcCount - amount <= amount) {
            for (int i = 0; i < srcCount - amount; i++) click(mc, menu, src, 1);
            click(mc, menu, dst, 0);
        } else {
            for (int i = 0; i < amount; i++) click(mc, menu, dst, 1);
            click(mc, menu, src, 0);
        }
        if (!cursorEmpty(menu)) {
            click(mc, menu, src, 0);
            return false;
        }
        return true;
    }

    public static boolean placeOne(Minecraft mc, AbstractContainerMenu menu, int src, int dst) {
        final ItemStack srcStack = stack(menu, src);
        if (srcStack.isEmpty() || capacity(menu, dst, StackIds.identityKey(srcStack), srcStack.getMaxStackSize(), true) <= 0) return false;
        final int before = srcStack.getCount();
        click(mc, menu, src, 0);
        if (cursorEmpty(menu)) return false;
        click(mc, menu, dst, 1);
        if (!cursorEmpty(menu)) click(mc, menu, src, 0);
        if (!cursorEmpty(menu)) click(mc, menu, src, 0);
        final int after = stack(menu, src).isEmpty() ? 0 : stack(menu, src).getCount();
        return before - after == 1;
    }

    public static boolean sameItem(AbstractContainerMenu menu, int slot, String identityKey) {
        final ItemStack s = stack(menu, slot);
        return !s.isEmpty() && identityKey != null && identityKey.equals(StackIds.identityKey(s));
    }

    public static boolean takeExactToCursor(Minecraft mc, AbstractContainerMenu menu, int src, int amount) {
        final ItemStack s = stack(menu, src);
        if (s.isEmpty() || amount <= 0 || amount > s.getCount()) return false;
        final int count = s.getCount();
        final int half = (count + 1) / 2;
        final int returnA = count - amount;
        final int returnB = amount <= half ? half - amount : Integer.MAX_VALUE;
        if (returnA <= returnB) {
            click(mc, menu, src, 0);
            if (cursorEmpty(menu)) return false;
            for (int i = 0; i < returnA; i++) click(mc, menu, src, 1);
        } else {
            click(mc, menu, src, 1);
            if (cursorEmpty(menu)) return false;
            for (int i = 0; i < returnB; i++) click(mc, menu, src, 1);
        }
        return menu.getCarried().getCount() == amount;
    }

    public static int placeCursor(AbstractContainerMenu menu, Minecraft mc, List<Integer> destSlots,
                                  String identityKey, int maxStack, boolean emptyAllowed) {
        if (cursorEmpty(menu)) return 0;
        final int start = menu.getCarried().getCount();
        for (int dest : destSlots) {
            if (cursorEmpty(menu)) break;
            if (capacity(menu, dest, identityKey, maxStack, emptyAllowed) <= 0) continue;
            click(mc, menu, dest, 0);
        }
        final int left = menu.getCarried().isEmpty() ? 0 : menu.getCarried().getCount();
        return start - left;
    }

    public static int placeExactToSlot(AbstractContainerMenu menu, Minecraft mc, int dst,
                                       String identityKey, int maxStack, int amount) {
        if (amount <= 0 || cursorEmpty(menu)) return 0;
        final int cap = capacity(menu, dst, identityKey, maxStack, true);
        final int want = Math.min(amount, Math.min(cap, menu.getCarried().getCount()));
        for (int i = 0; i < want; i++) {
            click(mc, menu, dst, 1);
            if (cursorEmpty(menu)) return i + 1;
        }
        return want;
    }

    public static boolean moveExactToSlots(Minecraft mc, AbstractContainerMenu menu, int src, List<Integer> destSlots, int amount) {
        final ItemStack s = stack(menu, src);
        if (s.isEmpty() || amount <= 0 || amount > s.getCount()) return false;
        final String key = StackIds.identityKey(s);
        final int max = s.getMaxStackSize();
        if (totalCapacity(menu, destSlots, key, max, true) < amount) return false;
        if (!takeExactToCursor(mc, menu, src, amount)) {
            if (!cursorEmpty(menu)) click(mc, menu, src, 0);
            return false;
        }
        placeCursor(menu, mc, destSlots, key, max, true);
        if (!cursorEmpty(menu)) {
            click(mc, menu, src, 0);
            if (!cursorEmpty(menu)) click(mc, menu, src, 0);
            return false;
        }
        return true;
    }

    public static boolean swapSlots(Minecraft mc, AbstractContainerMenu menu, int a, int b, String identityA, String identityB) {
        if (a == b) return true;
        click(mc, menu, a, 0);
        if (cursorEmpty(menu)) return false;
        click(mc, menu, b, 0);
        if (cursorEmpty(menu)) return false;
        click(mc, menu, a, 0);
        if (!cursorEmpty(menu)) {
            click(mc, menu, b, 0);
            return false;
        }
        final ItemStack sa = stack(menu, a);
        final ItemStack sb = stack(menu, b);
        return (identityA == null || (!sa.isEmpty() && identityA.equals(StackIds.identityKey(sa))))
                && (identityB == null || (!sb.isEmpty() && identityB.equals(StackIds.identityKey(sb))));
    }
}
