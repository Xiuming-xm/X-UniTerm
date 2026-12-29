package com.xiuming.xuniterm.api.sort;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class CrossSortPlanner {
    private CrossSortPlanner() {}

    public static CrossSortPlan plan(List<CrossContainer> containers, CrossSortPolicy policy) {
        if (containers == null || containers.isEmpty() || policy == null) {
            return new CrossSortPlan(List.of(), 0, true, CrossSortPlan.SKIP_INVALID);
        }
        final int n = containers.size();
        final List<List<SlotSnapshot>> state = new ArrayList<>(n);
        long expectedTotal = 0;
        for (CrossContainer c : containers) {
            if (c == null) return new CrossSortPlan(List.of(), 0, true, CrossSortPlan.SKIP_INVALID);
            final List<SlotSnapshot> copy = new ArrayList<>(c.slots());
            state.add(copy);
            for (SlotSnapshot s : copy) {
                if (s == null || s.slot() < 0 || s.count() < 0) return new CrossSortPlan(List.of(), 0, true, CrossSortPlan.SKIP_INVALID);
                expectedTotal += s.count();
            }
        }
        int main = -1;
        for (int i = 0; i < n; i++) if (containers.get(i).mainChest()) { main = i; break; }

        final List<CrossSortPlan.Move> moves = new ArrayList<>();
        final Set<Integer> involved = new HashSet<>();
        for (int si = 0; si < n; si++) {
            if (si == main) continue;
            final List<SlotSnapshot> src = state.get(si);
            for (int s = 0; s < src.size(); s++) {
                SlotSnapshot cur = src.get(s);
                if (cur == null || cur.locked() || cur.count() <= 0 || cur.identity() == null) continue;
                int guard = 0;
                while (cur.count() > 0 && guard++ < 64) {
                    final Target target = findTarget(containers, state, si, main, cur, policy);
                    if (target == null) break;
                    final long move = Math.min(cur.count(), target.free);
                    if (move <= 0) break;
                    if (target.targetSlot < 0) break;
                    final Set<Integer> nextInvolved = new HashSet<>(involved);
                    nextInvolved.add(si);
                    nextInvolved.add(target.container);
                    if (nextInvolved.size() > policy.maxContainers()) break;
                    involved.addAll(nextInvolved);
                    moves.add(new CrossSortPlan.Move(containers.get(si).key(), cur.slot(), containers.get(target.container).key(),
                            target.targetSlot, cur.identity().key(), move,
                            target.sameIdentity ? MoveKind.MERGE_INTO : MoveKind.MOVE_TO_EMPTY));
                    final List<SlotSnapshot> tgt = state.get(target.container);
                    final SlotSnapshot ts = tgt.get(target.index);
                    final SlotSnapshot ns = new SlotSnapshot(ts.slot(), cur.identity(), ts.count() + move,
                            target.sameIdentity ? ts.maxStackSize() : cur.maxStackSize(), false);
                    tgt.set(target.index, ns);
                    cur = new SlotSnapshot(cur.slot(), cur.identity(), cur.count() - move, cur.maxStackSize(), cur.locked());
                    src.set(s, cur);
                }
            }
        }
        if (moves.isEmpty()) return new CrossSortPlan(List.of(), expectedTotal, true, CrossSortPlan.SKIP_NONE);
        final CrossSortPlan result = new CrossSortPlan(moves, expectedTotal, false, CrossSortPlan.SKIP_NONE);
        if (policy.maxClicks() >= 0 && result.estimatedClicks() > policy.maxClicks()) {
            return new CrossSortPlan(List.of(), expectedTotal, true, CrossSortPlan.SKIP_BUDGET);
        }
        return result;
    }

    private static final class Target {
        int container;
        int index;
        int targetSlot;
        long free;
        boolean sameIdentity;
    }

    private static Target findTarget(List<CrossContainer> containers, List<List<SlotSnapshot>> state, int source,
                                     int main, SlotSnapshot stack, CrossSortPolicy policy) {
        if (policy.mainOnly()) {
            if (main < 0 || main == source) return null;
            final Target out = findInContainer(containers, state, main, stack, policy);
            return out;
        }

        for (int ci = 0; ci < containers.size(); ci++) {
            if (ci == source) continue;
            final List<SlotSnapshot> slots = state.get(ci);
            for (int s = 0; s < slots.size(); s++) {
                final SlotSnapshot t = slots.get(s);
                if (t == null || t.locked() || t.identity() == null || !t.identity().equals(stack.identity())) continue;
                if (t.maxStackSize() <= t.count()) continue;
                final Target out = new Target();
                out.container = ci;
                out.index = s;
                out.targetSlot = t.slot();
                out.free = t.maxStackSize() - t.count();
                out.sameIdentity = true;
                return out;
            }
        }

        if (policy.allowMainChestWhitelist() && main >= 0 && main != source && whitelisted(stack.identity(), policy.whitelist())) {
            final List<SlotSnapshot> slots = state.get(main);
            for (int s = 0; s < slots.size(); s++) {
                final SlotSnapshot t = slots.get(s);
                if (t == null || t.locked() || t.count() > 0) continue;
                final Target out = new Target();
                out.container = main;
                out.index = s;
                out.targetSlot = t.slot();
                out.free = Math.max(1, stack.maxStackSize());
                out.sameIdentity = false;
                return out;
            }
        }
        return null;
    }

    private static Target findInContainer(List<CrossContainer> containers, List<List<SlotSnapshot>> state, int ci,
                                          SlotSnapshot stack, CrossSortPolicy policy) {
        final List<SlotSnapshot> slots = state.get(ci);
        for (int s = 0; s < slots.size(); s++) {
            final SlotSnapshot t = slots.get(s);
            if (t == null || t.locked() || t.identity() == null || !t.identity().equals(stack.identity())) continue;
            if (t.maxStackSize() <= t.count()) continue;
            final Target out = new Target();
            out.container = ci;
            out.index = s;
            out.targetSlot = t.slot();
            out.free = t.maxStackSize() - t.count();
            out.sameIdentity = true;
            return out;
        }
        if (policy.allowMainChestWhitelist() && whitelisted(stack.identity(), policy.whitelist())) {
            for (int s = 0; s < slots.size(); s++) {
                final SlotSnapshot t = slots.get(s);
                if (t == null || t.locked() || t.count() > 0) continue;
                final Target out = new Target();
                out.container = ci;
                out.index = s;
                out.targetSlot = t.slot();
                out.free = Math.max(1, stack.maxStackSize());
                out.sameIdentity = false;
                return out;
            }
        }
        return null;
    }

    private static boolean whitelisted(com.xiuming.xuniterm.api.model.ItemIdentity id, List<String> whitelist) {
        if (id == null || whitelist == null || whitelist.isEmpty()) return false;
        for (String w : whitelist) {
            if (w == null || w.isEmpty()) continue;
            if (w.equals(id.key()) || w.equals(id.itemId())) return true;
        }
        return false;
    }
}
