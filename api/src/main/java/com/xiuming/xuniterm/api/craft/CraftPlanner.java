package com.xiuming.xuniterm.api.craft;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class CraftPlanner {
    private CraftPlanner() {}

    public static CraftPlan plan(CraftRecipe recipe, Map<String, Long> available) {
        if (recipe == null) return null;
        final Map<String, Long> left = new HashMap<>();
        if (available != null) {
            for (Map.Entry<String, Long> e : available.entrySet()) {
                if (e.getKey() == null || e.getValue() == null || e.getValue() <= 0) continue;
                left.put(e.getKey(), e.getValue());
            }
        }
        final List<CraftInput> inputs = new ArrayList<>();
        final List<CraftInput> missing = new ArrayList<>();
        final Set<String> sources = new LinkedHashSet<>();
        for (CraftIngredient ing : recipe.ingredients()) {
            String chosen = choose(ing, left);
            if (chosen == null) {
                final String placeholder = ing.preferredMissingKey();
                final CraftInput miss = new CraftInput(ing.gridIndex(), placeholder, ing.count());
                inputs.add(miss);
                missing.add(miss);
                continue;
            }
            left.put(chosen, left.getOrDefault(chosen, 0L) - ing.count());
            inputs.add(new CraftInput(ing.gridIndex(), chosen, ing.count()));
            sources.add(chosen);
        }
        final CraftResult out = recipe.output();
        final CraftPlan plan = new CraftPlan(recipe.id(), recipe.gridWidth(), recipe.gridHeight(), inputs, out,
                new ArrayList<>(sources), missing);
        return plan;
    }

    private static String choose(CraftIngredient ing, Map<String, Long> available) {
        final long need = ing.count();
        for (String key : ing.acceptedIdentityKeys()) {
            if (available.getOrDefault(key, 0L) >= need) return key;
        }
        final List<String> keys = new ArrayList<>(available.keySet());
        keys.sort(String::compareTo);
        for (String itemId : ing.acceptedItemIds()) {
            final String prefix = itemId + "|";
            for (String key : keys) {
                if ((key.equals(itemId) || key.startsWith(prefix)) && available.getOrDefault(key, 0L) >= need) return key;
            }
        }
        return null;
    }

    public static Map<String, Long> availableFrom(Iterable<Map.Entry<String, Long>> entries) {
        final Map<String, Long> out = new LinkedHashMap<>();
        if (entries == null) return out;
        for (Map.Entry<String, Long> e : entries) {
            if (e.getKey() == null || e.getValue() == null || e.getValue() <= 0) continue;
            out.merge(e.getKey(), e.getValue(), Long::sum);
        }
        return out;
    }
}
