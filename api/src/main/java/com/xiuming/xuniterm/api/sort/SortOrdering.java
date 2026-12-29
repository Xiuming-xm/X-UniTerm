package com.xiuming.xuniterm.api.sort;

import com.xiuming.xuniterm.api.model.ItemIdentity;

public final class SortOrdering {
    private SortOrdering() {}

    public static int compare(ItemIdentity a, long totalA, int stacksA,
                              ItemIdentity b, long totalB, int stacksB,
                              SortPolicy policy) {
        int c;
        switch (policy.key()) {
            case TOTAL_QUANTITY -> c = Long.compare(totalA, totalB);
            case STACK_QUANTITY -> c = Integer.compare(stacksA, stacksB);
            case DISPLAY_NAME -> c = String.CASE_INSENSITIVE_ORDER.compare(a.displayName(), b.displayName());
            case CREATIVE_ORDER -> c = Integer.compare(a.creativeOrder(), b.creativeOrder());
            case MOD_NAME -> c = String.CASE_INSENSITIVE_ORDER.compare(a.modId(), b.modId());
            default -> c = 0;
        }
        if (policy.order() == SortOrder.DESC) c = -c;
        if (c != 0) return c;
        c = a.itemId().compareTo(b.itemId());
        if (c != 0) return c;
        return a.key().compareTo(b.key());
    }
}
