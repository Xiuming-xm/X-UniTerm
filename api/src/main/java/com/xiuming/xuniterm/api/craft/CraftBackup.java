package com.xiuming.xuniterm.api.craft;

public record CraftBackup(int menuSlot, String identityKey, long count) {
    public CraftBackup {
        if (menuSlot < 0) throw new IllegalArgumentException("menuSlot < 0");
        if (identityKey == null) identityKey = "";
        if (count <= 0) throw new IllegalArgumentException("count <= 0");
    }
}
