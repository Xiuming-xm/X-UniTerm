package com.xiuming.xuniterm.api.sort;

public record SortMove(int fromSlot, int toSlot, long count, MoveKind kind) {
    public SortMove {
        if (kind == null) throw new IllegalArgumentException("kind == null");
        if (count <= 0) throw new IllegalArgumentException("count <= 0");
        if (fromSlot == toSlot) throw new IllegalArgumentException("fromSlot == toSlot");
    }
}
