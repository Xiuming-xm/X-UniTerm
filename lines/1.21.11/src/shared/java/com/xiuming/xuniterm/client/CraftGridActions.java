package com.xiuming.xuniterm.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;

public final class CraftGridActions {
    private static int directTransfers;
    private static int playerCraftOps;

    public static int directTransferCount() { return directTransfers; }
    public static int playerCraftOpCount() { return playerCraftOps; }

    public static boolean clearPlayerCraft(Minecraft mc, Done done) {
        if (mc == null || mc.player == null || mc.player.inventoryMenu == null) {
            if (done != null) done.onDone(false, "no_player_craft", 0);
            return false;
        }

        InteractionEngine.releaseReusableMenu(mc);
        if (mc.player.containerMenu != mc.player.inventoryMenu) {
            if (done != null) done.onDone(false, "no_player_craft", 0);
            return false;
        }
        return submitPlayerCraft(mc, new PlayerCraftCollectTask(List.of(new int[] {1}, new int[] {2},
                new int[] {3}, new int[] {4}), List.of("", "", "", "")), (ok, reason, moved) -> {
            if (done != null) done.onDone(ok, reason, moved);
        });
    }

    public static boolean testClearPlayerCraft(Minecraft mc, Done done) {
        return clearPlayerCraft(mc, done);
    }

    private CraftGridActions() {}

    public interface Done {
        void onDone(boolean success, String reason, int moved);
    }

    private static void fail(Done done, String reason) {
        if (done != null) done.onDone(false, reason, 0);
    }

    private static boolean submitPlayerCraft(Minecraft mc, InteractionEngine.Task task,
                                             InteractionEngine.Callback cb) {
        if (mc == null || mc.player == null || mc.player.inventoryMenu == null) return false;

        InteractionEngine.releaseReusableMenu(mc);
        if (mc.player.containerMenu != mc.player.inventoryMenu) return false;
        playerCraftOps++;
        return InteractionEngine.submit(new InteractionEngine.Request(null, null, task, cb, false, null, false));
    }

    public static CraftGridModel.Target ensureBinding(Minecraft mc, int row, int col, String identityKey) {
        if (mc == null || mc.player == null) return null;
        CraftGridModel.refresh(mc);
        return CraftGridModel.findPlacement(mc, row, col, identityKey == null ? "" : identityKey);
    }

    public static boolean placeFromInventory(Minecraft mc, int row, int col, int invIndex, int amount, Done done) {
        if (mc == null || mc.player == null || invIndex < 0 || invIndex > 35 || amount <= 0) {
            fail(done, "invalid_slot");
            return false;
        }
        if (PointerModel.active() || InteractionEngine.isBusy()) {
            fail(done, PointerModel.active() ? "pointer_busy" : "busy");
            return false;
        }
        final ItemStack src = mc.player.getInventory().getItem(invIndex);
        if (src.isEmpty()) {
            fail(done, "empty");
            return false;
        }
        final String key = StackIds.identityKey(src);
        final int max = src.getMaxStackSize();
        final CraftGridModel.Target target = ensureBinding(mc, row, col, key);
        if (target == null) {
            fail(done, "no_space");
            return false;
        }
        final CraftGridModel.Cell existing = CraftGridModel.resolve(mc, row, col);
        if (existing != null && !key.equals(existing.identityKey())) {
            fail(done, "occupied");
            return false;
        }
        final int cap = existing == null ? Math.max(1, max) : Math.max(0, existing.maxStack() - existing.count());
        final int finalAmount = Math.min(Math.min(amount, src.getCount()), cap);
        if (finalAmount <= 0) {
            fail(done, "no_space");
            return false;
        }
        final boolean playerCraft = target.playerCraft();
        if (playerCraft) CraftGridModel.bindPlayerCraft(row, col);
        else CraftGridModel.bind(row, col, target.record.key(), target.slot);
        CraftGridModel.markPending(row, col);
        final int[] resolved = { target.slot };
        final InteractionEngine.Callback cb = (ok, reason, moved) -> {
            if (ok && !playerCraft && resolved[0] != target.slot) {
                CraftGridModel.bind(row, col, target.record.key(), resolved[0]);
            }
            CraftGridModel.clearPending(row, col);
            if (!ok) {
                CraftGridModel.refresh(mc);
                fail(done, reason);
            } else if (done != null) {
                done.onDone(true, "", moved);
            }
        };
        final boolean started = playerCraft
                ? submitPlayerCraft(mc, new PlayerCraftPlaceTask(target.slot, invIndex, key, finalAmount), cb)
                : TerminalActions.storeInvToSlot(target.record, target.slot, invIndex, false,
                        key, StackIds.itemId(src), finalAmount,
                        (ok, reason, moved) -> cb.onDone(ok, reason, moved), resolved);
        if (!started) {
            CraftGridModel.clearPending(row, col);
            CraftGridModel.refresh(mc);
            fail(done, "unreachable");
        }
        return started;
    }

