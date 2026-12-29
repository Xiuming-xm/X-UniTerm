package com.xiuming.xuniterm.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

public final class NestedBoxIndex {
    private static final long CACHE_MS = 500L;
    private static List<ContainerRecord> cache = List.of();
    private static long cacheDbRevision = Long.MIN_VALUE;
    private static String cacheDimension = "";
    private static long cacheAt;
    private static boolean cacheEnabled;

    private NestedBoxIndex() {}

    public static List<ContainerRecord> all(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null) return List.of();
        if (!QuickShulkerService.enabled()) {
            cacheAt = 0;
            return List.of();
        }
        final long now = System.currentTimeMillis();
        final String dimension = mc.level.dimension().identifier().toString();
        final long revision = ContainerDatabase.revision();
        if (cacheEnabled && cacheAt != 0 && now - cacheAt < CACHE_MS
                && revision == cacheDbRevision && dimension.equals(cacheDimension)) {
            return cache;
        }
        final List<ContainerRecord> built = build(mc, dimension, now);
        cache = built;
        cacheDbRevision = revision;
        cacheDimension = dimension;
        cacheAt = now;
        cacheEnabled = true;
        return cache;
    }

    public static void invalidate() {
        cacheAt = 0;
        cacheEnabled = false;
    }

    private static List<ContainerRecord> build(Minecraft mc, String dimension, long now) {
        final List<ContainerRecord> out = new ArrayList<>();
        final int staged = NestedBoxService.stagedInvIndex();
        final int[] slots = new int[37];
        for (int i = 0; i < 36; i++) slots[i] = i;
        slots[36] = 40;
        final double px = Math.floor(mc.player.getX());
        final double py = Math.floor(mc.player.getY());
        final double pz = Math.floor(mc.player.getZ());
        for (int inv : slots) {
            if (inv == staged) continue;
            final ItemStack box = mc.player.getInventory().getItem(inv);
            final List<ContainerRecord.Slot> inner = ContainerRecorder.nestedOfStack(box);
            if (inner.isEmpty()) continue;
            final ContainerRecord rec = new ContainerRecord((int) px, (int) py, (int) pz, dimension, 27, now, inner);
            rec.nested = true;
            rec.nestedFromPlayer = true;
            rec.nestedBoxInv = inv;
            rec.nestedBoxIdentity = StackIds.identityKey(box);
            out.add(rec);
        }
        for (ContainerRecord parent : ContainerDatabase.all()) {
            if (!parent.dimension.isEmpty() && !parent.dimension.equals(dimension)) continue;
            for (ContainerRecord.Slot slot : parent.slots) {
                if (slot.count != 1 || slot.nested.isEmpty()) continue;
                final ContainerRecord rec = new ContainerRecord(parent.x, parent.y, parent.z,
                        parent.dimension, 27, now, slot.nested);
                rec.nested = true;
                rec.nestedFromPlayer = false;
                rec.nestedParentKey = parent.key();
                rec.nestedParentSlot = slot.index;
                rec.nestedBoxIdentity = slot.identityKey;
                out.add(rec);
            }
        }
        return out;
    }
}
