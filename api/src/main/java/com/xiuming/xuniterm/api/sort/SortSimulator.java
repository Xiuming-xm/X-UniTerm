package com.xiuming.xuniterm.api.sort;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

import com.xiuming.xuniterm.api.model.ItemIdentity;
import com.xiuming.xuniterm.api.model.Saturated;

public final class SortSimulator {
    public record Result(boolean ok, List<SlotSnapshot> snapshots, String error, long total) {
        public Result {
            snapshots = snapshots == null ? List.of() : List.copyOf(snapshots);
            error = error == null ? "" : error;
        }
    }

    private static final class Cell {
        int slot;
        ItemIdentity identity;
        long count;
        int maxStackSize;
        boolean locked;

        SlotSnapshot snapshot() {
            if (identity == null || count <= 0) return new SlotSnapshot(slot, null, 0, 0, locked);
            return new SlotSnapshot(slot, identity, count, maxStackSize, locked);
        }
    }

    private SortSimulator() {}

    public static Result apply(List<SlotSnapshot> initial, List<SortMove> moves) {
        if (initial == null) return fail("invalid_snapshot");
        TreeMap<Integer, Cell> map = new TreeMap<>();
        Set<Integer> seen = new HashSet<>();
        for (SlotSnapshot s : initial) {
            if (s == null || s.slot() < 0 || s.count() < 0) return fail("invalid_snapshot");
            if (!seen.add(s.slot())) return fail("duplicate_slot");
            if (s.identity() == null && s.count() != 0) return fail("invalid_snapshot");
            if (s.count() > 0 && s.maxStackSize() <= 0) return fail("invalid_snapshot");
            Cell c = new Cell();
            c.slot = s.slot();
            c.identity = s.identity();
            c.count = s.count();
            c.maxStackSize = s.maxStackSize();
            c.locked = s.locked();
            map.put(c.slot, c);
        }
        if (moves == null) return fail("invalid_move");

        for (SortMove m : moves) {
            if (m == null) return fail("invalid_move");
            Cell from = map.get(m.fromSlot());
            Cell to = map.get(m.toSlot());
            if (from == null || to == null) return fail("missing_slot");
            if (from.locked || to.locked) return fail("locked_slot");
            if (from.slot == to.slot) return fail("self_move");

            switch (m.kind()) {
                case MERGE_INTO -> {
                    if (from.identity == null || from.count <= 0) return fail("empty_source");
                    if (to.identity == null || to.count <= 0) return fail("empty_target");
                    if (!from.identity.equals(to.identity)) return fail("identity_mismatch");
                    if (m.count() > from.count) return fail("over_source");
                    if (to.maxStackSize <= 0 || to.count > (long) to.maxStackSize || m.count() > (long) to.maxStackSize - to.count) return fail("over_capacity");
                    from.count -= m.count();
                    to.count += m.count();
                    if (from.count == 0) {
                        from.identity = null;
                        from.maxStackSize = 0;
                    }
                }
                case MOVE_TO_EMPTY -> {
                    if (from.identity == null || from.count <= 0) return fail("empty_source");
                    if (to.identity != null && to.count > 0) return fail("target_not_empty");
                    if (m.count() != from.count) return fail("partial_move_to_empty");
                    to.identity = from.identity;
                    to.count = from.count;
                    to.maxStackSize = from.maxStackSize;
                    from.identity = null;
                    from.count = 0;
                    from.maxStackSize = 0;
                }
                case SWAP -> {
                    ItemIdentity ti = to.identity;
                    long tc = to.count;
                    int tm = to.maxStackSize;
                    to.identity = from.identity;
                    to.count = from.count;
                    to.maxStackSize = from.maxStackSize;
                    from.identity = ti;
                    from.count = tc;
                    from.maxStackSize = tm;
                }
                default -> {
                    return fail("invalid_move");
                }
            }
        }

        List<SlotSnapshot> out = new ArrayList<>(map.size());
        long total = 0;
        for (Cell c : map.values()) {
            SlotSnapshot s = c.snapshot();
            out.add(s);
            total = Saturated.add(total, s.count());
        }
        return new Result(true, out, "", total);
    }

    private static Result fail(String error) {
        return new Result(false, List.of(), error, 0);
    }
}