    public static boolean placeFromCursor(Minecraft mc, int row, int col, boolean one, Done done) {
        if (mc == null || mc.player == null || !PointerModel.active() || InteractionEngine.isBusy()) {
            fail(done, "pointer_empty");
            return false;
        }
        final ItemStack cursor = PointerModel.stack(mc);
        final String key = StackIds.identityKey(cursor);
        final int amount = one ? 1 : cursor.getCount();
        final CraftGridModel.Cell existing = CraftGridModel.resolve(mc, row, col);
        if (existing != null && !key.equals(existing.identityKey())) {
            fail(done, "occupied");
            return false;
        }
        final int cap = existing == null ? Math.max(1, cursor.getMaxStackSize())
                : Math.max(0, existing.maxStack() - existing.count());
        final int finalAmount = Math.min(amount, cap);
        if (finalAmount <= 0) {
            fail(done, "no_space");
            return false;
        }
        final CraftGridModel.Target target = ensureBinding(mc, row, col, key);
        if (target == null) {
            fail(done, "no_space");
            return false;
        }
        final boolean playerCraft = target.playerCraft();
        if (playerCraft) CraftGridModel.bindPlayerCraft(row, col);
        else CraftGridModel.bind(row, col, target.record.key(), target.slot);
        CraftGridModel.markPending(row, col);
        final int[] resolved = { target.slot };
        final InteractionEngine.Callback cb = (ok, reason, moved) -> {
            if (ok && !playerCraft && resolved[0] != target.slot) {
                CraftGridModel.bind(row, col, target.record.key(), resolved[0]);
            }
            CraftGridModel.clearPending(row, col);
            if (!ok) {
                CraftGridModel.refresh(mc);
                fail(done, reason);
            } else if (done != null) {
                done.onDone(true, "", moved);
            }
        };
        final boolean started = playerCraft
                ? submitPlayerCraft(mc, new PlayerCraftCursorPlaceTask(target.slot, key, finalAmount), cb)
                : TerminalActions.storeInvToSlot(target.record, target.slot, -1, true,
                        key, StackIds.itemId(cursor), finalAmount,
                        (ok, reason, moved) -> cb.onDone(ok, reason, moved), resolved);
        if (!started) {
            CraftGridModel.clearPending(row, col);
            CraftGridModel.refresh(mc);
            fail(done, "unreachable");
        }
        return started;
    }

    public static boolean placeFromCursorMany(Minecraft mc, List<Integer> cells, int button, Done done) {
        if (mc == null || mc.player == null || !PointerModel.active() || InteractionEngine.isBusy()
                || cells == null || cells.isEmpty()) {
            fail(done, "pointer_empty");
            return false;
        }
        final ItemStack cursor = PointerModel.stack(mc);
        final String key = StackIds.identityKey(cursor);
        final int per = button == 1 ? 1 : cursor.getCount() / cells.size();
        if (per <= 0) {
            fail(done, "insufficient");
            return false;
        }
        final int size = CraftGridModel.size();
        final Map<String, List<int[]>> chestGroups = new LinkedHashMap<>();
        final List<int[]> playerItems = new ArrayList<>();
        final List<int[]> bound = new ArrayList<>();
        for (int cellIndex : cells) {
            if (cellIndex < 0 || cellIndex >= size * size) continue;
            final int row = cellIndex / size;
            final int col = cellIndex % size;
            final CraftGridModel.Cell existing = CraftGridModel.resolve(mc, row, col);
            if (existing != null && !key.equals(existing.identityKey())) continue;
            final int cap = existing == null ? Math.max(1, cursor.getMaxStackSize())
                    : Math.max(0, existing.maxStack() - existing.count());
            final int amount = Math.min(per, cap);
            if (amount <= 0) continue;
            final CraftGridModel.Target target = ensureBinding(mc, row, col, key);
            if (target == null) continue;
            if (target.playerCraft()) CraftGridModel.bindPlayerCraft(row, col);
            else CraftGridModel.bind(row, col, target.record.key(), target.slot);
            CraftGridModel.markPending(row, col);
            final int[] entry = new int[] { row, col, target.slot, amount };
            bound.add(entry);
            if (target.playerCraft()) playerItems.add(entry);
            else chestGroups.computeIfAbsent(target.record.key(), k -> new ArrayList<>()).add(entry);
        }
        final int totalGroups = chestGroups.size() + (playerItems.isEmpty() ? 0 : 1);
        if (totalGroups <= 0) {
            fail(done, "no_space");
            return false;
        }
        final int[] finished = { 0 };
        final int[] moved = { 0 };
        final int[] failed = { 0 };
        final InteractionEngine.Callback groupCb = (ok, reason, m) -> {
            if (ok) moved[0] += m; else failed[0]++;
            finished[0]++;
            if (finished[0] >= totalGroups) {
                for (int[] b : bound) CraftGridModel.clearPending(b[0], b[1]);
                CraftGridModel.refresh(mc);
                if (done != null) done.onDone(moved[0] > 0 && failed[0] == 0,
                        failed[0] == 0 ? "" : "transfer_failed", moved[0]);
            }
        };
        if (!playerItems.isEmpty()) {
            final List<Integer> slots = new ArrayList<>();
            final List<Integer> amounts = new ArrayList<>();
            for (int[] item : playerItems) {
                slots.add(item[2]);
                amounts.add(item[3]);
            }
            final PlayerCraftScatterTask task = new PlayerCraftScatterTask(slots, amounts, key,
                    cursor.getMaxStackSize());
            if (!submitPlayerCraft(mc, task, groupCb)) {
                failed[0]++;
                finished[0]++;
            }
        }
        for (List<int[]> items : chestGroups.values()) {
            final int[] first = items.get(0);
            final CraftGridModel.Target target = ensureBinding(mc, first[0], first[1], key);
            if (target == null || target.playerCraft()) {
                failed[0]++;
                finished[0]++;
                continue;
            }
            final List<Integer> slots = new ArrayList<>();
            final List<Integer> amounts = new ArrayList<>();
            for (int[] item : items) {
                slots.add(item[2]);
                amounts.add(item[3]);
            }
            final ScatterTask task = new ScatterTask(slots, amounts, key, cursor.getMaxStackSize());
            final BlockPos pos = new BlockPos(target.record.x, target.record.y, target.record.z).immutable();
            final boolean started = InteractionEngine.submit(new InteractionEngine.Request(
                    pos, StealthBackend.blockUseOpener(pos), task, groupCb));
            if (!started) {
                failed[0]++;
                finished[0]++;
            }
        }
        if (failed[0] >= totalGroups) {
            for (int[] b : bound) CraftGridModel.clearPending(b[0], b[1]);
            CraftGridModel.refresh(mc);
            fail(done, "unreachable");
            return false;
        }
        return true;
    }

