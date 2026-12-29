package com.xiuming.xuniterm.api.craft;

public record CraftResult(String identityKey, long count) {
    public CraftResult {
        if (identityKey == null) identityKey = "";
        if (count < 0) throw new IllegalArgumentException("count < 0");
    }
}
