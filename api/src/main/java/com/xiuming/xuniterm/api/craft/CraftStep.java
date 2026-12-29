package com.xiuming.xuniterm.api.craft;

public record CraftStep(CraftStepType type, int slot, int gridIndex, String identityKey, long count) {
    public CraftStep {
        if (type == null) throw new IllegalArgumentException("type == null");
        if (identityKey == null) identityKey = "";
        if (count <= 0) throw new IllegalArgumentException("count <= 0");
    }
}
