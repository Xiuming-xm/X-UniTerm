package com.xiuming.xuniterm.client;

import java.util.HashMap;
import java.util.Map;

public final class RecentUseStore {
    private static final Map<String, Long> lastUsed = new HashMap<>();

    private RecentUseStore() {}

    public static synchronized void touch(String itemId) {
        if (itemId != null && !itemId.isEmpty()) lastUsed.put(itemId, System.currentTimeMillis());
    }

    public static synchronized long last(String itemId) {
        return itemId == null ? 0L : lastUsed.getOrDefault(itemId, 0L);
    }
}
