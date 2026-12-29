package com.xiuming.xuniterm.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

public final class PointerModel {
    private PointerModel() {}

    public static boolean active() {
        return !MenuSlots.carried(Minecraft.getInstance()).isEmpty();
    }

    public static int backingInvIndex() { return -1; }

    public static String identityKey() {
        return StackIds.identityKey(MenuSlots.carried(Minecraft.getInstance()));
    }

    public static void clear() {}

    public static ItemStack stack(Minecraft mc) { return MenuSlots.carried(mc); }

    public static int count(Minecraft mc) {
        final ItemStack s = stack(mc);
        return s.isEmpty() ? 0 : s.getCount();
    }

    public static boolean isBacking(int invIndex) { return false; }

    public static void touch() {}

    public static int findBackingSlot(Minecraft mc) { return -1; }

    public static void adopt(Minecraft mc, int invIndex) {}

    public static void validate(Minecraft mc) {}
}