    public static boolean takeFromCell(Minecraft mc, int row, int col, int button, boolean shift, Done done) {
        if (mc == null || mc.player == null || InteractionEngine.isBusy()) {
            fail(done, "busy");
            return false;
        }
        CraftGridModel.refresh(mc);
        final CraftGridModel.Cell cell = CraftGridModel.resolve(mc, row, col);
        if (cell == null) {
            fail(done, "empty");
            return false;
        }
        final boolean toPointer = !shift;
        if (toPointer && PointerModel.active()) {
            fail(done, "pointer_busy");
            return false;
        }
        final boolean half = button == 1;
        final InteractionEngine.Callback cb = (ok, reason, moved) -> {
            CraftGridModel.refresh(mc);
            if (done != null) done.onDone(ok, reason, moved);
        };
        final boolean submitted;
        if (cell.playerCraft()) {
            submitted = submitPlayerCraft(mc,
                    new PlayerCraftTakeTask(cell.slot.index, cell.identityKey(), half, toPointer), cb);
        } else {
            final BlockPos pos = CraftGridModel.posOf(cell.record).immutable();
            submitted = InteractionEngine.submit(new InteractionEngine.Request(
                    pos, StealthBackend.blockUseOpener(pos),
                    new TakeCellTask(cell.slot.index, cell.identityKey(), half, toPointer), cb));
        }
        if (!submitted) {
            fail(done, "unreachable");
            return false;
        }
        return true;
    }

    public static boolean placeFromEntry(Minecraft mc, TerminalEntry entry, int row, int col, int amount, Done done) {
        if (mc == null || mc.player == null || entry == null || amount <= 0) {
            fail(done, "invalid_amount");
            return false;
        }
        if (InteractionEngine.isBusy()) {
            fail(done, "busy");
            return false;
        }
        CraftGridModel.refresh(mc);
        final CraftGridModel.Cell existing = CraftGridModel.resolve(mc, row, col);
        final String key = entry.identityKey;
        if (existing != null && !key.equals(existing.identityKey())) {
            fail(done, "occupied");
            return false;
        }
        final CraftGridModel.Target target = ensureBinding(mc, row, col, key);
        if (target == null) {
            fail(done, "no_space");
            return false;
        }

        if (target.playerCraft()) {
            fail(done, "cross_container");
            return false;
        }
        final List<Transfer> transfers = new ArrayList<>();
        int left = amount;
        final List<TerminalEntry.Source> sources = new ArrayList<>();
        for (TerminalEntry.Source s : entry.sources) {
            if (s.record != null && s.reachable && !s.record.nested) sources.add(s);
        }
        sources.sort(java.util.Comparator.comparingDouble(s -> s.distance));
        for (TerminalEntry.Source s : sources) {
            if (left <= 0) break;

            if (!s.record.key().equals(target.record.key())) continue;
            if (s.slot == target.slot) continue;
            final int available = Math.min(left, s.count > 0 ? s.count : amount);
            if (available > 0) {
                transfers.add(new Transfer(s.record, s.slot, target.record, target.slot, key, available));
                left -= available;
            }
        }
        if (transfers.isEmpty()) {
            fail(done, "cross_container");
            return false;
        }
        CraftGridModel.bind(row, col, target.record.key(), target.slot);
        CraftGridModel.markPending(row, col);
        final int[] finished = {0};
        final int[] failed = {0};
        final int[] moved = {0};
        for (Transfer tr : transfers) {
            final BlockPos pos = CraftGridModel.posOf(tr.src).immutable();
            final DirectTransferTask task = new DirectTransferTask(tr.srcSlot, tr.dstSlot, tr.key, tr.amount);
            final boolean ok = InteractionEngine.submit(new InteractionEngine.Request(
                    pos, StealthBackend.blockUseOpener(pos), task, (good, reason, m) -> {
                if (good) moved[0] += m;
                else failed[0]++;
                finished[0]++;
                if (finished[0] >= transfers.size()) {
                    CraftGridModel.clearPending(row, col);
                    CraftGridModel.refresh(mc);
                    if (done != null) done.onDone(failed[0] == 0 && moved[0] > 0,
                            failed[0] == 0 ? "" : "transfer_failed", moved[0]);
                }
            }));
            if (!ok) {
                failed[0]++;
                finished[0]++;
            }
        }
        if (failed[0] >= transfers.size()) {
            CraftGridModel.clearPending(row, col);
            CraftGridModel.refresh(mc);
            fail(done, "unreachable");
            return false;
        }
        return true;
    }

