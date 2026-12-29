package com.xiuming.xuniterm.api.sort;

import java.util.List;

public record CrossContainer(String key, List<SlotSnapshot> slots, boolean mainChest) {
    public CrossContainer {
        if (key == null) key = "";
        slots = slots == null ? List.of() : List.copyOf(slots);
    }
}
