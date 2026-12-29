package com.xiuming.xuniterm.api.craft;

public record CraftInput(int gridIndex, String identityKey, long count) {
    public CraftInput {
        if (gridIndex < 0) throw new IllegalArgumentException("gridIndex < 0");
        if (identityKey == null || identityKey.isEmpty()) throw new IllegalArgumentException("empty identityKey");
        if (count <= 0) throw new IllegalArgumentException("count <= 0");
    }
}