    public static boolean moveCellToCell(Minecraft mc, int srcRow, int srcCol, int dstRow, int dstCol, Done done) {
        if (mc == null || mc.player == null || InteractionEngine.isBusy()) {
            fail(done, "busy");
            return false;
        }
        CraftGridModel.refresh(mc);
        final CraftGridModel.Cell src = CraftGridModel.resolve(mc, srcRow, srcCol);
        if (src == null) {
            fail(done, "empty");
            return false;
        }
        final String key = src.identityKey();
        final CraftGridModel.Cell existing = CraftGridModel.resolve(mc, dstRow, dstCol);
        if (existing != null && !key.equals(existing.identityKey())) {
            fail(done, "occupied");
            return false;
        }
        final CraftGridModel.Target target = ensureBinding(mc, dstRow, dstCol, key);
        if (target == null) {
            fail(done, "no_space");
            return false;
        }
        if (src.playerCraft() && target.playerCraft()) {

            CraftGridModel.bindPlayerCraft(dstRow, dstCol);
            CraftGridModel.markPending(dstRow, dstCol);
            return submitPlayerCraft(mc, new PlayerCraftMoveTask(src.slot.index, target.slot, key, src.count()),
                    (ok, reason, moved) -> {
                CraftGridModel.clearPending(dstRow, dstCol);
                CraftGridModel.refresh(mc);
                if (done != null) done.onDone(ok, reason, moved);
            });
        }
        if (src.playerCraft() || target.playerCraft() || !src.record.key().equals(target.record.key())) {
            fail(done, "cross_container");
            return false;
        }
        CraftGridModel.bind(dstRow, dstCol, target.record.key(), target.slot);
        CraftGridModel.markPending(dstRow, dstCol);
        final BlockPos pos = CraftGridModel.posOf(src.record).immutable();
        final DirectTransferTask task = new DirectTransferTask(src.slot.index, target.slot, key, src.count());
        final boolean started = InteractionEngine.submit(new InteractionEngine.Request(pos, StealthBackend.blockUseOpener(pos),
                task, (ok, reason, moved) -> {
            CraftGridModel.clearPending(dstRow, dstCol);
            CraftGridModel.refresh(mc);
            if (done != null) done.onDone(ok, reason, moved);
        }));
        if (!started) {
            CraftGridModel.clearPending(dstRow, dstCol);
            CraftGridModel.refresh(mc);
        }
        return started;
    }

    public static void unbindAll(Minecraft mc) {
        CraftGridModel.clearAll();
        if (mc != null) CraftGridModel.refresh(mc);
    }

    public static boolean craftOnce(Minecraft mc, int gridSize, BlockPos tablePos, Done done) {
        if (mc == null || mc.player == null) {
            fail(done, "no_player");
            return false;
        }
        if (PointerModel.active() || InteractionEngine.isBusy()) {
            fail(done, PointerModel.active() ? "pointer_busy" : "busy");
            return false;
        }
        CraftGridModel.refresh(mc);
        final CraftGridModel.Match match = CraftGridModel.match(mc);
        if (match == null || !match.craftable()) {
            fail(done, "no_recipe");
            return false;
        }
        final int ingredientCount = match.recipe.ingredients().size();
        if (!canFitBackpack(mc, match)) {
            fail(done, "backpack_full");
            return false;
        }

        final Map<String, Group> groups = new LinkedHashMap<>();
        final String[] ingredientKeys = new String[ingredientCount];
        for (int i = 0; i < ingredientCount; i++) {
            final CraftGridModel.Cell cell = CraftGridModel.cellAt(mc, match.cellByIngredient[i]);
            if (cell == null) {
                fail(done, "item_missing");
                return false;
            }
            final String recKey = cell.playerCraft() ? CraftGridModel.PLAYER_CRAFT_KEY : cell.record.key();
            final Group group = groups.computeIfAbsent(recKey,
                    k -> new Group(cell.playerCraft() ? null : cell.record));
            group.slots.add(new int[] { cell.slot.index, 1 });
            ingredientKeys[i] = cell.identityKey();
            group.keys.add(ingredientKeys[i]);
        }
        final int[] finished = { 0 };
        final int[] failed = { 0 };
        final int totalGroups = groups.size();
        if (totalGroups == 0) {
            fail(done, "no_recipe");
            return false;
        }
        for (Group group : groups.values()) {
            final InteractionEngine.Callback cb = (ok, reason, moved) -> {
                if (!ok) failed[0]++;
                finished[0]++;
                if (finished[0] >= totalGroups) {
                    if (failed[0] > 0) {
                        CraftGridModel.refresh(mc);
                        if (done != null) done.onDone(false, "item_missing", 0);
                        return;
                    }
                    submitCraftFinish(mc, match, ingredientKeys, gridSize, tablePos, done);
                }
            };
            final boolean submitted;
            if (group.playerCraft()) {
                submitted = submitPlayerCraft(mc, new PlayerCraftCollectTask(group.slots, group.keys), cb);
            } else {
                final BlockPos pos = new BlockPos(group.record.x, group.record.y, group.record.z).immutable();
                submitted = InteractionEngine.submit(new InteractionEngine.Request(
                        pos, StealthBackend.blockUseOpener(pos), new CollectTask(group.slots, group.keys), cb));
            }
            if (!submitted) {
                failed[0]++;
                finished[0]++;
            }
        }
        if (failed[0] >= totalGroups) {
            fail(done, "unreachable");
            return false;
        }
        return true;
    }

