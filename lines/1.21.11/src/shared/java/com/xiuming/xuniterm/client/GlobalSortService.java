package com.xiuming.xuniterm.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.xiuming.xuniterm.api.model.ItemIdentity;
import com.xiuming.xuniterm.api.sort.FillDirection;
import com.xiuming.xuniterm.api.sort.GlobalSortPlan;
import com.xiuming.xuniterm.api.sort.GlobalSortPlanner;
import com.xiuming.xuniterm.api.sort.MoveKind;
import com.xiuming.xuniterm.api.sort.SlotSnapshot;
import com.xiuming.xuniterm.api.sort.SortKey;
import com.xiuming.xuniterm.api.sort.SortOrder;
import com.xiuming.xuniterm.api.sort.SortPolicy;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class GlobalSortService {
    public interface Done {
        void onDone(boolean success, String reason, long moved);
    }

    public interface Planned {
        void onPlanned(Plan plan);
    }

    public static final class Plan {
        public final List<ContainerRecord> records;
        public final GlobalSortPlan sortPlan;
        public final int tempInvIndex;
        public final long createdAt;
        public final String reason;
        public final boolean noOp;
        public final int containers;
        public final int moves;
        public final int clicks;

        Plan(List<ContainerRecord> records, GlobalSortPlan sortPlan, int tempInvIndex, long createdAt, String reason) {
            this.records = records == null ? List.of() : List.copyOf(records);
            this.sortPlan = sortPlan;
            this.tempInvIndex = tempInvIndex;
            this.createdAt = createdAt;
            this.reason = reason == null ? "" : reason;
            this.containers = this.records.size();
            this.moves = sortPlan == null ? 0 : sortPlan.moves().size();
            this.clicks = sortPlan == null ? 0 : sortPlan.estimatedClicks();
            this.noOp = sortPlan != null && sortPlan.noOp() && this.reason.isEmpty();
        }

        public boolean executable() {
            return reason.isEmpty() && sortPlan != null && !sortPlan.isSkipped() && !sortPlan.moves().isEmpty();
        }
    }

    private static volatile boolean planning;
    private static volatile boolean running;
    private static volatile boolean stopRequested;
    private static int planSeq;
    private static Job job;

    private GlobalSortService() {}

    public static boolean isPlanning() { return planning; }
    public static boolean isRunning() { return running; }

    public static String testDiag() {
        return "running=" + running + " planning=" + planning + " rollingBack=" + (job == null ? "nojob" : job.rollingBack)
                + " waiting=" + (job == null ? "nojob" : job.waiting)
                + " batches=" + (job == null ? 0 : job.batches)
                + " forward=" + (job == null ? 0 : job.forward.size())
                + " undo=" + (job == null ? 0 : job.undo.size())
                + " moved=" + (job == null ? 0 : job.moved)
                + " failure=" + (job == null ? "" : job.failureReason);
    }

    public static void requestStop() {
        if (running || planning) stopRequested = true;
    }

    public static SortPolicy policy() {
        final int keyIndex = Math.max(0, Math.min(SortKey.values().length - 1, UniTermConfig.enumIndex("sort.key")));
        final SortKey key = SortKey.values()[keyIndex];
        final SortOrder order = UniTermConfig.enumIndex("sort.order") == 1 ? SortOrder.ASC : SortOrder.DESC;
        final FillDirection fill = UniTermConfig.enumIndex("sort.fill") == 1 ? FillDirection.COLUMNS : FillDirection.ROWS;
        return new SortPolicy(key, order, fill, false, false, -1L);
    }

    public static boolean prepare(Minecraft mc, Planned callback) {
        if (callback == null) return false;
        if (planning || running) {
            callback.onPlanned(new Plan(List.of(), null, -1, System.currentTimeMillis(), "busy"));
            return false;
        }
        if (mc == null || mc.player == null || mc.level == null) {
            callback.onPlanned(new Plan(List.of(), null, -1, System.currentTimeMillis(), "no_player"));
            return true;
        }
        if (!UniTermConfig.flag("sort.enabled")) {
            callback.onPlanned(new Plan(List.of(), null, -1, System.currentTimeMillis(), "disabled"));
            return true;
        }
        if (PointerModel.active() || !mc.player.containerMenu.getCarried().isEmpty()) {
            callback.onPlanned(new Plan(List.of(), null, -1, System.currentTimeMillis(), "pointer_busy"));
            return true;
        }
        if (InteractionEngine.isBusy()) {
            callback.onPlanned(new Plan(List.of(), null, -1, System.currentTimeMillis(), "busy"));
            return true;
        }
        final int temp = findTempSlot(mc);
        if (temp < 0) {
            callback.onPlanned(new Plan(List.of(), null, -1, System.currentTimeMillis(), "no_temp_slot"));
            return true;
        }
        final List<ContainerRecord> targets = ContainerTargets.nearby(mc);
        if (targets.isEmpty()) {
            callback.onPlanned(new Plan(List.of(), null, temp, System.currentTimeMillis(), "no_target"));
            return true;
        }
        final List<ContainerRecord> copy = new ArrayList<>(targets);
        final int seq = ++planSeq;
        planning = true;
        stopRequested = false;
        final int[] remaining = {copy.size()};
        final boolean[] failed = {false};
        final String[] failure = {""};
        final int count = copy.size();
        for (final ContainerRecord rec : copy) {
            if (!ContainerTargets.reachable(mc, rec)) {
                failed[0] = true;
                if (failure[0].isEmpty()) failure[0] = "unreachable";
                remaining[0]--;
                continue;
            }
            final BlockPos pos = new BlockPos(rec.x, rec.y, rec.z).immutable();
            final InteractionEngine.Request request = new InteractionEngine.Request(pos, StealthBackend.blockUseOpener(pos),
                    new RefreshTask(), (success, reason, moved) -> {
                        if (!success) {
                            failed[0] = true;
                            if (failure[0].isEmpty()) failure[0] = reason == null ? "" : reason;
                        }
                        remaining[0]--;
                        if (remaining[0] <= 0) {
                            finishPlanning(seq, mc, copy, temp, failed[0], failure[0], callback);
                        }
                    });
            InteractionEngine.submit(request);
        }
        if (count <= 0 || remaining[0] <= 0) {
            finishPlanning(seq, mc, copy, temp, failed[0], failure[0], callback);
        }
        return true;
    }

    private static void finishPlanning(int seq, Minecraft mc, List<ContainerRecord> originals, int temp,
                                       boolean failed, String failure, Planned callback) {
        if (seq != planSeq) {
            planning = false;
            return;
        }
        planning = false;
        if (failed) {
            callback.onPlanned(new Plan(List.of(), null, temp, System.currentTimeMillis(),
                    failure == null || failure.isEmpty() ? "refresh_failed" : failure));
            return;
        }
        if (stopRequested) {
            callback.onPlanned(new Plan(List.of(), null, temp, System.currentTimeMillis(), "cancelled"));
            return;
        }
        if (mc == null || mc.player == null || mc.level == null) {
            callback.onPlanned(new Plan(List.of(), null, temp, System.currentTimeMillis(), "no_player"));
            return;
        }
        if (PointerModel.active() || !mc.player.containerMenu.getCarried().isEmpty()) {
            callback.onPlanned(new Plan(List.of(), null, temp, System.currentTimeMillis(), "pointer_busy"));
            return;
        }
        if (!mc.player.getInventory().getItem(temp).isEmpty()) {
            callback.onPlanned(new Plan(List.of(), null, temp, System.currentTimeMillis(), "temp_busy"));
            return;
        }
        final List<ContainerRecord> fresh = new ArrayList<>();
        for (ContainerRecord old : originals) {
            final ContainerRecord rec = ContainerDatabase.findAny(old.x, old.y, old.z);
            if (rec == null || rec.stale) {
                callback.onPlanned(new Plan(List.of(), null, temp, System.currentTimeMillis(), "refresh_failed"));
                return;
            }
            if (!ContainerTargets.reachable(mc, rec)) {
                callback.onPlanned(new Plan(List.of(), null, temp, System.currentTimeMillis(), "unreachable"));
                return;
            }
            fresh.add(rec);
        }
        final List<GlobalSortPlanner.Container> containers = new ArrayList<>();
        for (ContainerRecord rec : fresh) {
            containers.add(new GlobalSortPlanner.Container(rec.key(), snapshots(rec)));
        }
        final GlobalSortPlan plan = GlobalSortPlanner.plan(containers, policy());
        String reason = "";
        if (plan.isSkipped()) reason = plan.skipReason();
        final Plan result = new Plan(fresh, plan, temp, System.currentTimeMillis(), reason);
        XutLog.info("global sort plan containers=" + result.containers + " moves=" + result.moves
                + " noOp=" + result.noOp + " reason=" + result.reason);
        callback.onPlanned(result);
    }

    public static boolean execute(Plan plan, Done done) {
        if (done == null) return false;
        if (plan == null || !plan.executable()) {
            done.onDone(false, plan == null ? "invalid" : (plan.reason.isEmpty() ? "no_moves" : plan.reason), 0);
            return false;
        }
        if (planning || running) {
            done.onDone(false, "busy", 0);
            return false;
        }
        if (InteractionEngine.isBusy()) {
            done.onDone(false, "busy", 0);
            return false;
        }
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) {
            done.onDone(false, "no_player", 0);
            return false;
        }
        if (PointerModel.active() || !mc.player.containerMenu.getCarried().isEmpty()) {
            done.onDone(false, "pointer_busy", 0);
            return false;
        }
        if (plan.tempInvIndex < 0 || plan.tempInvIndex > 35 || !mc.player.getInventory().getItem(plan.tempInvIndex).isEmpty()) {
            done.onDone(false, "temp_busy", 0);
            return false;
        }
        running = true;
        stopRequested = false;

        final boolean visible = !(mc.screen instanceof UniTermScreen)
                && UniTermConfig.flag("sort.show_container_ui");
        job = new Job(plan, done, mc.screen, visible);
        InteractionEngine.setInputLocked(true);
        XutLog.info("global sort start containers=" + plan.containers + " moves=" + plan.moves
                + " temp=" + plan.tempInvIndex + " visible=" + visible);
        job.start(mc);
        return true;
    }

    private static int findTempSlot(Minecraft mc) {
        if (mc == null || mc.player == null) return -1;
        for (int i = 9; i <= 35; i++) {
            if (mc.player.getInventory().getItem(i).isEmpty()) return i;
        }
        for (int i = 0; i <= 8; i++) {
            if (mc.player.getInventory().getItem(i).isEmpty()) return i;
        }
        return -1;
    }

    private static List<SlotSnapshot> snapshots(ContainerRecord rec) {
        final List<SlotSnapshot> out = new ArrayList<>();
        final Map<Integer, ContainerRecord.Slot> byIndex = new HashMap<>();
        for (ContainerRecord.Slot s : rec.slots) byIndex.put(s.index, s);
        for (int i = 0; i < rec.containerSlots; i++) {
            final ContainerRecord.Slot s = byIndex.get(i);
            if (s == null || s.count <= 0) {
                out.add(new SlotSnapshot(i, null, 0, 0, false));
            } else {
                final String mod = s.itemId.contains(":") ? s.itemId.substring(0, s.itemId.indexOf(':')) : "";
                final ItemIdentity id = new ItemIdentity(s.identityKey, s.itemId, s.displayName, mod, creativeOrder(s.itemId));
                out.add(new SlotSnapshot(i, id, s.count, s.maxStack, false));
            }
        }
        return out;
    }

    private static int creativeOrder(String itemId) {
        try {
            final Identifier rl = Identifier.tryParse(itemId);
            if (rl == null) return 0;
            final Item item = BuiltInRegistries.ITEM.get(rl).map(ref -> ref.value()).orElse(null);
            return BuiltInRegistries.ITEM.getId(item);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static final class RefreshTask implements InteractionEngine.Task {
        @Override
        public void onReady(InteractionEngine.Session s) {
            s.complete(true, "");
        }
    }

    private interface Op {
        String containerKey();
        String describe();
        Op inverse();
        long countForMove();
    }

    private record TransferOp(String fromContainer, int fromSlot, boolean fromTemp,
                              String toContainer, int toSlot, boolean toTemp, long count) implements Op {
        @Override public String containerKey() { return fromTemp ? toContainer : fromContainer; }
        @Override public String describe() { return (fromTemp ? "temp" : fromContainer + ":" + fromSlot) + "->"
                + (toTemp ? "temp" : toContainer + ":" + toSlot) + "x" + count; }
        @Override public Op inverse() {
            return new TransferOp(toContainer, toSlot, toTemp, fromContainer, fromSlot, fromTemp, count);
        }
        @Override public long countForMove() { return count; }
    }

    private record SwapTempOp(String container, int slot) implements Op {
        @Override public String containerKey() { return container; }
        @Override public String describe() { return "swap temp<->" + container + ":" + slot; }
        @Override public Op inverse() { return this; }
        @Override public long countForMove() { return 0; }
    }

    private record DirectOp(String container, int fromSlot, int toSlot, long count, MoveKind kind, long targetCount) implements Op {
        @Override public String containerKey() { return container; }
        @Override public String describe() { return kind + " " + container + ":" + fromSlot + "->" + toSlot + "x" + count; }
        @Override public Op inverse() {
            return kind == MoveKind.SWAP ? this : new DirectOp(container, toSlot, fromSlot, count, MoveKind.MOVE_TO_EMPTY, 0);
        }
        @Override public long countForMove() { return kind == MoveKind.SWAP ? count + targetCount : count; }
    }

    private static final class BatchOp implements Op {
        final String key;
        final List<Op> ops;
        int executed;
        int moved;

        BatchOp(String key, List<Op> ops) {
            this.key = key;
            this.ops = List.copyOf(ops);
        }

        @Override public String containerKey() { return key; }
        @Override public String describe() { return "batch[" + ops.size() + "]@" + key; }
        @Override public Op inverse() { return this; }
        @Override public long countForMove() {
            long sum = 0;
            for (Op o : ops) sum += o.countForMove();
            return sum;
        }
    }

    private static final class VSlot {
        ItemIdentity id;
        long count;
        int maxStack;

        VSlot copy() {
            final VSlot v = new VSlot();
            v.id = id;
            v.count = count;
            v.maxStack = maxStack;
            return v;
        }

        boolean empty() { return id == null || count <= 0; }

        void clear() { id = null; count = 0; maxStack = 0; }
    }

    private static final class Virtual {
        final Map<String, VSlot[]> containers = new LinkedHashMap<>();
        final VSlot temp = new VSlot();

        Virtual(List<ContainerRecord> records) {
            if (records != null) {
                for (ContainerRecord rec : records) {
                    final VSlot[] slots = new VSlot[rec.containerSlots];
                    for (int i = 0; i < slots.length; i++) slots[i] = new VSlot();
                    for (ContainerRecord.Slot s : rec.slots) {
                        if (s == null || s.count <= 0 || s.index < 0 || s.index >= slots.length) continue;
                        final String mod = s.itemId.contains(":") ? s.itemId.substring(0, s.itemId.indexOf(':')) : "";
                        slots[s.index].id = new ItemIdentity(s.identityKey, s.itemId, s.displayName, mod, creativeOrder(s.itemId));
                        slots[s.index].count = s.count;
                        slots[s.index].maxStack = s.maxStack;
                    }
                    containers.put(rec.key(), slots);
                }
            }
        }

        Virtual copy() {
            final Virtual v = new Virtual(null);
            for (Map.Entry<String, VSlot[]> e : containers.entrySet()) {
                final VSlot[] arr = new VSlot[e.getValue().length];
                for (int i = 0; i < arr.length; i++) arr[i] = e.getValue()[i].copy();
                v.containers.put(e.getKey(), arr);
            }
            final VSlot t = temp.copy();
            v.temp.id = t.id;
            v.temp.count = t.count;
            v.temp.maxStack = t.maxStack;
            return v;
        }

        VSlot at(boolean isTemp, String key, int slot) {
            if (isTemp) return temp;
            final VSlot[] arr = containers.get(key);
            if (arr == null || slot < 0 || slot >= arr.length) return null;
            return arr[slot];
        }

        boolean matches(VSlot v, ItemStack stack) {
            if (v == null || v.count <= 0 || v.id == null) return stack == null || stack.isEmpty();
            if (stack == null || stack.isEmpty()) return false;
            if (stack.getCount() != v.count) return false;
            if (!v.id.key().equals(StackIds.identityKey(stack))) return false;
            return stack.getMaxStackSize() == v.maxStack;
        }

        boolean sameSlot(VSlot a, VSlot b) {
            if (a == null || b == null) return a == b;
            if (a.empty() != b.empty()) return false;
            if (a.empty()) return true;
            return a.count == b.count && a.maxStack == b.maxStack && a.id.key().equals(b.id.key());
        }

        String validate(Op op) {
            if (op instanceof TransferOp t) {
                if (t.count <= 0 || t.count > Integer.MAX_VALUE) return "bad_count";
                if (t.fromTemp && t.toTemp) return "bad_op";
                if (!t.fromTemp && !t.toTemp) return "bad_op";
                if (t.toTemp && !temp.empty()) return "temp_busy";
                if (t.fromTemp && temp.empty()) return "temp_empty";
                final VSlot from = at(t.fromTemp, t.fromContainer, t.fromSlot);
                final VSlot to = at(t.toTemp, t.toContainer, t.toSlot);
                if (from == null || to == null) return "bad_slot";
                if (from.empty() || from.count < t.count) return "source_changed";
                if (!to.empty()) {
                    if (!to.id.key().equals(from.id.key())) return "target_changed";
                    if (to.count + t.count > to.maxStack) return "target_full";
                }
                return null;
            }
            if (op instanceof SwapTempOp sw) {
                final VSlot to = at(false, sw.container, sw.slot);
                if (to == null || to.empty()) return "target_empty";
                if (temp.empty()) return "temp_empty";
                return null;
            }
            if (op instanceof DirectOp d) {
                if (!temp.empty()) return "temp_busy";
                final VSlot from = at(false, d.container, d.fromSlot);
                final VSlot to = at(false, d.container, d.toSlot);
                if (from == null || to == null) return "bad_slot";
                if (d.kind == MoveKind.SWAP) {
                    if (from.empty() || to.empty()) return "swap_empty";
                    return null;
                }
                if (d.count <= 0 || d.count > Integer.MAX_VALUE) return "bad_count";
                if (from.empty() || from.count < d.count) return "source_changed";
                if (d.kind == MoveKind.MOVE_TO_EMPTY) {
                    if (!to.empty()) {
                        if (!to.id.key().equals(from.id.key())) return "target_changed";
                        if (to.count + d.count > to.maxStack) return "target_full";
                    }
                } else if (d.kind == MoveKind.MERGE_INTO) {
                    if (to.empty()) return "target_empty";
                    if (!to.id.key().equals(from.id.key())) return "target_changed";
                    if (to.count + d.count > to.maxStack) return "target_full";
                } else {
                    return "bad_kind";
                }
                return null;
            }
            return "bad_op";
        }

        void apply(Op op) {
            if (op instanceof TransferOp t) {
                final VSlot from = at(t.fromTemp, t.fromContainer, t.fromSlot);
                final VSlot to = at(t.toTemp, t.toContainer, t.toSlot);
                final ItemIdentity id = from.id;
                final int cap = from.maxStack;
                from.count -= t.count;
                if (from.count <= 0) from.clear();
                if (to.empty()) {
                    to.id = id;
                    to.count = t.count;
                    to.maxStack = cap;
                } else {
                    to.count += t.count;
                }
                return;
            }
            if (op instanceof SwapTempOp sw) {
                final VSlot to = at(false, sw.container, sw.slot);
                final ItemIdentity id = temp.id;
                final long count = temp.count;
                final int cap = temp.maxStack;
                temp.id = to.id; temp.count = to.count; temp.maxStack = to.maxStack;
                to.id = id; to.count = count; to.maxStack = cap;
                return;
            }
            if (op instanceof DirectOp d) {
                final VSlot from = at(false, d.container, d.fromSlot);
                final VSlot to = at(false, d.container, d.toSlot);
                if (d.kind == MoveKind.SWAP) {
                    final ItemIdentity id = from.id; final long count = from.count; final int cap = from.maxStack;
                    from.id = to.id; from.count = to.count; from.maxStack = to.maxStack;
                    to.id = id; to.count = count; to.maxStack = cap;
                } else {
                    final ItemIdentity id = from.id; final int cap = from.maxStack;
                    from.count -= d.count;
                    if (from.count <= 0) from.clear();
                    if (to.empty()) { to.id = id; to.count = d.count; to.maxStack = cap; }
                    else to.count += d.count;
                }
            }
        }

        String validateMove(GlobalSortPlan.Move mv) {
            if (mv == null || mv.sourceContainer() == null || mv.targetContainer() == null) return "bad_move";
            if (mv.count() <= 0 || mv.count() > Integer.MAX_VALUE) return "bad_count";
            if (!temp.empty()) return "temp_busy";
            final VSlot from = at(false, mv.sourceContainer(), mv.sourceSlot());
            final VSlot to = at(false, mv.targetContainer(), mv.targetSlot());
            if (from == null || to == null) return "bad_slot";
            if (mv.kind() == MoveKind.SWAP) {
                if (from.empty() || to.empty()) return "swap_empty";
                if (to.count != mv.count()) return "swap_changed";
                return null;
            }
            if (from.empty() || from.count < mv.count()) return "source_changed";
            if (mv.kind() == MoveKind.MOVE_TO_EMPTY) {
                if (!to.empty()) return "target_not_empty";
                if (from.count != mv.count()) return "move_changed";
            } else if (mv.kind() == MoveKind.MERGE_INTO) {
                if (to.empty() || !to.id.key().equals(from.id.key())) return "target_changed";
                if (to.count + mv.count() > to.maxStack) return "target_full";
            } else {
                return "bad_kind";
            }
            return null;
        }

        boolean sameAs(Virtual other) {
            if (other == null) return false;
            if (!sameSlot(temp, other.temp)) return false;
            if (!containers.keySet().equals(other.containers.keySet())) return false;
            for (Map.Entry<String, VSlot[]> e : containers.entrySet()) {
                final VSlot[] a = e.getValue();
                final VSlot[] b = other.containers.get(e.getKey());
                if (a == null || b == null || a.length != b.length) return false;
                for (int i = 0; i < a.length; i++) if (!sameSlot(a[i], b[i])) return false;
            }
            return true;
        }
    }

    private static final class Job {
        final Plan plan;
        final Done done;
        final Screen host;
        final boolean visible;
        final Virtual virtual;
        final Map<String, ContainerRecord> byKey = new HashMap<>();
        final Deque<Op> forward = new ArrayDeque<>();
        final Deque<Op> undo = new ArrayDeque<>();
        int moveIndex;
        int doneMoves;
        int opsLeftInMove;
        long moved;
        boolean rollingBack;
        boolean verifying;
        boolean finished;
        boolean waiting;
        String failureReason = "";
        boolean rollbackFailed;
        int verifyRemaining;
        boolean verifyFailed;
        final List<ContainerRecord> verifyRecords = new ArrayList<>();
        final long startedMs = System.currentTimeMillis();
        int batches;

        Job(Plan plan, Done done, Screen host, boolean visible) {
            this.plan = plan;
            this.done = done;
            this.host = host;
            this.visible = visible;
            this.virtual = new Virtual(plan.records);
            for (ContainerRecord rec : plan.records) byKey.put(rec.key(), rec);
        }

        void start(Minecraft mc) {
            postProgress(mc, 0, plan.moves);
            next(mc);
        }

        void next(Minecraft mc) {
            if (finished || waiting || verifying) return;
            if (rollingBack) {
                nextRollback(mc);
                return;
            }
            while (true) {
                if (stopRequested) {
                    startRollback("stopped", mc);
                    return;
                }
                if (!forward.isEmpty()) {
                    submit(nextBatch(), mc);
                    return;
                }
                if (moveIndex >= plan.sortPlan.moves().size()) {
                    startFinalVerify(mc);
                    return;
                }
                final GlobalSortPlan.Move mv = plan.sortPlan.moves().get(moveIndex++);
                final String bad = virtual.validateMove(mv);
                if (bad != null) {
                    XutLog.warn("sort plan validation failed at move " + moveIndex + ": " + bad);
                    startRollback(bad, mc);
                    return;
                }
                expand(mv);
                opsLeftInMove = forward.size();
                if (opsLeftInMove <= 0) {
                    doneMoves++;
                    postProgress(mc, doneMoves, plan.moves);
                    continue;
                }
                submit(nextBatch(), mc);
                return;
            }
        }

        private Op nextBatch() {
            final Op first = forward.pollFirst();
            if (first == null) return null;
            final String key = first.containerKey();
            final int limit = Math.min(8, Math.max(1, opsLeftInMove));
            if (limit <= 1 || key == null) return first;
            final List<Op> group = new ArrayList<>();
            group.add(first);
            while (group.size() < limit && !forward.isEmpty()) {
                final Op peek = forward.peekFirst();
                if (peek == null || !key.equals(peek.containerKey())) break;
                group.add(forward.pollFirst());
            }
            return group.size() == 1 ? first : new BatchOp(key, group);
        }

        void expand(GlobalSortPlan.Move mv) {
            final boolean same = mv.sourceContainer().equals(mv.targetContainer());
            if (same) {
                if (mv.kind() == MoveKind.SWAP) {
                    final VSlot src = virtual.at(false, mv.sourceContainer(), mv.sourceSlot());
                    final VSlot dst = virtual.at(false, mv.sourceContainer(), mv.targetSlot());
                    forward.addLast(new DirectOp(mv.sourceContainer(), mv.sourceSlot(), mv.targetSlot(),
                            src == null ? 0 : src.count, mv.kind(), dst == null ? 0 : dst.count));
                } else {
                    forward.addLast(new DirectOp(mv.sourceContainer(), mv.sourceSlot(), mv.targetSlot(), mv.count(), mv.kind(), 0));
                }
                return;
            }
            if (mv.kind() == MoveKind.SWAP) {
                final VSlot src = virtual.at(false, mv.sourceContainer(), mv.sourceSlot());
                final VSlot dst = virtual.at(false, mv.targetContainer(), mv.targetSlot());
                final long countA = src == null ? 0 : src.count;
                final long countB = dst == null ? 0 : dst.count;
                forward.addLast(new TransferOp(mv.sourceContainer(), mv.sourceSlot(), false, "", -1, true, countA));
                forward.addLast(new SwapTempOp(mv.targetContainer(), mv.targetSlot()));
                forward.addLast(new TransferOp("", -1, true, mv.sourceContainer(), mv.sourceSlot(), false, countB));
                return;
            }
            forward.addLast(new TransferOp(mv.sourceContainer(), mv.sourceSlot(), false, "", -1, true, mv.count()));
            forward.addLast(new TransferOp("", -1, true, mv.targetContainer(), mv.targetSlot(), false, mv.count()));
        }

        void submit(Op op, Minecraft mc) {
            final ContainerRecord rec = byKey.get(op.containerKey());
            if (rec == null) {
                startRollback("missing_container", mc);
                return;
            }
            if (!ContainerTargets.reachable(mc, rec)) {
                startRollback("unreachable", mc);
                return;
            }
            final BlockPos pos = new BlockPos(rec.x, rec.y, rec.z).immutable();
            final Virtual before = virtual.copy();
            final InteractionEngine.Task task = op instanceof BatchOp batch
                    ? new BatchOpTask(this, batch, before) : new OpTask(this, op, before);
            final InteractionEngine.Request request = new InteractionEngine.Request(pos, StealthBackend.blockUseOpener(pos),
                    task, (success, reason, movedCount) -> onDone(op, success, reason, movedCount),
                    visible, host, false);
            waiting = true;
            batches++;
            XutLog.debug("sort batch #" + batches + " " + op.describe() + " @ " + pos);
            if (!InteractionEngine.submit(request)) {
                waiting = false;
                startRollback("submit_failed", mc);
            }
        }

        void onDone(Op op, boolean success, String reason, int movedCount) {
            waiting = false;
            final Minecraft mc = Minecraft.getInstance();
            if (mc == null) {
                finish(false, "no_player", moved);
                return;
            }
            if (!success && reason != null) {
                XutLog.warn("sort batch failed " + op.describe() + ": " + reason);
            }

            if (System.currentTimeMillis() - startedMs > 120_000L && !rollingBack) {
                XutLog.warn("global sort timeout after " + batches + " batches; rolling back");
                startRollback("sort_timeout", mc);
                return;
            }
            if (rollingBack) {
                if (!success) {
                    rollbackFailed = true;
                    XutLog.warn("sort rollback step failed " + op.describe() + ": " + reason);
                } else {
                    virtual.apply(op);
                }
                next(mc);
                return;
            }
            int applied = 0;
            if (op instanceof BatchOp batch) {
                for (int i = 0; i < batch.executed && i < batch.ops.size(); i++) {
                    final Op sub = batch.ops.get(i);
                    virtual.apply(sub);
                    undo.addLast(sub.inverse());
                    applied++;
                }
                moved += batch.moved;
            } else if (success) {

                virtual.apply(op);
                undo.addLast(op.inverse());
                moved += op.countForMove();
                applied = 1;
            }
            if (!success) {
                startRollback(reason == null || reason.isEmpty() ? "step_failed" : reason, mc);
                return;
            }
            if (opsLeftInMove > 0) opsLeftInMove -= applied;
            if (opsLeftInMove <= 0) {
                doneMoves++;
                postProgress(mc, doneMoves, plan.moves);
            }
            next(mc);
        }

        void startRollback(String reason, Minecraft mc) {
            if (rollingBack) return;
            rollingBack = true;
            failureReason = reason == null ? "failed" : reason;
            forward.clear();
            opsLeftInMove = 0;
            XutLog.info("global sort rollback start: " + failureReason + " undo=" + undo.size());
            if (undo.isEmpty()) {
                finish(false, failureReason, moved);
            } else {
                nextRollback(mc);
            }
        }

        void nextRollback(Minecraft mc) {
            if (finished) return;
            if (waiting) return;
            if (undo.isEmpty()) {
                if (!virtual.temp.empty()) rollbackFailed = true;
                finish(false, rollbackFailed ? "rollback_failed" : failureReason, moved);
                return;
            }
            final Op inv = undo.pollLast();
            final ContainerRecord rec = byKey.get(inv.containerKey());
            if (rec == null || !ContainerTargets.reachable(mc, rec)) {
                rollbackFailed = true;
                XutLog.warn("sort rollback skipped unreachable " + inv.describe());
                nextRollback(mc);
                return;
            }
            final BlockPos pos = new BlockPos(rec.x, rec.y, rec.z).immutable();
            final Virtual before = virtual.copy();
            final InteractionEngine.Request request = new InteractionEngine.Request(pos, StealthBackend.blockUseOpener(pos),
                    new OpTask(this, inv, before), (success, reason, movedCount) -> onDone(inv, success, reason, movedCount),
                    visible, host, false);
            waiting = true;
            if (!InteractionEngine.submit(request)) {
                waiting = false;
                rollbackFailed = true;
                nextRollback(mc);
            }
        }

        void startFinalVerify(Minecraft mc) {
            if (verifying) return;
            verifying = true;
            verifyRemaining = plan.records.size();
            verifyFailed = false;
            verifyRecords.clear();
            if (verifyRemaining <= 0) {
                finishVerify(mc);
                return;
            }
            postVerifyProgress(mc);
            for (final ContainerRecord rec : plan.records) {
                final BlockPos pos = new BlockPos(rec.x, rec.y, rec.z).immutable();
                final InteractionEngine.Request request = new InteractionEngine.Request(pos, StealthBackend.blockUseOpener(pos),
                        new RefreshTask(), (success, reason, movedCount) -> {
                            if (!success) verifyFailed = true;
                            if (rec != null) verifyRecords.add(rec);
                            verifyRemaining--;
                            if (verifyRemaining <= 0) finishVerify(mc);
                        }, false, host, true);
                InteractionEngine.submit(request);
            }
        }

        void finishVerify(Minecraft mc) {
            if (verifyFailed) {
                finish(false, "verify_failed", moved);
                return;
            }
            final List<ContainerRecord> fresh = new ArrayList<>();
            for (ContainerRecord old : plan.records) {
                final ContainerRecord rec = ContainerDatabase.findAny(old.x, old.y, old.z);
                if (rec == null) {
                    finish(false, "verify_missing", moved);
                    return;
                }
                fresh.add(rec);
            }
            final Virtual actual = new Virtual(fresh);
            if (!virtual.temp.empty()) {
                finish(false, "temp_not_empty", moved);
                return;
            }
            if (!actual.sameAs(virtual)) {
                XutLog.warn("sort final layout mismatch after execution");
                finish(false, "verify_failed", moved);
                return;
            }
            finish(true, "", moved);
        }

        void finish(boolean success, String reason, long movedCount) {
            if (finished) return;
            finished = true;
            waiting = false;
            running = false;
            job = null;
            InteractionEngine.setInputLocked(false);
            XutLog.info("global sort finish success=" + success + " reason=" + reason + " moved=" + movedCount
                    + " moves=" + doneMoves + "/" + plan.moves);
            try {
                done.onDone(success, reason == null ? "" : reason, movedCount);
            } catch (Throwable t) {
                XutLog.warn("sort done callback failed: " + t);
            }
        }

        void postProgress(Minecraft mc, int current, int total) {
            if (mc == null || mc.player == null) return;
            try {
                final int pct = total <= 0 ? 100 : Math.max(0, Math.min(100, (int) Math.round(100.0D * current / total)));
                mc.player.displayClientMessage(Component.translatable("xuniterm.ui.sort.progress",
                        Component.literal(String.valueOf(pct))), true);
            } catch (Throwable ignored) {

            }
        }

        void postVerifyProgress(Minecraft mc) {
            if (mc == null || mc.player == null) return;
            try {
                mc.player.displayClientMessage(Component.translatable("xuniterm.ui.sort.verifying"), true);
            } catch (Throwable ignored) {

            }
        }
    }

    private static final class OpTask implements InteractionEngine.Task {
        private final Job job;
        private final Op op;
        private final Virtual before;
        private final Virtual after;

        OpTask(Job job, Op op, Virtual before) {
            this.job = job;
            this.op = op;
            this.before = before;
            this.after = before.copy();
            this.after.apply(op);
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final int moved = executeSingle(s, op, before, after, job.plan.tempInvIndex);
            if (moved < 0) return;

            if (!s.cursorEmpty()) {
                XutLog.warn("sort op left cursor stack; aborting: " + op.describe());
                s.fail("cursor_left");
                return;
            }
            s.complete(true, "", moved);
        }

        static int executeSingle(InteractionEngine.Session s, Op op, Virtual before, Virtual after, int tempInvIndex) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            if (mc == null || mc.player == null || menu == null) {
                s.fail("no_menu");
                return -1;
            }
            final int tempMenu = MenuSlots.menuSlotForInv(menu, tempInvIndex);
            if (op instanceof TransferOp t) {
                final boolean fromTemp = t.fromTemp;
                final int containerSlot = fromTemp ? t.toSlot : t.fromSlot;
                if (tempMenu < 0 || containerSlot < 0 || containerSlot >= menu.slots.size()) {
                    s.fail("bad_slot");
                    return -1;
                }
                if (!checkTemp(menu, tempMenu, before) || !checkContainer(menu, containerSlot, before, t.containerKey())) {
                    s.fail("state_changed");
                    return -1;
                }
                final int fromSlot = fromTemp ? tempMenu : containerSlot;
                final int toSlot = fromTemp ? containerSlot : tempMenu;
                final boolean ok = InventoryOps.moveExactToSlots(mc, menu, fromSlot, List.of(toSlot), (int) t.count);
                if (!ok) {
                    if (checkTemp(menu, tempMenu, after) && checkContainerSlot(menu, containerSlot, after, t.containerKey())) {
                        return (int) Math.min(Integer.MAX_VALUE, t.count);
                    }
                    s.fail("step_failed");
                    return -1;
                }
                if (!checkTemp(menu, tempMenu, after) || !checkContainerSlot(menu, containerSlot, after, t.containerKey())) {
                    s.fail("move_mismatch");
                    return -1;
                }
                return (int) Math.min(Integer.MAX_VALUE, t.count);
            }
            if (op instanceof SwapTempOp sw) {
                final int containerSlot = sw.slot;
                if (tempMenu < 0 || containerSlot < 0 || containerSlot >= menu.slots.size()) {
                    s.fail("bad_slot");
                    return -1;
                }
                if (!checkTemp(menu, tempMenu, before) || !checkContainerSlot(menu, containerSlot, before, sw.container)) {
                    s.fail("state_changed");
                    return -1;
                }
                final ItemStack targetStack = menu.slots.get(containerSlot).getItem();
                final ItemStack tempStack = menu.slots.get(tempMenu).getItem();
                final boolean ok = InventoryOps.swapSlots(mc, menu, containerSlot, tempMenu,
                        StackIds.identityKey(tempStack), StackIds.identityKey(targetStack));
                if (!ok) {
                    if (checkTemp(menu, tempMenu, after) && checkContainerSlot(menu, containerSlot, after, sw.container)) {
                        return 0;
                    }
                    s.fail("swap_failed");
                    return -1;
                }
                if (!checkTemp(menu, tempMenu, after) || !checkContainerSlot(menu, containerSlot, after, sw.container)) {
                    s.fail("swap_mismatch");
                    return -1;
                }
                return 0;
            }
            if (op instanceof DirectOp d) {
                final int from = d.fromSlot;
                final int to = d.toSlot;
                if (from < 0 || to < 0 || from >= menu.slots.size() || to >= menu.slots.size()) {
                    s.fail("bad_slot");
                    return -1;
                }
                if (!checkContainerSlot(menu, from, before, d.container) || !checkContainerSlot(menu, to, before, d.container)) {
                    s.fail("state_changed");
                    return -1;
                }
                final boolean ok;
                if (d.kind == MoveKind.SWAP) {
                    ok = InventoryOps.swapSlots(mc, menu, from, to, null, null);
                } else {
                    ok = InventoryOps.moveExactToSlots(mc, menu, from, List.of(to), (int) d.count);
                }
                if (!ok) {
                    if (checkContainerSlot(menu, from, after, d.container) && checkContainerSlot(menu, to, after, d.container)) {
                        return (int) Math.min(Integer.MAX_VALUE, d.countForMove());
                    }
                    s.fail("step_failed");
                    return -1;
                }
                if (!checkContainerSlot(menu, from, after, d.container) || !checkContainerSlot(menu, to, after, d.container)) {
                    s.fail("move_mismatch");
                    return -1;
                }
                return (int) Math.min(Integer.MAX_VALUE, d.countForMove());
            }
            s.fail("bad_op");
            return -1;
        }

        private static boolean checkTemp(AbstractContainerMenu menu, int tempMenu, Virtual state) {
            if (tempMenu < 0 || tempMenu >= menu.slots.size()) return false;
            return state.matches(state.temp, menu.slots.get(tempMenu).getItem());
        }

        private static boolean checkContainer(AbstractContainerMenu menu, int containerSlot, Virtual state, String key) {
            return state.matches(state.at(false, key, containerSlot), menu.slots.get(containerSlot).getItem());
        }

        private static boolean checkContainerSlot(AbstractContainerMenu menu, int slot, Virtual state, String key) {
            if (slot < 0 || slot >= menu.slots.size()) return false;
            return state.matches(state.at(false, key, slot), menu.slots.get(slot).getItem());
        }

        @Override
        public boolean flushCursor(InteractionEngine.Session s) {
            final AbstractContainerMenu menu = s.menu();
            if (menu == null) return false;
            final Minecraft mc = s.mc();
            final int tempMenu = MenuSlots.menuSlotForInv(menu, job.plan.tempInvIndex);
            if (!menu.getCarried().isEmpty() && tempMenu >= 0 && menu.slots.get(tempMenu).getItem().isEmpty()) {
                s.clickSlot(tempMenu, 0);
            }
            if (!menu.getCarried().isEmpty() && op.containerKey() != null) {
                final int slot = op instanceof TransferOp t ? (t.fromTemp ? t.toSlot : t.fromSlot)
                        : (op instanceof SwapTempOp sw ? sw.slot : (op instanceof DirectOp d ? d.fromSlot : -1));
                if (slot >= 0 && slot < menu.slots.size()) {
                    final ItemStack target = menu.slots.get(slot).getItem();
                    final String key = StackIds.identityKey(menu.getCarried());
                    if (target.isEmpty() || (key.equals(StackIds.identityKey(target))
                            && target.getCount() + menu.getCarried().getCount() <= target.getMaxStackSize())) {
                        s.clickSlot(slot, 0);
                    }
                }
            }
            return menu.getCarried().isEmpty();
        }
    }

    private static final class BatchOpTask implements InteractionEngine.Task {
        private final Job job;
        private final BatchOp batch;
        private final Virtual before;
        private final Virtual cursorState;
        private int index;

        BatchOpTask(Job job, BatchOp batch, Virtual before) {
            this.job = job;
            this.batch = batch;
            this.before = before;
            this.cursorState = before.copy();
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            step(s);
        }

        @Override
        public void onTick(InteractionEngine.Session s) {
            if (!s.isFinishing()) step(s);
        }

        private void step(InteractionEngine.Session s) {
            if (index >= batch.ops.size()) {
                s.complete(true, "", batch.moved);
                return;
            }
            final Op sub = batch.ops.get(index);
            final Virtual opBefore = cursorState.copy();
            final Virtual opAfter = opBefore.copy();
            opAfter.apply(sub);
            final int moved = OpTask.executeSingle(s, sub, opBefore, opAfter, job.plan.tempInvIndex);
            if (moved < 0) return;
            if (!s.cursorEmpty()) {

                XutLog.warn("sort batch step left cursor stack; aborting batch: " + sub.describe());
                s.fail("cursor_left");
                return;
            }
            cursorState.apply(sub);
            batch.executed++;
            batch.moved += moved;
            index++;
            if (index >= batch.ops.size()) s.complete(true, "", batch.moved);
        }

        @Override
        public boolean flushCursor(InteractionEngine.Session s) {
            final AbstractContainerMenu menu = s.menu();
            if (menu == null) return false;
            final int tempMenu = MenuSlots.menuSlotForInv(menu, job.plan.tempInvIndex);
            if (!menu.getCarried().isEmpty() && tempMenu >= 0 && menu.slots.get(tempMenu).getItem().isEmpty()) {
                s.clickSlot(tempMenu, 0);
            }
            final Op sub = index < batch.ops.size() ? batch.ops.get(index)
                    : (batch.ops.isEmpty() ? null : batch.ops.get(batch.ops.size() - 1));
            if (!menu.getCarried().isEmpty() && sub != null) {
                final int slot = sub instanceof TransferOp t ? (t.fromTemp ? t.toSlot : t.fromSlot)
                        : (sub instanceof SwapTempOp sw ? sw.slot : (sub instanceof DirectOp d ? d.fromSlot : -1));
                if (slot >= 0 && slot < menu.slots.size()) {
                    final ItemStack target = menu.slots.get(slot).getItem();
                    final String key = StackIds.identityKey(menu.getCarried());
                    if (target.isEmpty() || (key.equals(StackIds.identityKey(target))
                            && target.getCount() + menu.getCarried().getCount() <= target.getMaxStackSize())) {
                        s.clickSlot(slot, 0);
                    }
                }
            }
            return menu.getCarried().isEmpty();
        }
    }

}
