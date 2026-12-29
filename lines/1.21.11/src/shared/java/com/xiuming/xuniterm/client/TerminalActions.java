package com.xiuming.xuniterm.client;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

public final class TerminalActions {
    public interface Done {
        void onDone(boolean success, String reason, int moved);
    }

    public static final int WHOLE = 0;
    public static final int HALF = 1;
    public static final int EXACT = 2;

    private TerminalActions() {}

    public static boolean take(TerminalEntry.Source src, String identityKey, String itemId, int mode, int exactAmount,
                               boolean toPointer, Done done) {
        final Minecraft mc = Minecraft.getInstance();
        if (src == null || src.record == null || identityKey == null || identityKey.isEmpty()) {
            fail(done, "no_source");
            return false;
        }
        if (InteractionEngine.isBusy()) {
            fail(done, "busy");
            return false;
        }
        if (toPointer && PointerModel.active()) {
            fail(done, "pointer_busy");
            return false;
        }
        final ContainerRecord rec = src.record;
        if (rec.nested) {
            return NestedBoxService.take(src, identityKey, itemId, mode, exactAmount, toPointer, done);
        }
        final TakeTask task = new TakeTask(rec, src.slot, identityKey, itemId, mode, exactAmount, toPointer);
        if (!request(rec, task, cb(done))) {
            fail(done, "unreachable");
            return false;
        }
        return true;
    }

    public static TerminalEntry.Source storeTarget(TerminalEntry entry, String identityKey, int maxStack, int amount) {
        if (entry == null || identityKey == null) return null;
        TerminalEntry.Source fallback = null;
        for (TerminalEntry.Source s : entry.sources) {
            if (s.record == null || !s.reachable) continue;
            if (fallback == null) fallback = s;
            if (ContainerTargets.capacity(s.record, identityKey, maxStack, true) >= amount) return s;
        }
        return fallback != null && amount <= 1 ? fallback : null;
    }

    public static boolean storePointer(TerminalEntry.Source target, boolean one, Done done) {
        final Minecraft mc = Minecraft.getInstance();
        if (!PointerModel.active()) {
            fail(done, "pointer_empty");
            return false;
        }
        if (target == null || target.record == null) {
            fail(done, "no_target");
            return false;
        }
        final ItemStack stack = PointerModel.stack(mc);
        if (stack.isEmpty()) {
            fail(done, "pointer_empty");
            return false;
        }
        final int amount = one ? 1 : stack.getCount();
        if (ContainerTargets.capacity(target.record, StackIds.identityKey(stack), stack.getMaxStackSize(), true) < amount) {
            fail(done, "no_space");
            return false;
        }
        if (target.record.nested) {
            return NestedBoxService.store(target, StackIds.identityKey(stack), StackIds.itemId(stack), amount, true, done);
        }
        final StoreTask task = new StoreTask(target.record, -1, StackIds.identityKey(stack),
                StackIds.itemId(stack), amount, true);
        if (!request(target.record, task, cb(done))) {
            fail(done, "unreachable");
            return false;
        }
        return true;
    }

    public static boolean exactTake(TerminalEntry.Source src, String identityKey, String itemId, int amount, boolean toPointer, Done done) {
        if (amount <= 0) {
            fail(done, "invalid_amount");
            return false;
        }
        return take(src, identityKey, itemId, EXACT, amount, toPointer, done);
    }

    public static boolean exactStore(ContainerRecord target, String identityKey, String itemId, int amount, Done done) {
        return exactStoreToSlot(target, -1, identityKey, itemId, amount, done);
    }

    public static boolean exactStoreToSlot(ContainerRecord target, int destSlot, String identityKey, String itemId,
                                            int amount, Done done) {
        final Minecraft mc = Minecraft.getInstance();
        if (target == null || identityKey == null || amount <= 0) {
            fail(done, "invalid_amount");
            return false;
        }
        if (InteractionEngine.isBusy()) {
            fail(done, "busy");
            return false;
        }
        int sourceInv = -1;
        boolean fromPointer = false;
        if (PointerModel.active()) {
            final ItemStack p = PointerModel.stack(mc);
            if (p.isEmpty() || !identityKey.equals(StackIds.identityKey(p))) {
                fail(done, "pointer_busy");
                return false;
            }
            if (p.getCount() < amount) {
                fail(done, "insufficient");
                return false;
            }
            fromPointer = true;
        } else {
            final ItemStack stack = findInventoryStack(mc, identityKey, amount);
            if (stack == null) {
                fail(done, "insufficient");
                return false;
            }
            sourceInv = inventoryIndex(mc, stack);
        }
        if (!fromPointer && sourceInv < 0) {
            fail(done, "missing");
            return false;
        }
        final StoreTask task = new StoreTask(target, sourceInv, identityKey, itemId, amount, fromPointer, destSlot);
        if (!request(target, task, cb(done))) {
            fail(done, "unreachable");
            return false;
        }
        return true;
    }

    public static boolean storeInvToSlot(ContainerRecord target, int destSlot, int sourceInv, boolean fromCursor,
                                          String identityKey, String itemId, int amount, Done done) {
        return storeInvToSlot(target, destSlot, sourceInv, fromCursor, identityKey, itemId, amount, done, null);
    }

    public static boolean storeInvToSlot(ContainerRecord target, int destSlot, int sourceInv, boolean fromCursor,
                                          String identityKey, String itemId, int amount, Done done, int[] resolvedDestOut) {
        if (target == null || destSlot < 0 || amount <= 0 || identityKey == null) {
            fail(done, "invalid_amount");
            return false;
        }
        if (InteractionEngine.isBusy()) {
            fail(done, "busy");
            return false;
        }
        final Minecraft mc = Minecraft.getInstance();
        final ItemStack src;
        if (fromCursor) {
            src = PointerModel.stack(mc);
        } else if (mc != null && mc.player != null && sourceInv >= 0 && sourceInv <= 35) {
            src = mc.player.getInventory().getItem(sourceInv);
        } else {
            src = ItemStack.EMPTY;
        }
        if (src.isEmpty() || !identityKey.equals(StackIds.identityKey(src)) || src.getCount() < amount) {
            fail(done, "insufficient");
            return false;
        }
        final StoreTask task = new StoreTask(target, sourceInv, identityKey, itemId, amount, fromCursor,
                destSlot, resolvedDestOut);
        if (!request(target, task, cb(done))) {
            fail(done, "unreachable");
            return false;
        }
        return true;
    }