    private static void submitCraftFinish(Minecraft mc, CraftGridModel.Match match, String[] ingredientKeys,
                                          int gridSize, BlockPos tablePos, Done done) {
        final FinishTask finish = new FinishTask(match, ingredientKeys, gridSize);
        final InteractionEngine.Callback cb = (ok, reason, moved) -> {
            CraftGridModel.refresh(mc);
            if (done != null) done.onDone(ok, reason, moved);
        };
        if (gridSize >= 3 && tablePos != null) {
            final BlockPos pos = tablePos.immutable();
            InteractionEngine.submit(new InteractionEngine.Request(pos, StealthBackend.blockUseOpener(pos),
                    finish, cb, false, null, false));
        } else {

            submitPlayerCraft(mc, finish, cb);
        }
    }

    private static boolean canFitBackpack(Minecraft mc, CraftGridModel.Match match) {
        int freeSlots = 0;
        for (int inv = 0; inv < 36; inv++) {
            if (mc.player.getInventory().getItem(inv).isEmpty()) freeSlots++;
        }
        final Map<String, Integer> needByKey = new LinkedHashMap<>();
        final Map<String, Integer> maxByKey = new LinkedHashMap<>();
        for (int i = 0; i < match.cellByIngredient.length; i++) {
            final CraftGridModel.Cell cell = CraftGridModel.cellAt(mc, match.cellByIngredient[i]);
            if (cell == null) return false;
            final String key = cell.identityKey();
            needByKey.merge(key, 1, Integer::sum);
            maxByKey.put(key, Math.max(1, cell.maxStack()));
        }
        for (Map.Entry<String, Integer> e : needByKey.entrySet()) {
            final String key = e.getKey();
            final int max = maxByKey.getOrDefault(key, 64);
            int capacity = freeSlots * max;
            for (int inv = 0; inv < 36; inv++) {
                final ItemStack st = mc.player.getInventory().getItem(inv);
                if (!st.isEmpty() && key.equals(StackIds.identityKey(st))) {
                    capacity += Math.max(0, st.getMaxStackSize() - st.getCount());
                }
            }
            if (capacity < e.getValue()) return false;
        }

        final String outKey = match.recipe.output().identityKey();
        int resultCap = freeSlots * Math.max(1, match.icon.isEmpty() ? 64 : match.icon.getMaxStackSize());
        for (int inv = 0; inv < 36; inv++) {
            final ItemStack st = mc.player.getInventory().getItem(inv);
            if (!st.isEmpty() && outKey.equals(StackIds.identityKey(st))) {
                resultCap += Math.max(0, st.getMaxStackSize() - st.getCount());
            }
        }
        return resultCap >= Math.max(1, (int) Math.min(Integer.MAX_VALUE, match.recipe.output().count()));
    }

    private static List<Integer> playerSlots(AbstractContainerMenu menu) {
        final List<Integer> out = new ArrayList<>();
        final Minecraft mc = Minecraft.getInstance();
        for (int inv = 9; inv <= 35; inv++) {
            final int slot = MenuSlots.menuSlotForInv(menu, inv);
            if (slot >= 0) out.add(slot);
        }
        for (int inv = 0; inv <= 8; inv++) {
            final int slot = MenuSlots.menuSlotForInv(menu, inv);
            if (slot >= 0) out.add(slot);
        }
        return out;
    }

    private static final class Group {
        final ContainerRecord record;
        final List<int[]> slots = new ArrayList<>();
        final List<String> keys = new ArrayList<>();

        Group(ContainerRecord record) {
            this.record = record;
        }

        boolean playerCraft() { return record == null; }
    }

    private static final class CollectTask implements InteractionEngine.Task {
        private final List<int[]> slots;
        private final List<String> keys;

        CollectTask(List<int[]> slots, List<String> keys) {
            this.slots = List.copyOf(slots);
            this.keys = List.copyOf(keys);
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            final List<Integer> dests = playerSlots(menu);
            int moved = 0;
            for (int i = 0; i < slots.size(); i++) {
                final int slot = slots.get(i)[0];
                final String key = keys.get(i);
                if (slot < 0 || slot >= menu.slots.size()) {
                    s.fail("slot_missing");
                    return;
                }
                final ItemStack st = menu.slots.get(slot).getItem();
                if (st.isEmpty() || !key.equals(StackIds.identityKey(st))) {
                    s.fail("item_missing");
                    return;
                }
                if (!InventoryOps.moveExactToSlots(mc, menu, slot, dests, 1)) {
                    s.fail("no_space");
                    return;
                }
                moved++;
            }
            ContainerRecorder.recordSessionMenu(mc, menu, s.target());
            s.complete(true, "", moved);
        }
    }

