package com.xiuming.xuniterm.api.sort;

import java.util.List;

public record CrossSortPolicy(SortPolicy sortPolicy, boolean allowMainChestWhitelist, List<String> whitelist,
                              int maxContainers, long maxClicks, boolean mainOnly) {
    public CrossSortPolicy {
        if (sortPolicy == null) sortPolicy = SortPolicy.defaults();
        whitelist = whitelist == null ? List.of() : List.copyOf(whitelist);
        if (maxContainers < 1) maxContainers = 1;
        if (maxClicks < 0) maxClicks = 0;
    }

    public CrossSortPolicy(SortPolicy sortPolicy, boolean allowMainChestWhitelist, List<String> whitelist,
                           int maxContainers, long maxClicks) {
        this(sortPolicy, allowMainChestWhitelist, whitelist, maxContainers, maxClicks, false);
    }
}