    public static boolean depositAll(ContainerRecord target, Done done) {
        final Minecraft mc = Minecraft.getInstance();
        if (target == null) {
            fail(done, "no_target");
            return false;
        }
        if (PointerModel.active()) {
            fail(done, "pointer_busy");
            return false;
        }
        final DepositAllTask task = new DepositAllTask(target);
        if (!request(target, task, (success, reason, moved) -> {
            if (done != null) done.onDone(success, reason, moved);
        })) {
            fail(done, "unreachable");
            return false;
        }
        return true;
    }

    public static boolean takeAll(ContainerRecord target, Done done) {
        if (target == null) {
            fail(done, "no_target");
            return false;
        }
        if (PointerModel.active()) {
            fail(done, "pointer_busy");
            return false;
        }
        final TakeAllTask task = new TakeAllTask(target);
        if (!request(target, task, (success, reason, moved) -> {
            if (done != null) done.onDone(success, reason, moved);
        })) {
            fail(done, "unreachable");
            return false;
        }
        return true;
    }

    public static boolean canStoreInventoryStack(int invIndex) {
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null || invIndex < 0 || invIndex > 35) return false;
        if (PointerModel.active() || InteractionEngine.isBusy()) return false;
        final ItemStack stack = mc.player.getInventory().getItem(invIndex);
        if (stack.isEmpty()) return false;
        final String key = StackIds.identityKey(stack);
        final int maxStack = stack.getMaxStackSize();
        for (ContainerRecord rec : ContainerTargets.nearby(mc)) {
            if (ContainerTargets.capacity(rec, key, maxStack, true) > 0) return true;
        }
        return false;
    }

    public static boolean storeInventoryStack(int invIndex, Done done) {
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null || invIndex < 0 || invIndex > 35) {
            fail(done, "invalid_slot");
            return false;
        }
        if (PointerModel.active()) {
            fail(done, "pointer_busy");
            return false;
        }
        if (InteractionEngine.isBusy()) {
            fail(done, "busy");
            return false;
        }
        final ItemStack stack = mc.player.getInventory().getItem(invIndex);
        if (stack.isEmpty()) {
            fail(done, "empty");
            return false;
        }
        final String key = StackIds.identityKey(stack);
        final int maxStack = stack.getMaxStackSize();
        final int[] finished = {0};
        final int[] moved = {0};
        final List<ContainerRecord> targets = ContainerTargets.nearby(mc);

        final List<ContainerRecord> chosen = new ArrayList<>();
        final List<Integer> caps = new ArrayList<>();
        int left = stack.getCount();
        for (ContainerRecord rec : targets) {
            if (left <= 0) break;
            final int cap = ContainerTargets.capacity(rec, key, maxStack, true);
            if (cap <= 0) continue;
            final int amount = Math.min(left, cap);
            chosen.add(rec);
            caps.add(amount);
            left -= amount;
        }
        if (chosen.isEmpty()) {

            fail(done, "no_space");
            return false;
        }
        for (int i = 0; i < chosen.size(); i++) {
            final ContainerRecord rec = chosen.get(i);
            final int amount = caps.get(i);
            final StoreTask task = new StoreTask(rec, invIndex, key, StackIds.itemId(stack), amount, false);
            if (!requestQueued(rec, task, (success, reason, m) -> {
                moved[0] += m;
                finished[0]++;
                if (finished[0] >= chosen.size() && done != null) done.onDone(moved[0] > 0, moved[0] > 0 ? "" : reason, moved[0]);
            })) {
                finished[0]++;
                if (finished[0] >= chosen.size() && done != null) done.onDone(moved[0] > 0, "unreachable", moved[0]);
            }
        }
        return true;
    }

    public static boolean storeInventoryIndices(Collection<Integer> invIndices, Done done) {
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null || PointerModel.active()) {
            fail(done, PointerModel.active() ? "pointer_busy" : "no_player");
            return false;
        }
        if (InteractionEngine.isBusy()) {
            fail(done, "busy");
            return false;
        }
        final LinkedHashSet<Integer> selected = new LinkedHashSet<>();
        if (invIndices != null) {
            for (Integer i : invIndices) {
                if (i != null && i >= 0 && i <= 35) selected.add(i);
            }
        }
        if (selected.isEmpty()) {
            fail(done, "empty");
            return false;
        }
        final List<Integer> slots = new ArrayList<>(selected);
        final List<ContainerRecord> targets = new ArrayList<>();
        for (ContainerRecord rec : ContainerTargets.nearby(mc)) {
            if (QuickStackBatch.hasPossibleSpace(mc, rec, slots)) targets.add(rec);
        }
        if (targets.isEmpty()) {

            fail(done, "no_space");
            return false;
        }
        final int total = targets.size();
        final int[] finished = {0};
        final int[] moved = {0};
        final boolean[] failed = {false};
        for (ContainerRecord rec : targets) {
            final QuickStackTask task = new QuickStackTask(rec, slots, true);
            if (!requestQueued(rec, task, (success, reason, m) -> {
                moved[0] += m;
                if (!success) failed[0] = true;
                finished[0]++;
                if (finished[0] >= total && done != null) done.onDone(moved[0] > 0, moved[0] > 0 ? "" : (failed[0] ? "partial" : "no_space"), moved[0]);
            })) {
                finished[0]++;
                failed[0] = true;
                if (finished[0] >= total && done != null) done.onDone(moved[0] > 0, "unreachable", moved[0]);
            }
        }
        return true;
    }

    public static boolean takeMerged(TerminalEntry entry, int mode, boolean toPointer, Done done) {
        if (entry == null) { fail(done, "no_source"); return false; }
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) { fail(done, "no_player"); return false; }
        if (InteractionEngine.isBusy()) { fail(done, "busy"); return false; }
        if (toPointer && PointerModel.active()) { fail(done, "pointer_busy"); return false; }
        final int maxStack = entry.icon == null || entry.icon.isEmpty() ? 64 : Math.max(1, entry.icon.getMaxStackSize());
        final long available = Math.min(entry.reachableCount, maxStack);
        if (available <= 0) { fail(done, "unreachable"); return false; }
        final int want = mode == HALF ? (int) Math.max(1, (available + 1L) / 2L) : (int) available;
        final List<TerminalEntry.Source> sources = new ArrayList<>();
        for (TerminalEntry.Source s : entry.sources) {
            if (s.record != null && s.reachable && s.count > 0) sources.add(s);
        }
        sources.sort(java.util.Comparator.comparingDouble(s -> s.distance));
        if (sources.isEmpty()) { fail(done, "unreachable"); return false; }

        final Map<String, List<TerminalEntry.Source>> byContainer = new LinkedHashMap<>();
        for (TerminalEntry.Source src : sources) {
            byContainer.computeIfAbsent(src.record.key(), k -> new ArrayList<>()).add(src);
        }
        final List<List<TerminalEntry.Source>> groups = new ArrayList<>(byContainer.values());
        final String identityKey = entry.identityKey;
        final String itemId = entry.itemId;
        final int[] remaining = { want };
        final int[] moved = { 0 };
        final int[] index = { 0 };
        final String[] lastReason = { "" };
        final boolean[] finished = { false };
        final boolean[] inCall = { false };
        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            while (!finished[0] && remaining[0] > 0 && index[0] < groups.size()) {
                final List<TerminalEntry.Source> group = groups.get(index[0]++);
                final int[] slots = new int[group.size()];
                for (int i = 0; i < group.size(); i++) slots[i] = group.get(i).slot;
                inCall[0] = true;
                final boolean started = takeSlots(group.get(0).record, slots, identityKey, itemId,
                        remaining[0], (success, reason, m) -> {
                    if (success && m > 0) {
                        remaining[0] -= m;
                        moved[0] += m;
                    } else if (reason != null && !reason.isEmpty()) {
                        lastReason[0] = reason;
                    }

                    if (!inCall[0]) step[0].run();
                });
                inCall[0] = false;
                if (started) return;
            }
            if (finished[0]) return;
            finished[0] = true;
            if (moved[0] <= 0) {
                if ("move_failed".equals(lastReason[0])) {

                    if (done != null) done.onDone(false, "no_space", 0);
                    return;
                }

                refreshSources(mc, entry);
                if (done != null) done.onDone(false, "item_missing", 0);
                return;
            }
            final int totalMoved = moved[0];
            if (!toPointer) {
                if (done != null) done.onDone(true, "", totalMoved);
                return;
            }
            final int onCursor = pickupMergedToCursor(mc, identityKey, want);
            if (done != null) done.onDone(onCursor > 0, onCursor > 0 ? "" : "pickup_failed", totalMoved);
        };
        step[0].run();
        return true;
    }

    private static boolean takeSlots(ContainerRecord rec, int[] slots, String identityKey, String itemId,
                                     int limit, Done done) {
        if (rec == null || slots == null || slots.length == 0 || limit <= 0) {
            fail(done, "invalid_amount");
            return false;
        }
        if (InteractionEngine.isBusy()) {
            fail(done, "busy");
            return false;
        }
        final TakeSlotsTask task = new TakeSlotsTask(slots, identityKey, limit);
        if (!request(rec, task, (success, reason, moved) -> {

            if (success && !task.refreshed) ContainerDatabase.applyTake(rec.x, rec.y, rec.z, identityKey, moved);
            if (done != null) done.onDone(success, reason, moved);
        })) {
            fail(done, "unreachable");
            return false;
        }
        return true;
    }

    public static boolean storeInventoryCount(int invIndex, int amount, Done done) {
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || invIndex < 0 || invIndex > 35 || amount <= 0) {
            fail(done, "invalid_slot");
            return false;
        }
        if (PointerModel.active() || InteractionEngine.isBusy()) {
            fail(done, PointerModel.active() ? "pointer_busy" : "busy");
            return false;
        }
        final ItemStack stack = mc.player.getInventory().getItem(invIndex);
        if (stack.isEmpty()) {
            fail(done, "empty");
            return false;
        }
        final String key = StackIds.identityKey(stack);
        final int take = Math.min(amount, stack.getCount());
        for (ContainerRecord rec : ContainerTargets.nearby(mc)) {
            if (ContainerTargets.capacity(rec, key, stack.getMaxStackSize(), true) < take) continue;
            final StoreTask task = new StoreTask(rec, invIndex, key, StackIds.itemId(stack), take, false);
            return request(rec, task, cb(done));
        }
        fail(done, "no_space");
        return false;
    }

    public static boolean storePointerMerged(TerminalEntry entry, boolean one, Done done) {
        final Minecraft mc = Minecraft.getInstance();
        if (!PointerModel.active()) {
            fail(done, "pointer_empty");
            return false;
        }
        if (entry == null) {
            fail(done, "no_target");
            return false;
        }
        final ItemStack stack = PointerModel.stack(mc);
        if (stack.isEmpty()) {
            fail(done, "pointer_empty");
            return false;
        }
        final String key = StackIds.identityKey(stack);
        final int maxStack = stack.getMaxStackSize();
        final int amount = one ? 1 : stack.getCount();
        final List<TerminalEntry.Source> sources = new ArrayList<>();
        for (TerminalEntry.Source s : entry.sources) {
            if (s.record != null && s.reachable) sources.add(s);
        }
        sources.sort(java.util.Comparator.comparingDouble(s -> s.distance));
        final List<ContainerRecord> chosen = new ArrayList<>();
        final List<Integer> caps = new ArrayList<>();
        int left = amount;
        for (TerminalEntry.Source s : sources) {
            if (left <= 0) break;
            final int cap = ContainerTargets.capacity(s.record, key, maxStack, true);
            if (cap <= 0) continue;
            final int take = Math.min(left, cap);
            chosen.add(s.record);
            caps.add(take);
            left -= take;
        }
        if (left > 0) {

            fail(done, "no_space");
            return false;
        }
        final int total = chosen.size();
        final int[] finished = {0};
        final int[] moved = {0};
        for (int i = 0; i < total; i++) {
            final ContainerRecord rec = chosen.get(i);
            final int take = caps.get(i);
            final StoreTask task = new StoreTask(rec, -1, key, StackIds.itemId(stack), take, true);
            if (!requestQueued(rec, task, (success, reason, m) -> {
                moved[0] += m;
                finished[0]++;
                if (finished[0] >= total && done != null) done.onDone(moved[0] > 0, moved[0] > 0 ? "" : reason, moved[0]);
            })) {
                finished[0]++;
                if (finished[0] >= total && done != null) done.onDone(moved[0] > 0, "unreachable", moved[0]);
            }
        }
        return true;
    }

    public static boolean storePointerToNearby(boolean one, Done done) {
        final Minecraft mc = Minecraft.getInstance();
        if (!PointerModel.active()) {
            fail(done, "pointer_empty");
            return false;
        }
        final ItemStack stack = PointerModel.stack(mc);
        final String key = StackIds.identityKey(stack);
        final int maxStack = stack.getMaxStackSize();
        final int amount = one ? 1 : stack.getCount();
        final List<ContainerRecord> chosen = new ArrayList<>();
        final List<Integer> caps = new ArrayList<>();
        int left = amount;
        for (ContainerRecord rec : ContainerTargets.nearby(mc)) {
            if (rec.nested) continue;
            final int cap = ContainerTargets.capacity(rec, key, maxStack, true);
            if (cap <= 0) continue;
            final int take = Math.min(left, cap);
            chosen.add(rec);
            caps.add(take);
            left -= take;
            if (left <= 0) break;
        }
        if (left > 0) {
            fail(done, "no_space");
            return false;
        }
        final int[] finished = {0};
        final int[] failed = {0};
        final int[] moved = {0};
        for (int i = 0; i < chosen.size(); i++) {
            final ContainerRecord rec = chosen.get(i);
            final StoreTask task = new StoreTask(rec, -1, key, StackIds.itemId(stack), caps.get(i), true);
            if (!requestQueued(rec, task, (success, reason, m) -> {
                moved[0] += m;
                if (!success) failed[0]++;
                finished[0]++;
                if (finished[0] >= chosen.size() && done != null) {
                    done.onDone(failed[0] == 0 && moved[0] > 0, failed[0] == 0 ? "" : reason, moved[0]);
                }
            })) {
                failed[0]++;
                finished[0]++;
            }
        }
        if (failed[0] >= chosen.size()) {
            fail(done, "unreachable");
            return false;
        }
        return true;
    }

    public static boolean storePointerExact(TerminalEntry entry, int amount, Done done) {
        final Minecraft mc = Minecraft.getInstance();
        if (!PointerModel.active() || entry == null || amount <= 0) {
            fail(done, "invalid_amount");
            return false;
        }
        final ItemStack stack = PointerModel.stack(mc);
        final String key = StackIds.identityKey(stack);
        final List<TerminalEntry.Source> sources = new ArrayList<>();
        for (TerminalEntry.Source s : entry.sources) {
            if (s.record != null && s.reachable && !s.record.nested) sources.add(s);
        }
        sources.sort(java.util.Comparator.comparingDouble(s -> s.distance));
        final List<ContainerRecord> chosen = new ArrayList<>();
        final List<Integer> caps = new ArrayList<>();
        int left = amount;
        for (TerminalEntry.Source s : sources) {
            if (left <= 0) break;
            final int cap = ContainerTargets.capacity(s.record, key, stack.getMaxStackSize(), true);
            if (cap <= 0) continue;
            final int take = Math.min(left, cap);
            chosen.add(s.record);
            caps.add(take);
            left -= take;
        }
        if (left > 0) {
            fail(done, "no_space");
            return false;
        }
        final int[] finished = {0};
        final int[] failed = {0};
        final int[] moved = {0};
        for (int i = 0; i < chosen.size(); i++) {
            final ContainerRecord rec = chosen.get(i);
            final StoreTask task = new StoreTask(rec, -1, key, StackIds.itemId(stack), caps.get(i), true);
            if (!requestQueued(rec, task, (success, reason, m) -> {
                moved[0] += m;
                if (!success) failed[0]++;
                finished[0]++;
                if (finished[0] >= chosen.size() && done != null) {
                    done.onDone(failed[0] == 0 && moved[0] > 0, failed[0] == 0 ? "" : reason, moved[0]);
                }
            })) {
                failed[0]++;
                finished[0]++;
            }
        }
        if (failed[0] >= chosen.size()) {
            fail(done, "unreachable");
            return false;
        }
        return true;
    }

    private static int pickupMergedToCursor(Minecraft mc, String identityKey, int want) {
        if (mc == null || mc.player == null) return 0;
        final AbstractContainerMenu menu = mc.player.containerMenu;
        if (menu == null || !menu.getCarried().isEmpty()) return 0;
        int slot = -1;
        for (int inv = 0; inv < 36; inv++) {
            final int s = MenuSlots.menuSlotForInv(menu, inv);
            if (s < 0) continue;
            final ItemStack st = menu.slots.get(s).getItem();
            if (!st.isEmpty() && identityKey.equals(StackIds.identityKey(st))) { slot = s; break; }
        }
        if (slot < 0) return 0;
        InventoryOps.click(mc, menu, slot, 0);
        if (menu.getCarried().isEmpty() || !identityKey.equals(StackIds.identityKey(menu.getCarried()))) return 0;
        final int afterFirst = menu.getCarried().getCount();
        if (afterFirst >= want) return afterFirst;
        try {

            mc.gameMode.handleInventoryMouseClick(menu.containerId, slot, 0, ClickType.PICKUP_ALL, mc.player);
        } catch (Throwable t) {
            XutLog.warn("pickup_all failed: " + t);
        }
        final ItemStack carried = menu.getCarried();
        return carried.isEmpty() ? 0 : carried.getCount();
    }

    private static void refreshSources(Minecraft mc, TerminalEntry entry) {
        if (mc == null || entry == null) return;
        final List<ContainerRecord> records = new ArrayList<>();
        for (TerminalEntry.Source s : entry.sources) {
            if (s.record == null || s.record.nested) continue;
            if (!records.contains(s.record)) records.add(s.record);
        }
        ContainerRescanService.rescanAll(records);
    }

    public static boolean quickStack(Done done) {
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null || PointerModel.active()) {
            fail(done, PointerModel.active() ? "pointer_busy" : "no_player");
            return false;
        }
        if (InteractionEngine.isBusy()) {
            fail(done, "busy");
            return false;
        }
        final List<ContainerRecord> targets = new ArrayList<>();
        for (ContainerRecord rec : ContainerTargets.nearby(mc)) {
            if (QuickStackBatch.hasPossibleMatch(mc, rec, -1)) targets.add(rec);
        }
        return submitQuickStack(targets, -1, done);
    }

    public static boolean quickStackSlot(int invIndex, Done done) {
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null || PointerModel.active()) {
            fail(done, PointerModel.active() ? "pointer_busy" : "no_player");
            return false;
        }
        if (invIndex < 9 || invIndex > 35) {
            fail(done, "hotbar_skipped");
            return false;
        }
        if (InteractionEngine.isBusy()) {
            fail(done, "busy");
            return false;
        }
        final List<ContainerRecord> targets = new ArrayList<>();
        for (ContainerRecord rec : ContainerTargets.nearby(mc)) {
            if (QuickStackBatch.hasPossibleMatch(mc, rec, invIndex)) targets.add(rec);
        }
        return submitQuickStack(targets, invIndex, done);
    }

    public static boolean quickStackIndices(Collection<Integer> invIndices, Done done) {
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null || PointerModel.active()) {
            fail(done, PointerModel.active() ? "pointer_busy" : "no_player");
            return false;
        }
        if (InteractionEngine.isBusy()) {
            fail(done, "busy");
            return false;
        }
        final LinkedHashSet<Integer> selected = new LinkedHashSet<>();
        if (invIndices != null) {
            for (Integer i : invIndices) {
                if (i != null && i >= 9 && i <= 35) selected.add(i);
            }
        }
        if (selected.isEmpty()) {
            fail(done, "empty");
            return false;
        }
        final List<Integer> slots = new ArrayList<>(selected);
        final List<ContainerRecord> targets = new ArrayList<>();
        for (ContainerRecord rec : ContainerTargets.nearby(mc)) {
            if (QuickStackBatch.hasPossibleMatchAny(mc, rec, slots)) targets.add(rec);
        }
        if (targets.isEmpty()) {
            fail(done, "no_match");
            return false;
        }
        final int total = targets.size();
        final int[] finished = {0};
        final int[] moved = {0};
        final boolean[] failed = {false};
        for (ContainerRecord rec : targets) {
            final QuickStackTask task = new QuickStackTask(rec, slots);
            if (!requestQueued(rec, task, (success, reason, m) -> {
                moved[0] += m;
                if (!success) failed[0] = true;
                finished[0]++;
                if (finished[0] >= total && done != null) done.onDone(!failed[0], failed[0] ? "partial" : "", moved[0]);
            })) {
                finished[0]++;
                failed[0] = true;
                if (finished[0] >= total && done != null) done.onDone(false, "unreachable", moved[0]);
            }
        }
        return true;
    }

    private static boolean submitQuickStack(List<ContainerRecord> targets, int onlyInv, Done done) {
        if (targets.isEmpty()) {
            fail(done, "no_match");
            return false;
        }
        final int total = targets.size();
        final int[] finished = {0};
        final int[] moved = {0};
        final boolean[] failed = {false};
        for (ContainerRecord rec : targets) {
            final QuickStackTask task = new QuickStackTask(rec, onlyInv);
            if (!requestQueued(rec, task, (success, reason, m) -> {
                moved[0] += m;
                if (!success) failed[0] = true;
                finished[0]++;
                if (finished[0] >= total && done != null) done.onDone(!failed[0], failed[0] ? "partial" : "", moved[0]);
            })) {
                finished[0]++;
                failed[0] = true;
                if (finished[0] >= total && done != null) done.onDone(false, "unreachable", moved[0]);
            }
        }
        return true;
    }

    private static boolean request(ContainerRecord rec, InteractionEngine.Task task, InteractionEngine.Callback cb) {
        if (InteractionEngine.isBusy()) return false;
        return requestQueued(rec, task, cb);
    }

    private static boolean requestQueued(ContainerRecord rec, InteractionEngine.Task task, InteractionEngine.Callback cb) {
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null || rec == null) return false;
        if (!ContainerTargets.reachable(mc, rec)) return false;
        final BlockPos pos = new BlockPos(rec.x, rec.y, rec.z).immutable();
        return InteractionEngine.submit(new InteractionEngine.Request(pos, StealthBackend.blockUseOpener(pos), task, cb));
    }

    private static InteractionEngine.Callback cb(Done done) {
        return (success, reason, moved) -> {
            if (done != null) done.onDone(success, reason, moved);
        };
    }

    private static void fail(Done done, String reason) {
        if (done != null) done.onDone(false, reason, 0);
    }

    static boolean boxTakeRequest(ContainerRecord boxRecord, int boxInv, int preferredInnerSlot,
                                  String identityKey, String itemId, int mode, int exact, boolean toPointer,
                                  InteractionEngine.Callback callback) {
        if (boxRecord == null || boxInv < 0) return false;
        final TakeTask task = new TakeTask(boxRecord, preferredInnerSlot, identityKey, itemId, mode, exact, toPointer);
        return boxRequest(boxInv, task, callback);
    }

    static boolean boxStoreRequest(ContainerRecord boxRecord, int boxInv, String identityKey, String itemId,
                                   int amount, boolean fromCursor, InteractionEngine.Callback callback) {
        if (boxRecord == null || boxInv < 0) return false;
        final StoreTask task = new StoreTask(boxRecord, -1, identityKey, itemId, amount, fromCursor);
        return boxRequest(boxInv, task, callback);
    }

    private static boolean boxRequest(int boxInv, InteractionEngine.Task task, InteractionEngine.Callback callback) {
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return false;
        final Runnable opener = () -> {
            if (!QuickShulkerService.openInventoryIndex(mc, boxInv)) {
                throw new IllegalStateException("qs_open_failed");
            }
        };
        return InteractionEngine.submit(new InteractionEngine.Request(null, opener, task, callback, false, null, false));
    }

    private static ItemStack findInventoryStack(Minecraft mc, String identityKey, int minCount) {
        ItemStack best = null;
        for (int inv = 0; inv < 36; inv++) {
            final ItemStack s = mc.player.getInventory().getItem(inv);
            if (s.isEmpty() || !identityKey.equals(StackIds.identityKey(s))) continue;
            if (s.getCount() >= minCount) return s;
            if (best == null || s.getCount() > best.getCount()) best = s;
        }
        return best;
    }

    private static int inventoryIndex(Minecraft mc, ItemStack target) {
        for (int inv = 0; inv < 36; inv++) {
            if (mc.player.getInventory().getItem(inv) == target) return inv;
        }
        return -1;
    }

    private static List<Integer> containerSlotsList(Minecraft mc, AbstractContainerMenu menu, BlockPos pos) {
        final List<Integer> out = new ArrayList<>();
        for (int i : MenuSlots.storageSlots(mc, menu)) {
            if (CraftGridModel.isBoundSlotAt(pos, i)) continue;
            out.add(i);
        }
        return out;
    }

    private static List<Integer> playerSlots(Minecraft mc, int excludeInv, boolean includeHotbar) {
        final List<Integer> out = new ArrayList<>();
        final boolean reverse = UniTermConfig.flag("terminal.reverse_take_order");
        final List<Integer> order = new ArrayList<>();
        if (reverse) {
            if (includeHotbar) for (int inv = 8; inv >= 0; inv--) order.add(inv);
            for (int inv = 35; inv >= 9; inv--) order.add(inv);
        } else {
            for (int inv = 9; inv <= 35; inv++) order.add(inv);
            if (includeHotbar) for (int inv = 0; inv <= 8; inv++) order.add(inv);
        }
        for (int inv : order) {
            if (inv == excludeInv || inv == CarryHandoff.parkedInv()) continue;
            final int slot = MenuSlots.menuSlotForInv(mc.player.containerMenu, inv);
            if (slot >= 0) out.add(slot);
        }
        return out;
    }

    private static boolean favorite(Minecraft mc, int invIndex) {
        final ItemStack s = mc.player.getInventory().getItem(invIndex);
        return !s.isEmpty() && UniTermConfig.list("favorites.items").contains(StackIds.itemId(s));
    }

    private static final class TakeTask implements InteractionEngine.Task {
        private final ContainerRecord record;
        private final int preferredSlot;
        private final String identityKey;
        private final String itemId;
        private final int mode;
        private final int exact;
        private final boolean toPointer;

        TakeTask(ContainerRecord record, int preferredSlot, String identityKey, String itemId, int mode, int exact, boolean toPointer) {
            this.record = record;
            this.preferredSlot = preferredSlot;
            this.identityKey = identityKey;
            this.itemId = itemId;
            this.mode = mode;
            this.exact = exact;
            this.toPointer = toPointer;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            final List<Integer> dests = containerSlotsList(mc, menu, s.target());
            if (dests.isEmpty()) {
                s.fail("menu_too_small");
                return;
            }
            int source = -1;
            if (preferredSlot >= 0 && dests.contains(preferredSlot)) {
                final ItemStack st = menu.slots.get(preferredSlot).getItem();
                if (!st.isEmpty() && identityKey.equals(StackIds.identityKey(st))) source = preferredSlot;
            }
            if (source < 0) {
                for (int i : dests) {
                    final ItemStack st = menu.slots.get(i).getItem();
                    if (!st.isEmpty() && identityKey.equals(StackIds.identityKey(st))
                            && (mode != EXACT || st.getCount() >= exact)) {
                        source = i;
                        break;
                    }
                }
            }
            if (source < 0) {
                s.fail("item_missing");
                return;
            }
            final ItemStack srcStack = menu.slots.get(source).getItem();

            final int want = mode == WHOLE ? srcStack.getCount() : (mode == HALF ? (srcStack.getCount() + 1) / 2 : Math.min(exact, srcStack.getCount()));
            if (want <= 0) {
                s.fail("insufficient");
                return;
            }
            boolean ok;
            if (toPointer) {

                if (!CarryHandoff.hasEmptyInventorySlot(mc, menu)) {
                    s.fail("no_space");
                    return;
                }
                ok = InventoryOps.takeExactToCursor(mc, menu, source, want)
                        && PointerModel.count(mc) == want;
                if (ok) s.returnCursor();
            } else {
                ok = InventoryOps.moveExactToSlots(mc, menu, source, playerSlots(mc, -1, true), want);
            }
            if (!ok) {
                s.fail("move_failed");
                return;
            }
            recordMenu(mc, menu, s.target(), "xuniterm:take");
            s.complete(true, "", want);
        }
    }

    private static final class TakeSlotsTask implements InteractionEngine.Task {
        private final int[] slots;
        private final String identityKey;
        private final int limit;
        boolean refreshed;

        TakeSlotsTask(int[] slots, String identityKey, int limit) {
            this.slots = slots;
            this.identityKey = identityKey;
            this.limit = limit;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            final List<Integer> srcs = containerSlotsList(mc, menu, s.target());
            final List<Integer> dests = playerSlots(mc, -1, true);
            if (dests.isEmpty()) {
                s.fail("no_space");
                return;
            }
            int moved = 0;
            for (int slot : slots) {
                if (moved >= limit) break;
                if (slot < 0 || slot >= menu.slots.size() || !srcs.contains(slot)) continue;
                final ItemStack st = menu.slots.get(slot).getItem();
                if (st.isEmpty() || !identityKey.equals(StackIds.identityKey(st))) continue;
                final int want = Math.min(limit - moved, st.getCount());
                if (want <= 0) break;
                if (!InventoryOps.moveExactToSlots(mc, menu, slot, dests, want)) break;
                moved += want;
            }
            if (moved <= 0) {
                s.fail("move_failed");
                return;
            }
            refreshed = recordMenu(mc, menu, s.target(), "xuniterm:take_slots") != null;
            s.complete(true, "", moved);
        }
    }

    private static final class StoreTask implements InteractionEngine.Task {
        private final ContainerRecord record;
        private final int sourceInv;
        private final boolean fromCursor;
        private final String identityKey;
        private final String itemId;
        private final int amount;
        private final int preferredDest;

        private final int[] preferredDestOut;

        StoreTask(ContainerRecord record, int sourceInv, String identityKey, String itemId, int amount, boolean fromCursor) {
            this(record, sourceInv, identityKey, itemId, amount, fromCursor, -1, null);
        }

        StoreTask(ContainerRecord record, int sourceInv, String identityKey, String itemId, int amount,
                  boolean fromCursor, int preferredDest) {
            this(record, sourceInv, identityKey, itemId, amount, fromCursor, preferredDest, null);
        }

        StoreTask(ContainerRecord record, int sourceInv, String identityKey, String itemId, int amount,
                  boolean fromCursor, int preferredDest, int[] preferredDestOut) {
            this.record = record;
            this.sourceInv = sourceInv;
            this.fromCursor = fromCursor;
            this.identityKey = identityKey;
            this.itemId = itemId;
            this.amount = amount;
            this.preferredDest = preferredDest;
            this.preferredDestOut = preferredDestOut;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            final int source = fromCursor ? -1 : s.slotForInv(sourceInv);
            if (!fromCursor && source < 0) {
                s.fail("source_missing");
                return;
            }
            final ItemStack srcStack;
            if (fromCursor) {

                if (menu.getCarried().isEmpty() && !CarryHandoff.pickParkedToCursor(s)) {
                    s.fail("item_missing");
                    return;
                }
                srcStack = menu.getCarried();
            } else {
                srcStack = menu.slots.get(source).getItem();
            }
            if (srcStack.isEmpty() || !identityKey.equals(StackIds.identityKey(srcStack))) {
                s.fail("item_missing");
                return;
            }
            if (srcStack.getCount() < amount) {
                s.fail("insufficient");
                return;
            }
            List<Integer> dests;
            int finalAmount = amount;
            if (preferredDest >= 0) {
                final List<Integer> storage = MenuSlots.storageSlots(mc, menu);
                if (storage.isEmpty()) {
                    s.fail("dest_missing");
                    return;
                }
                int dst = storage.contains(preferredDest) ? preferredDest : -1;

                if (dst < 0 || InventoryOps.capacity(menu, dst, identityKey, srcStack.getMaxStackSize(), true) <= 0) {
                    dst = -1;
                    for (int d : storage) {
                        if (InventoryOps.capacity(menu, d, identityKey, srcStack.getMaxStackSize(), true) > 0) {
                            dst = d;
                            break;
                        }
                    }
                }
                if (dst < 0) {
                    s.fail("no_space");
                    return;
                }
                finalAmount = Math.min(finalAmount, InventoryOps.capacity(menu, dst, identityKey, srcStack.getMaxStackSize(), true));
                if (finalAmount <= 0) {
                    s.fail("no_space");
                    return;
                }
                if (preferredDestOut != null) preferredDestOut[0] = dst;
                dests = List.of(dst);
            } else {
                dests = containerSlotsList(mc, menu, s.target());
            }
            if (InventoryOps.totalCapacity(menu, dests, identityKey, srcStack.getMaxStackSize(), true) < finalAmount) {
                s.fail("no_space");
                return;
            }
            final boolean ok;
            if (fromCursor) {
                ok = placeFromCursor(mc, menu, dests, identityKey, srcStack.getMaxStackSize(), finalAmount);
            } else if (finalAmount == 1) {
                int dest = -1;
                for (int d : dests) {
                    if (InventoryOps.capacity(menu, d, identityKey, srcStack.getMaxStackSize(), true) > 0) {
                        dest = d;
                        break;
                    }
                }
                ok = dest >= 0 && InventoryOps.placeOne(mc, menu, source, dest);
            } else {
                ok = InventoryOps.moveExactToSlots(mc, menu, source, dests, finalAmount);
            }
            if (!ok) {
                s.fail("move_failed");
                return;
            }
            recordMenu(mc, menu, s.target(), "xuniterm:store");
            s.complete(true, "", finalAmount);
        }
    }

    private static final class DepositAllTask implements InteractionEngine.Task {
        private final ContainerRecord record;

        DepositAllTask(ContainerRecord record) {
            this.record = record;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            final List<Integer> dests = containerSlotsList(mc, menu, s.target());
            if (dests.isEmpty()) {
                s.fail("menu_too_small");
                return;
            }
            int moved = 0;
            for (int inv = 9; inv <= 35; inv++) {
                if (favorite(mc, inv)) continue;
                final int slot = s.slotForInv(inv);
                if (slot < 0) continue;
                final ItemStack stack = menu.slots.get(slot).getItem();
                if (stack.isEmpty()) continue;
                moved += InventoryOps.deposit(menu, mc, slot, dests, StackIds.identityKey(stack), stack.getMaxStackSize(), true);
            }
            recordMenu(mc, menu, s.target(), "xuniterm:deposit");
            if (moved == 0) {
                s.fail("nothing_to_deposit");
                return;
            }
            s.complete(true, "", moved);
        }
    }

    private static final class TakeAllTask implements InteractionEngine.Task {
        private final ContainerRecord record;

        TakeAllTask(ContainerRecord record) {
            this.record = record;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            final List<Integer> dests = containerSlotsList(mc, menu, s.target());
            final int containerCount = dests.size();
            final List<Integer> invDests = playerSlots(mc, -1, true);
            if (containerCount <= 0 || invDests.isEmpty()) {
                s.fail("menu_too_small");
                return;
            }
            final Map<String, Integer> counts = new LinkedHashMap<>();
            final Map<String, Integer> maxStacks = new LinkedHashMap<>();
            for (int i : dests) {
                final ItemStack stack = menu.slots.get(i).getItem();
                if (stack.isEmpty()) continue;
                final String key = StackIds.identityKey(stack);
                counts.merge(key, stack.getCount(), Integer::sum);
                maxStacks.put(key, Math.max(maxStacks.getOrDefault(key, 1), stack.getMaxStackSize()));
            }
            if (counts.isEmpty()) {
                s.fail("empty");
                return;
            }
            int emptySlots = 0;
            final Map<String, Integer> sameFree = new LinkedHashMap<>();
            for (int d : invDests) {
                final ItemStack stack = menu.slots.get(d).getItem();
                if (stack.isEmpty()) {
                    emptySlots++;
                } else {
                    final String key = StackIds.identityKey(stack);
                    if (counts.containsKey(key)) {
                        sameFree.merge(key, Math.max(0, stack.getMaxStackSize() - stack.getCount()), Integer::sum);
                    }
                }
            }
            int needed = 0;
            for (Map.Entry<String, Integer> e : counts.entrySet()) {
                final int remaining = Math.max(0, e.getValue() - sameFree.getOrDefault(e.getKey(), 0));
                final int max = Math.max(1, maxStacks.getOrDefault(e.getKey(), 64));
                needed += (remaining + max - 1) / max;
            }
            if (needed > emptySlots) {
                s.fail("no_space");
                return;
            }
            int moved = 0;
            for (int i : dests) {
                final ItemStack stack = menu.slots.get(i).getItem();
                if (stack.isEmpty()) continue;
                moved += InventoryOps.deposit(menu, mc, i, invDests, StackIds.identityKey(stack), stack.getMaxStackSize(), true);
            }
            recordMenu(mc, menu, s.target(), "xuniterm:take_all");
            s.complete(true, "", moved);
        }
    }

    private static final class QuickStackTask implements InteractionEngine.Task {
        private final ContainerRecord record;
        private final List<Integer> onlySlots;
        private final boolean allowEmpty;

        QuickStackTask(ContainerRecord record, int onlyInv) {
            this(record, onlyInv >= 0 ? List.of(onlyInv) : null);
        }

        QuickStackTask(ContainerRecord record, List<Integer> onlySlots) {
            this(record, onlySlots, false);
        }

        QuickStackTask(ContainerRecord record, List<Integer> onlySlots, boolean allowEmpty) {
            this.record = record;
            this.onlySlots = onlySlots == null ? null : List.copyOf(onlySlots);
            this.allowEmpty = allowEmpty;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            final List<Integer> dests = containerSlotsList(mc, menu, s.target());
            int moved = 0;
            final List<Integer> indices = onlySlots != null ? onlySlots : java.util.stream.IntStream.rangeClosed(0, 35).boxed().toList();
            for (int inv : indices) {
                if (inv < 0 || inv > 35) continue;
                if (favorite(mc, inv)) continue;
                final int slot = s.slotForInv(inv);
                if (slot < 0) continue;
                final ItemStack stack = menu.slots.get(slot).getItem();
                if (stack.isEmpty()) continue;
                moved += InventoryOps.deposit(menu, mc, slot, dests, StackIds.identityKey(stack), stack.getMaxStackSize(), allowEmpty);
            }
            if (moved > 0) recordMenu(mc, menu, s.target(), "xuniterm:quick_stack");
            s.complete(true, "", moved);
        }
    }

    private static boolean placeFromCursor(Minecraft mc, AbstractContainerMenu menu, List<Integer> dests,
                                           String key, int maxStack, int amount) {
        final int before = PointerModel.count(mc);
        if (before < amount) return false;
        if (before == amount) {
            InventoryOps.placeCursor(menu, mc, dests, key, maxStack, true);
        } else {
            int remaining = amount;
            for (int dest : dests) {
                if (remaining <= 0) break;
                final int cap = InventoryOps.capacity(menu, dest, key, maxStack, true);
                if (cap <= 0) continue;
                final int n = Math.min(remaining, cap);
                for (int i = 0; i < n && PointerModel.count(mc) > before - amount; i++) {
                    InventoryOps.click(mc, menu, dest, 1);
                }
                remaining -= n;
            }
        }
        return PointerModel.count(mc) == before - amount;
    }

    private static ContainerRecord recordMenu(Minecraft mc, AbstractContainerMenu menu, BlockPos pos, String source) {
        try {
            return ContainerRecorder.recordMenu(mc, menu, pos, source);
        } catch (Throwable t) {
            XutLog.warn("record after transfer failed: " + t);
            return null;
        }
    }

    static final class QuickStackBatch {
        private QuickStackBatch() {}

        static boolean hasPossibleMatchAny(Minecraft mc, ContainerRecord rec, java.util.Collection<Integer> invs) {
            if (mc == null || mc.player == null || rec == null || invs == null) return false;
            for (int inv : invs) {
                if (hasPossibleMatch(mc, rec, inv)) return true;
            }
            return false;
        }

        static boolean hasPossibleMatch(Minecraft mc, ContainerRecord rec, int onlyInv) {
            if (mc == null || mc.player == null || rec == null) return false;
            final int start = onlyInv >= 0 ? onlyInv : 9;
            final int end = onlyInv >= 0 ? onlyInv : 35;
            for (int inv = start; inv <= end; inv++) {
                final ItemStack s = mc.player.getInventory().getItem(inv);
                if (s.isEmpty()) continue;
                if (onlyInv < 0 && favorite(mc, inv)) continue;
                final String key = StackIds.identityKey(s);
                if (ContainerTargets.capacity(rec, key, s.getMaxStackSize(), false) > 0) return true;
            }
            return false;
        }

        static boolean hasPossibleSpace(Minecraft mc, ContainerRecord rec, java.util.Collection<Integer> invs) {
            if (mc == null || mc.player == null || rec == null || invs == null) return false;
            for (int inv : invs) {
                if (inv < 0 || inv > 35) continue;
                if (favorite(mc, inv)) continue;
                final ItemStack s = mc.player.getInventory().getItem(inv);
                if (s.isEmpty()) continue;
                if (ContainerTargets.capacity(rec, StackIds.identityKey(s), s.getMaxStackSize(), true) > 0) return true;
            }
            return false;
        }
    }
}
