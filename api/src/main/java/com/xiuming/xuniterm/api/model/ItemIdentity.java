package com.xiuming.xuniterm.api.model;

import java.util.Objects;

public final class ItemIdentity implements Comparable<ItemIdentity> {
    private final String key;
    private final String itemId;
    private final String displayName;
    private final String modId;
    private final int creativeOrder;

    public ItemIdentity(String key, String itemId, String displayName, String modId, int creativeOrder) {
        this.key = key == null ? "" : key;
        this.itemId = itemId == null ? "" : itemId;
        this.displayName = displayName == null ? "" : displayName;
        this.modId = modId == null ? "" : modId;
        this.creativeOrder = creativeOrder;
    }

    public static ItemIdentity of(String key, String itemId) {
        return new ItemIdentity(key, itemId, itemId, "", 0);
    }

    public String key() { return key; }
    public String itemId() { return itemId; }
    public String displayName() { return displayName; }
    public String modId() { return modId; }
    public int creativeOrder() { return creativeOrder; }

    @Override public int compareTo(ItemIdentity other) { return this.key.compareTo(other.key); }
    @Override public boolean equals(Object o) { return o instanceof ItemIdentity && key.equals(((ItemIdentity) o).key); }
    @Override public int hashCode() { return Objects.hashCode(key); }
    @Override public String toString() { return key; }
}