    private static final class FinishTask implements InteractionEngine.Task {
        private static final int RESULT_WAIT_TICKS = 12;
        private final CraftGridModel.Match match;
        private final String[] ingredientKeys;
        private final int gridSize;
        private boolean placed;
        private int waitTicks;

        FinishTask(CraftGridModel.Match match, String[] ingredientKeys, int gridSize) {
            this.match = match;
            this.ingredientKeys = ingredientKeys;
            this.gridSize = gridSize;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            final List<Integer> dests = playerSlots(menu);
            final int grid = gridSize * gridSize;
            if (menu == null || menu.slots.size() <= grid) {
                s.fail("menu_too_small");
                return;
            }
            for (int i = 0; i < match.recipe.ingredients().size(); i++) {
                final int craftSlot = match.craftSlotByIngredient[i];
                if (craftSlot < 1 || craftSlot > grid) {
                    s.fail("bad_recipe");
                    return;
                }
                final String key = ingredientKeys[i];
                if (key == null) {
                    s.fail("item_missing");
                    return;
                }
                int srcSlot = -1;
                for (int d : dests) {
                    final ItemStack st = menu.slots.get(d).getItem();
                    if (!st.isEmpty() && key.equals(StackIds.identityKey(st))) {
                        srcSlot = d;
                        break;
                    }
                }
                if (srcSlot < 0 || !InventoryOps.placeOne(mc, menu, srcSlot, craftSlot)) {
                    s.fail("item_missing");
                    return;
                }
            }

            placed = true;
            waitTicks = 0;
        }

        @Override
        public void onTick(InteractionEngine.Session s) {
            if (!placed) return;
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            final List<Integer> dests = playerSlots(menu);
            final int grid = gridSize * gridSize;
            final ItemStack preview = menu.slots.get(0).getItem();
            if (preview.isEmpty()) {
                if (++waitTicks < RESULT_WAIT_TICKS) return;
                returnGridToBackpack(mc, menu, dests, grid);
                s.fail("no_result");
                return;
            }
            placed = false;
            InventoryOps.click(mc, menu, 0, 0);
            final ItemStack carried = menu.getCarried();
            if (carried.isEmpty()) {
                returnGridToBackpack(mc, menu, dests, grid);
                s.fail("craft_failed");
                return;
            }
            InventoryOps.placeCursor(menu, mc, dests, StackIds.identityKey(carried), carried.getMaxStackSize(), true);
            returnGridToBackpack(mc, menu, dests, grid);
            if (!menu.getCarried().isEmpty()) {

                s.returnCursor();
            }
            if (s.target() != null) ContainerRecorder.recordSessionMenu(mc, menu, s.target());
            s.complete(menu.getCarried().isEmpty(), menu.getCarried().isEmpty() ? "" : "backpack_full", preview.getCount());
        }

        private static void returnGridToBackpack(Minecraft mc, AbstractContainerMenu menu,
                                                  List<Integer> dests, int grid) {
            for (int g = 1; g <= grid; g++) {
                final ItemStack st = menu.slots.get(g).getItem();
                if (st.isEmpty()) continue;
                InventoryOps.deposit(menu, mc, g, dests, StackIds.identityKey(st), st.getMaxStackSize(), true);
            }
        }
    }

    private static final class Transfer {
        final ContainerRecord src;
        final int srcSlot;
        final ContainerRecord dst;
        final int dstSlot;
        final String key;
        final int amount;

        Transfer(ContainerRecord src, int srcSlot, ContainerRecord dst, int dstSlot, String key, int amount) {
            this.src = src;
            this.srcSlot = srcSlot;
            this.dst = dst;
            this.dstSlot = dstSlot;
            this.key = key;
            this.amount = amount;
        }
    }

    private static final class TakeCellTask implements InteractionEngine.Task {
        private final int srcSlot;
        private final String key;
        private final boolean half;
        private final boolean toPointer;

        TakeCellTask(int srcSlot, String key, boolean half, boolean toPointer) {
            this.srcSlot = srcSlot;
            this.key = key;
            this.half = half;
            this.toPointer = toPointer;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            if (srcSlot < 0 || srcSlot >= menu.slots.size()) {
                s.fail("slot_missing");
                return;
            }
            final ItemStack st = menu.slots.get(srcSlot).getItem();
            if (st.isEmpty() || !key.equals(StackIds.identityKey(st))) {
                s.fail("item_missing");
                return;
            }
            final int want = half ? (st.getCount() + 1) / 2 : st.getCount();
            final boolean ok;
            if (toPointer) {
                if (!CarryHandoff.hasEmptyInventorySlot(mc, menu)) {
                    s.fail("no_space");
                    return;
                }
                ok = InventoryOps.takeExactToCursor(mc, menu, srcSlot, want)
                        && PointerModel.count(mc) == want;
                if (ok) s.returnCursor();
            } else {
                ok = InventoryOps.moveExactToSlots(mc, menu, srcSlot, playerSlots(menu), want);
            }
            if (!ok) {
                s.fail("move_failed");
                return;
            }
            ContainerRecorder.recordSessionMenu(mc, menu, s.target());
            s.complete(true, "", want);
        }
    }

