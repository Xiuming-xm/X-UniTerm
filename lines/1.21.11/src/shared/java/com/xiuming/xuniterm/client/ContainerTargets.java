package com.xiuming.xuniterm.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.xiuming.xuniterm.api.model.ReachPolicy;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

public final class ContainerTargets {
    private ContainerTargets() {}

    public static ContainerRecord openedNow(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null) return null;
        if (mc.player.containerMenu == mc.player.inventoryMenu) return null;
        final BlockPos pos = ContainerRecorder.lastBlockPos();
        if (pos == null) return null;
        return ContainerDatabase.findAny(pos.getX(), pos.getY(), pos.getZ());
    }

    public static double distance(Minecraft mc, ContainerRecord rec) {
        if (mc == null || mc.player == null || rec == null) return Double.MAX_VALUE;
        final double dx = rec.x + 0.5D - mc.player.getX();
        final double dy = rec.y + 0.5D - mc.player.getY();
        final double dz = rec.z + 0.5D - mc.player.getZ();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public static boolean reachable(Minecraft mc, ContainerRecord rec) {
        if (mc == null || mc.player == null || mc.level == null || rec == null) return false;
        final boolean bypass = UniTermConfig.flag("terminal.bypass_mode");
        final double range = ReachPolicy.effectiveRange(UniTermConfig.dbl("terminal.interact_range"), bypass);
        return ReachPolicy.isReachable(distance(mc, rec), range, bypass);
    }

    public static List<ContainerRecord> nearby(Minecraft mc) {
        final List<ContainerRecord> out = new ArrayList<>();
        if (mc == null || mc.player == null || mc.level == null) return out;
        final String dim = mc.level.dimension().identifier().toString();
        for (ContainerRecord rec : ContainerDatabase.all()) {
            if (!rec.dimension.isEmpty() && !rec.dimension.equals(dim)) continue;
            if (!mc.level.isLoaded(new BlockPos(rec.x, rec.y, rec.z))) continue;
            if (!ContainerRecorder.whitelisted(mc, new BlockPos(rec.x, rec.y, rec.z))) continue;
            if (!reachable(mc, rec)) continue;
            out.add(rec);
        }
        out.sort(Comparator.comparingDouble(r -> distance(mc, r)));
        return out;
    }

    public static ContainerRecord defaultTarget(Minecraft mc) {
        final ContainerRecord opened = openedNow(mc);
        if (opened != null && reachable(mc, opened)) return opened;
        final List<ContainerRecord> list = nearby(mc);
        return list.isEmpty() ? null : list.get(0);
    }

    public static int capacity(ContainerRecord rec, String identityKey, int maxStack, boolean emptyAllowed) {
        if (rec == null || identityKey == null) return 0;
        final String key = rec.key();
        int total = 0;
        int countSlots = 0;
        final boolean[] filled = new boolean[Math.max(0, rec.containerSlots)];
        for (ContainerRecord.Slot s : rec.slots) {
            countSlots++;
            if (s.index >= 0 && s.index < filled.length) filled[s.index] = true;
            if (CraftGridModel.isBoundSlot(key, s.index)) continue;
            if (s.identityKey.equals(identityKey) && s.count < s.maxStack) {
                total += s.maxStack - s.count;
            }
        }
        if (emptyAllowed) {

            int boundEmpty = 0;
            for (int i = 0; i < filled.length; i++) {
                if (!filled[i] && CraftGridModel.isBoundSlot(key, i)) boundEmpty++;
            }
            final int empty = Math.max(0, rec.containerSlots - countSlots - boundEmpty);
            total += empty * Math.max(1, maxStack);
        }
        return total;
    }

    public static int inventoryCapacity(Minecraft mc, String identityKey, int maxStack, boolean includeHotbar, int excludeInvIndex) {
        if (mc == null || mc.player == null) return 0;
        int total = 0;
        final int start = includeHotbar ? 0 : 9;
        for (int inv = start; inv <= 35; inv++) {
            if (inv == excludeInvIndex) continue;
            final net.minecraft.world.item.ItemStack s = mc.player.getInventory().getItem(inv);
            if (s.isEmpty()) total += Math.max(1, maxStack);
            else if (identityKey.equals(StackIds.identityKey(s))) total += Math.max(0, s.getMaxStackSize() - s.getCount());
        }
        return total;
    }
}
