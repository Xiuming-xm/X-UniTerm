package com.xiuming.xuniterm.api.sort;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.xiuming.xuniterm.api.model.ItemIdentity;

public final class GlobalSortPlanner {

    public record Container(String key, List<SlotSnapshot> slots) {
        public Container {
            if (key == null) key = "";
            slots = slots == null ? List.of() : List.copyOf(slots);
        }
    }

    private record SlotRef(String container, int slot) {}

    private GlobalSortPlanner() {}

    public static GlobalSortPlan plan(List<Container> containers, SortPolicy policy) {
        if (containers == null || containers.isEmpty() || policy == null) {
            return new GlobalSortPlan(List.of(), 0, true, GlobalSortPlan.SKIP_INVALID);
        }
        final List<SlotSnapshot> virtual = new ArrayList<>();
        final List<SlotRef> refs = new ArrayList<>();
        int virtualSlot = 0;
        for (Container c : containers) {
            if (c == null) return new GlobalSortPlan(List.of(), 0, true, GlobalSortPlan.SKIP_INVALID);
            final List<SlotSnapshot> slots = new ArrayList<>(c.slots());
            slots.sort(Comparator.comparingInt(SlotSnapshot::slot));
            for (SlotSnapshot s : slots) {
                if (s == null || s.slot() < 0 || s.count() < 0) {
                    return new GlobalSortPlan(List.of(), 0, true, GlobalSortPlan.SKIP_INVALID);
                }
                if (s.identity() == null && s.count() != 0) {
                    return new GlobalSortPlan(List.of(), 0, true, GlobalSortPlan.SKIP_INVALID);
                }
                virtual.add(new SlotSnapshot(virtualSlot, s.identity(), s.count(), s.maxStackSize(), s.locked()));
                refs.add(new SlotRef(c.key(), s.slot()));
                virtualSlot++;
            }
        }
        if (virtual.isEmpty()) return new GlobalSortPlan(List.of(), 0, true, GlobalSortPlan.SKIP_INVALID);

        final SortPolicy unlimited = new SortPolicy(policy.key(), policy.order(), policy.fill(),
                policy.includeHotbar(), policy.protectFavorites(), -1L);
        final SortPlan local = SortPlanner.plan(virtual, unlimited);
        if (local.isSkipped()) {
            return new GlobalSortPlan(List.of(), local.expectedTotal(), true, local.skipReason());
        }
        final List<GlobalSortPlan.Move> moves = new ArrayList<>();
        for (SortMove m : local.moves()) {
            if (m.fromSlot() < 0 || m.fromSlot() >= refs.size()
                    || m.toSlot() < 0 || m.toSlot() >= refs.size()) {
                return new GlobalSortPlan(List.of(), local.expectedTotal(), true, GlobalSortPlan.SKIP_PLAN);
            }
            final SlotRef from = refs.get(m.fromSlot());
            final SlotRef to = refs.get(m.toSlot());
            moves.add(new GlobalSortPlan.Move(from.container(), from.slot(), to.container(), to.slot(),
                    m.count(), m.kind()));
        }
        if (moves.isEmpty()) {
            return new GlobalSortPlan(List.of(), local.expectedTotal(), true, GlobalSortPlan.SKIP_NONE);
        }
        return new GlobalSortPlan(moves, local.expectedTotal(), false, GlobalSortPlan.SKIP_NONE);
    }

    public static long total(List<Container> containers) {
        long total = 0;
        if (containers == null) return 0;
        for (Container c : containers) {
            if (c == null) continue;
            for (SlotSnapshot s : c.slots()) {
                if (s != null && s.count() > 0) total += s.count();
            }
        }
        return total;
    }
}