    private static final class ScatterTask implements InteractionEngine.Task {
        private final List<Integer> slots;
        private final List<Integer> amounts;
        private final String key;
        private final int maxStack;

        ScatterTask(List<Integer> slots, List<Integer> amounts, String key, int maxStack) {
            this.slots = List.copyOf(slots);
            this.amounts = List.copyOf(amounts);
            this.key = key;
            this.maxStack = maxStack;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            if (menu.getCarried().isEmpty() && !CarryHandoff.pickParkedToCursor(s)) {
                s.fail("item_missing");
                return;
            }
            int moved = 0;
            for (int i = 0; i < slots.size(); i++) {
                final int dst = slots.get(i);
                if (dst < 0 || dst >= menu.slots.size()) continue;
                final int want = Math.min(amounts.get(i), menu.getCarried().getCount());
                if (want <= 0) break;
                final int placed = InventoryOps.placeExactToSlot(menu, mc, dst, key, maxStack, want);
                moved += placed;
                if (placed < want) break;
            }
            ContainerRecorder.recordSessionMenu(mc, menu, s.target());
            if (moved <= 0) {
                s.fail("no_space");
                return;
            }
            if (!menu.getCarried().isEmpty()) s.returnCursor();
            s.complete(true, "", moved);
        }
    }

    private static final class DirectTransferTask implements InteractionEngine.Task {
        private final int srcSlot;
        private final int dstSlot;
        private final String key;
        private final int amount;

        DirectTransferTask(int srcSlot, int dstSlot, String key, int amount) {
            this.srcSlot = srcSlot;
            this.dstSlot = dstSlot;
            this.key = key;
            this.amount = amount;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            if (srcSlot < 0 || srcSlot >= menu.slots.size() || dstSlot < 0 || dstSlot >= menu.slots.size()
                    || srcSlot == dstSlot) {
                s.fail("slot_missing");
                return;
            }
            final ItemStack src = menu.slots.get(srcSlot).getItem();
            if (src.isEmpty() || !key.equals(StackIds.identityKey(src)) || src.getCount() < amount) {
                s.fail("item_missing");
                return;
            }
            final List<Integer> dests = List.of(dstSlot);
            if (InventoryOps.capacity(menu, dstSlot, key, src.getMaxStackSize(), true) < amount) {
                s.fail("no_space");
                return;
            }
            if (!InventoryOps.takeExactToCursor(mc, menu, srcSlot, amount)) {
                s.fail("take_failed");
                return;
            }
            final int placed = InventoryOps.placeCursor(menu, mc, dests, key, src.getMaxStackSize(), true);
            if (placed != amount || !menu.getCarried().isEmpty()) {
                InventoryOps.click(mc, menu, srcSlot, 0);
                s.fail("place_failed");
                return;
            }
            ContainerRecorder.recordSessionMenu(mc, menu, s.target());
            directTransfers++;
            s.complete(true, "", amount);
        }
    }

    private static final class PlayerCraftPlaceTask implements InteractionEngine.Task {
        private final int dest;
        private final int invIndex;
        private final String key;
        private final int amount;

        PlayerCraftPlaceTask(int dest, int invIndex, String key, int amount) {
            this.dest = dest;
            this.invIndex = invIndex;
            this.key = key;
            this.amount = amount;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            final int src = MenuSlots.menuSlotForInv(menu, invIndex);
            if (src < 0 || dest < 1 || dest >= menu.slots.size()) {
                s.fail("slot_missing");
                return;
            }
            final ItemStack st = menu.slots.get(src).getItem();
            if (st.isEmpty() || !key.equals(StackIds.identityKey(st)) || st.getCount() < amount) {
                s.fail("item_missing");
                return;
            }
            final ItemStack cur = menu.slots.get(dest).getItem();
            if (!cur.isEmpty() && !key.equals(StackIds.identityKey(cur))) {
                s.fail("occupied");
                return;
            }
            if (!InventoryOps.moveExactToSlots(mc, menu, src, List.of(dest), amount)) {
                s.fail("move_failed");
                return;
            }
            s.complete(true, "", amount);
        }
    }

    private static final class PlayerCraftCursorPlaceTask implements InteractionEngine.Task {
        private final int dest;
        private final String key;
        private final int amount;

        PlayerCraftCursorPlaceTask(int dest, String key, int amount) {
            this.dest = dest;
            this.key = key;
            this.amount = amount;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final AbstractContainerMenu menu = s.menu();
            final ItemStack carried = menu.getCarried();
            if (dest < 1 || dest >= menu.slots.size() || carried.isEmpty()
                    || !key.equals(StackIds.identityKey(carried))) {
                s.fail("item_missing");
                return;
            }
            final int placed = InventoryOps.placeExactToSlot(menu, s.mc(), dest, key,
                    carried.getMaxStackSize(), Math.min(amount, carried.getCount()));
            if (placed <= 0) {
                s.fail("no_space");
                return;
            }
            if (!menu.getCarried().isEmpty()) s.returnCursor();
            s.complete(true, "", placed);
        }
    }

