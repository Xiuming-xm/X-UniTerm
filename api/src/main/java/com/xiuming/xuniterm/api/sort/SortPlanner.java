package com.xiuming.xuniterm.api.sort;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.xiuming.xuniterm.api.model.ItemIdentity;
import com.xiuming.xuniterm.api.model.Saturated;

public final class SortPlanner {
    public static final String SKIP_NONE = "";
    public static final String SKIP_BUDGET = "budget_exceeded";
    public static final String SKIP_INVALID = "invalid_snapshot";
    public static final String SKIP_PLAN = "invalid_plan";

    private record StackDesc(ItemIdentity identity, long count, int cap, int originalSlot) {}

    private SortPlanner() {}

    public static SortPlan plan(List<SlotSnapshot> input, SortPolicy policy) {
        if (input == null || policy == null) return invalid(List.of(), 0);
        List<SlotSnapshot> base = new ArrayList<>(input);
        base.sort(Comparator.comparingInt(SlotSnapshot::slot));
        for (int i = 0; i < base.size(); i++) {
            SlotSnapshot s = base.get(i);
            if (s == null || s.slot() < 0 || s.count() < 0) return invalid(base, total(base));
            if (s.identity() == null && s.count() != 0) return invalid(base, total(base));
            if (s.count() > 0 && s.maxStackSize() <= 0) return invalid(base, total(base));
            if (i > 0 && base.get(i - 1).slot() == s.slot()) return invalid(base, total(base));
        }

        long expectedTotal = total(base);
        int n = base.size();
        List<Integer> positions = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (!base.get(i).locked()) positions.add(i);
        }

        ItemIdentity[] ids = new ItemIdentity[n];
        long[] cnt = new long[n];
        int[] cap = new int[n];
        for (int i = 0; i < n; i++) {
            ids[i] = base.get(i).identity();
            cnt[i] = base.get(i).count();
            cap[i] = base.get(i).maxStackSize();
        }

        boolean hasMovable = false;
        for (int p : positions) {
            if (ids[p] != null && cnt[p] > 0) { hasMovable = true; break; }
        }
        if (!hasMovable) return new SortPlan(List.of(), base, expectedTotal, true, SKIP_NONE, 0);

        List<SortMove> moves = new ArrayList<>();

        Map<ItemIdentity, List<Integer>> groups = new LinkedHashMap<>();
        for (int p : positions) {
            if (ids[p] != null && cnt[p] > 0) groups.computeIfAbsent(ids[p], k -> new ArrayList<>()).add(p);
        }
        for (List<Integer> list : groups.values()) {
            boolean stackable = true;
            for (int idx : list) {
                if (cap[idx] <= 1 || cnt[idx] > (long) cap[idx]) { stackable = false; break; }
            }
            if (!stackable) continue;

            for (int a = 0; a < list.size(); a++) {
                int ri = list.get(a);
                if (cnt[ri] <= 0) continue;
                long free = (long) cap[ri] - cnt[ri];
                for (int b = a + 1; b < list.size() && free > 0; b++) {
                    int di = list.get(b);
                    if (cnt[di] <= 0) continue;
                    long move = Math.min(free, cnt[di]);
                    if (move <= 0) continue;
                    moves.add(new SortMove(base.get(di).slot(), base.get(ri).slot(), move, MoveKind.MERGE_INTO));
                    cnt[ri] += move;
                    cnt[di] -= move;
                    free -= move;
                    if (cnt[di] == 0) { ids[di] = null; cap[di] = 0; }
                }
            }
        }

        List<StackDesc> stacks = new ArrayList<>();
        for (int p : positions) {
            if (ids[p] != null && cnt[p] > 0) stacks.add(new StackDesc(ids[p], cnt[p], cap[p], base.get(p).slot()));
        }

        if (policy.key() == SortKey.STACK_QUANTITY) {
            stacks.sort((x, y) -> {
                int c = compareLong(x.count, y.count, policy.order());
                if (c != 0) return c;
                c = x.identity.itemId().compareTo(y.identity.itemId());
                if (c != 0) return c;
                c = x.identity.key().compareTo(y.identity.key());
                if (c != 0) return c;
                return Integer.compare(x.originalSlot, y.originalSlot);
            });
        } else {
            Map<ItemIdentity, List<StackDesc>> byIdentity = new LinkedHashMap<>();
            for (StackDesc s : stacks) byIdentity.computeIfAbsent(s.identity, k -> new ArrayList<>()).add(s);
            Map<ItemIdentity, Long> totals = new HashMap<>();
            Map<ItemIdentity, Integer> stackCounts = new HashMap<>();
            for (Map.Entry<ItemIdentity, List<StackDesc>> e : byIdentity.entrySet()) {
                long t = 0;
                for (StackDesc s : e.getValue()) t = Saturated.add(t, s.count);
                totals.put(e.getKey(), t);
                stackCounts.put(e.getKey(), e.getValue().size());
            }
            List<ItemIdentity> order = new ArrayList<>(byIdentity.keySet());
            order.sort((a, b) -> SortOrdering.compare(a, totals.get(a), stackCounts.get(a),
                    b, totals.get(b), stackCounts.get(b), policy));

            List<StackDesc> ordered = new ArrayList<>(stacks.size());
            for (ItemIdentity id : order) {
                List<StackDesc> g = byIdentity.get(id);
                g.sort((x, y) -> {
                    int c = Long.compare(y.count, x.count);
                    if (c != 0) return c;
                    return Integer.compare(x.originalSlot, y.originalSlot);
                });
                ordered.addAll(g);
            }
            stacks = ordered;
        }

