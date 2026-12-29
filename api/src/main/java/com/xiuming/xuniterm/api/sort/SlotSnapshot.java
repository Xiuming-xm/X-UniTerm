package com.xiuming.xuniterm.api.sort;

import com.xiuming.xuniterm.api.model.ItemIdentity;

public record SlotSnapshot(int slot, ItemIdentity identity, long count, int maxStackSize, boolean locked) {
    public SlotSnapshot {
        if (slot < 0) throw new IllegalArgumentException("slot < 0");
        if (count < 0) throw new IllegalArgumentException("count < 0");
    }

    public boolean isEmpty() { return identity == null || count <= 0; }
}