    private static final class PlayerCraftTakeTask implements InteractionEngine.Task {
        private final int src;
        private final String key;
        private final boolean half;
        private final boolean toPointer;

        PlayerCraftTakeTask(int src, String key, boolean half, boolean toPointer) {
            this.src = src;
            this.key = key;
            this.half = half;
            this.toPointer = toPointer;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            if (src < 1 || src >= menu.slots.size()) {
                s.fail("slot_missing");
                return;
            }
            final ItemStack st = menu.slots.get(src).getItem();
            if (st.isEmpty() || !key.equals(StackIds.identityKey(st))) {
                s.fail("item_missing");
                return;
            }
            final int want = half ? (st.getCount() + 1) / 2 : st.getCount();
            final boolean ok;
            if (toPointer) {
                ok = InventoryOps.takeExactToCursor(mc, menu, src, want) && PointerModel.count(mc) == want;
                if (ok) s.returnCursor();
            } else {
                ok = InventoryOps.moveExactToSlots(mc, menu, src, playerSlots(menu), want);
            }
            if (!ok) {
                s.fail("move_failed");
                return;
            }
            s.complete(true, "", want);
        }
    }

    private static final class PlayerCraftScatterTask implements InteractionEngine.Task {
        private final List<Integer> slots;
        private final List<Integer> amounts;
        private final String key;

        PlayerCraftScatterTask(List<Integer> slots, List<Integer> amounts, String key, int maxStack) {
            this.slots = List.copyOf(slots);
            this.amounts = List.copyOf(amounts);
            this.key = key;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final AbstractContainerMenu menu = s.menu();
            final ItemStack carried = menu.getCarried();
            if (carried.isEmpty() || !key.equals(StackIds.identityKey(carried))) {
                s.fail("item_missing");
                return;
            }
            int moved = 0;
            for (int i = 0; i < slots.size(); i++) {
                final int dst = slots.get(i);
                if (dst < 1 || dst >= menu.slots.size()) continue;
                final int want = Math.min(amounts.get(i), menu.getCarried().getCount());
                if (want <= 0) break;
                final int placed = InventoryOps.placeExactToSlot(menu, s.mc(), dst, key,
                        carried.getMaxStackSize(), want);
                moved += placed;
                if (placed < want) break;
            }
            if (moved <= 0) {
                s.fail("no_space");
                return;
            }
            if (!menu.getCarried().isEmpty()) s.returnCursor();
            s.complete(true, "", moved);
        }
    }

    private static final class PlayerCraftMoveTask implements InteractionEngine.Task {
        private final int src;
        private final int dst;
        private final String key;
        private final int amount;

        PlayerCraftMoveTask(int src, int dst, String key, int amount) {
            this.src = src;
            this.dst = dst;
            this.key = key;
            this.amount = amount;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            if (src < 1 || src >= menu.slots.size() || dst < 1 || dst >= menu.slots.size() || src == dst) {
                s.fail("slot_missing");
                return;
            }
            final ItemStack st = menu.slots.get(src).getItem();
            if (st.isEmpty() || !key.equals(StackIds.identityKey(st)) || st.getCount() < amount) {
                s.fail("item_missing");
                return;
            }
            if (!InventoryOps.takeExactToCursor(mc, menu, src, amount)) {
                s.fail("take_failed");
                return;
            }
            final int placed = InventoryOps.placeCursor(menu, mc, List.of(dst), key, st.getMaxStackSize(), true);
            if (placed != amount || !menu.getCarried().isEmpty()) {
                InventoryOps.click(mc, menu, src, 0);
                s.fail("place_failed");
                return;
            }
            s.complete(true, "", amount);
        }
    }

    private static final class PlayerCraftCollectTask implements InteractionEngine.Task {
        private final List<int[]> slots;
        private final List<String> keys;

        PlayerCraftCollectTask(List<int[]> slots, List<String> keys) {
            this.slots = List.copyOf(slots);
            this.keys = List.copyOf(keys);
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            final List<Integer> dests = playerSlots(menu);
            int moved = 0;
            for (int i = 0; i < slots.size(); i++) {
                final int slot = slots.get(i)[0];
                final String key = keys.get(i);
                if (slot < 1 || slot >= menu.slots.size()) {
                    s.fail("slot_missing");
                    return;
                }
                final ItemStack st = menu.slots.get(slot).getItem();
                if (st.isEmpty()) {

                    if (key.isEmpty()) continue;
                    s.fail("item_missing");
                    return;
                }
                if (!key.isEmpty() && !key.equals(StackIds.identityKey(st))) {
                    s.fail("item_missing");
                    return;
                }
                if (key.isEmpty()) {

                    final int n = InventoryOps.deposit(menu, mc, slot, dests,
                            StackIds.identityKey(st), st.getMaxStackSize(), true);
                    if (n <= 0 && !menu.slots.get(slot).getItem().isEmpty()) {
                        s.fail("no_space");
                        return;
                    }
                    moved += n;
                } else {
                    if (!InventoryOps.moveExactToSlots(mc, menu, slot, dests, 1)) {
                        s.fail("no_space");
                        return;
                    }
                    moved++;
                }
            }
            s.complete(true, "", moved);
        }
    }
}