        int m = positions.size();
        ItemIdentity[] tIds = new ItemIdentity[m];
        long[] tCnt = new long[m];
        int[] tCap = new int[m];
        for (int i = 0; i < m && i < stacks.size(); i++) {
            StackDesc d = stacks.get(i);
            tIds[i] = d.identity;
            tCnt[i] = d.count;
            tCap[i] = d.cap;
        }

        boolean failed = false;
        for (int i = 0; i < m && !failed; i++) {
            int pi = positions.get(i);
            if (tIds[i] == null) {
                if (ids[pi] == null || cnt[pi] == 0) continue;
                failed = true;
                break;
            }
            if (ids[pi] != null && ids[pi].equals(tIds[i]) && cnt[pi] == tCnt[i] && cap[pi] == tCap[i]) continue;

            int j = findMatch(ids, cnt, cap, positions, i + 1, tIds[i], tCnt[i], tCap[i]);
            if (j < 0) { failed = true; break; }
            int pj = positions.get(j);

            if (ids[pi] == null || cnt[pi] == 0) {
                moves.add(new SortMove(base.get(pj).slot(), base.get(pi).slot(), tCnt[i], MoveKind.MOVE_TO_EMPTY));
                ids[pi] = ids[pj];
                cnt[pi] = cnt[pj];
                cap[pi] = cap[pj];
                ids[pj] = null;
                cnt[pj] = 0;
                cap[pj] = 0;
            } else {
                moves.add(new SortMove(base.get(pi).slot(), base.get(pj).slot(), tCnt[i], MoveKind.SWAP));
                ItemIdentity xid = ids[pi];
                long xc = cnt[pi];
                int xcap = cap[pi];
                ids[pi] = ids[pj];
                cnt[pi] = cnt[pj];
                cap[pi] = cap[pj];
                ids[pj] = xid;
                cnt[pj] = xc;
                cap[pj] = xcap;
            }
        }

        int clicks = estimated(moves);
        if (failed) return new SortPlan(List.of(), base, expectedTotal, true, SKIP_PLAN, clicks);

        List<SlotSnapshot> finalSnapshots = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            SlotSnapshot orig = base.get(i);
            if (orig.locked()) {
                finalSnapshots.add(orig);
            } else if (ids[i] == null || cnt[i] <= 0) {
                finalSnapshots.add(new SlotSnapshot(orig.slot(), null, 0, 0, false));
            } else {
                finalSnapshots.add(new SlotSnapshot(orig.slot(), ids[i], cnt[i], cap[i], false));
            }
        }

        if (policy.maxClicks() >= 0 && clicks > policy.maxClicks()) {
            return new SortPlan(List.of(), base, expectedTotal, true, SKIP_BUDGET, clicks);
        }

        if (moves.isEmpty()) {
            return new SortPlan(List.of(), finalSnapshots, expectedTotal, true, SKIP_NONE, 0);
        }

        SortSimulator.Result sim = SortSimulator.apply(base, moves);
        if (!sim.ok() || sim.total() != expectedTotal || !sameSnapshots(sim.snapshots(), finalSnapshots)) {
            return new SortPlan(List.of(), base, expectedTotal, true, SKIP_PLAN, clicks);
        }

        return new SortPlan(moves, finalSnapshots, expectedTotal, false, SKIP_NONE, clicks);
    }

    private static int findMatch(ItemIdentity[] ids, long[] cnt, int[] cap, List<Integer> positions,
                                 int from, ItemIdentity identity, long count, int c) {
        for (int j = from; j < positions.size(); j++) {
            int p = positions.get(j);
            if (ids[p] != null && ids[p].equals(identity) && cnt[p] == count && cap[p] == c) return j;
        }
        return -1;
    }

    private static int estimated(List<SortMove> moves) {
        int clicks = 0;
        for (SortMove m : moves) clicks += m.kind() == MoveKind.SWAP ? 3 : 2;
        return clicks;
    }

    private static int compareLong(long a, long b, SortOrder order) {
        int c = Long.compare(a, b);
        return order == SortOrder.DESC ? -c : c;
    }

    private static boolean sameSnapshots(List<SlotSnapshot> a, List<SlotSnapshot> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            SlotSnapshot x = a.get(i);
            SlotSnapshot y = b.get(i);
            if (x.slot() != y.slot() || x.count() != y.count() || x.maxStackSize() != y.maxStackSize() || x.locked() != y.locked()) return false;
            if (x.identity() == null ? y.identity() != null : !x.identity().equals(y.identity())) return false;
        }
        return true;
    }

    private static long total(List<SlotSnapshot> snapshots) {
        long t = 0;
        for (SlotSnapshot s : snapshots) {
            if (s != null && s.count() > 0) t = Saturated.add(t, s.count());
        }
        return t;
    }

    private static SortPlan invalid(List<SlotSnapshot> snapshots, long total) {
        return new SortPlan(List.of(), snapshots, total, true, SKIP_INVALID, 0);
    }
}
