package com.xiuming.xuniterm.api.sort;

public record SortPolicy(
        SortKey key,
        SortOrder order,
        FillDirection fill,
        boolean includeHotbar,
        boolean protectFavorites,
        long maxClicks) {
    public SortPolicy {
        key = key == null ? SortKey.TOTAL_QUANTITY : key;
        order = order == null ? SortOrder.DESC : order;
        fill = fill == null ? FillDirection.ROWS : fill;
    }

    public static SortPolicy defaults() {
        return new SortPolicy(SortKey.TOTAL_QUANTITY, SortOrder.DESC, FillDirection.ROWS, false, true, 120);
    }
}
