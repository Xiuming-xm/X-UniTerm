package com.xiuming.xuniterm.api.model;

public record StackUnit(int slot, ItemIdentity identity, long count, int maxStackSize, boolean locked) {
    public StackUnit {
        if (slot < 0) throw new IllegalArgumentException("slot < 0");
        if (count < 0) throw new IllegalArgumentException("count < 0");
        if (identity == null && count > 0) throw new IllegalArgumentException("non-empty slot without identity");
        if (count > 0 && maxStackSize <= 0) throw new IllegalArgumentException("maxStackSize <= 0");
    }

    public boolean isEmpty() { return identity == null || count == 0; }
    public long freeSpace() { return isEmpty() ? 0 : Math.max(0, (long) maxStackSize - count); }
}
