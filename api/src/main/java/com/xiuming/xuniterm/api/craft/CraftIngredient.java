package com.xiuming.xuniterm.api.craft;

import java.util.List;

public record CraftIngredient(int gridIndex, long count, List<String> acceptedItemIds, List<String> acceptedIdentityKeys) {
    public CraftIngredient {
        if (gridIndex < 0) throw new IllegalArgumentException("gridIndex < 0");
        if (count <= 0) throw new IllegalArgumentException("count <= 0");
        acceptedItemIds = acceptedItemIds == null ? List.of() : List.copyOf(acceptedItemIds);
        acceptedIdentityKeys = acceptedIdentityKeys == null ? List.of() : List.copyOf(acceptedIdentityKeys);
        if (acceptedItemIds.isEmpty() && acceptedIdentityKeys.isEmpty()) {
            throw new IllegalArgumentException("ingredient needs at least one accepted item/identity");
        }
    }

    public boolean accepts(String identityKey) {
        if (identityKey == null || identityKey.isEmpty()) return false;
        if (acceptedIdentityKeys.contains(identityKey)) return true;
        final int bar = identityKey.indexOf('|');
        final String itemId = bar >= 0 ? identityKey.substring(0, bar) : identityKey;
        return acceptedItemIds.contains(itemId);
    }

    public String preferredMissingKey() {
        if (!acceptedIdentityKeys.isEmpty()) return acceptedIdentityKeys.get(0);
        return acceptedItemIds.get(0) + "|";
    }
}
