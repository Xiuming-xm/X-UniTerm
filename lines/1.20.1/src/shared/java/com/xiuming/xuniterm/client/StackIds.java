package com.xiuming.xuniterm.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

public final class StackIds {
    private StackIds() {}

    public static String itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    public static String modId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace();
    }

    public static String displayName(ItemStack stack) {
        return stack.getHoverName().getString();
    }

    public static String identityKey(ItemStack stack) {
        final long perf = XutPerf.start();
        try {
            return identityKeyInner(stack);
        } finally {
            XutPerf.end("stackids.identity", perf);
        }
    }

    private static String identityKeyInner(ItemStack stack) {
        if (stack.isEmpty()) return "";
        return itemId(stack) + "|" + (stack.hasTag() ? stack.getTag().toString() : "");
    }

    public static List<String> tags(ItemStack stack) {
        List<String> out = new ArrayList<>();
        stack.getTags().forEach(t -> out.add(t.location().toString()));
        return out;
    }

    public static int maxStack(ItemStack stack) {
        return stack.getMaxStackSize();
    }

    public static ItemStack copy(ItemStack stack) {
        return stack.copy();
    }
}
