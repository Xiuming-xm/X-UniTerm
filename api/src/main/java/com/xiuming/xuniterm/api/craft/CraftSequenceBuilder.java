package com.xiuming.xuniterm.api.craft;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class CraftSequenceBuilder {
    private CraftSequenceBuilder() {}

    public static CraftSequence build(CraftPlan plan, CraftRecipe recipe, Map<String, Integer> sourceSlots) {
        return build(plan, recipe, sourceSlots, List.of());
    }

    public static CraftSequence build(CraftPlan plan, CraftRecipe recipe, Map<String, Integer> sourceSlots,
                                      List<CraftBackup> backups) {
        if (plan == null || recipe == null) return new CraftSequence("", List.of(), backups, new CraftResult("", 0), false);
        final boolean needsTable = recipe.gridWidth() > 2 || recipe.gridHeight() > 2;
        final List<CraftStep> steps = new ArrayList<>();
        if (!plan.isCraftable()) {
            return new CraftSequence(plan.recipeId(), steps, backups, plan.output(), needsTable);
        }
        final Map<String, Integer> slots = sourceSlots == null ? Map.of() : sourceSlots;
        for (CraftInput in : plan.inputs()) {
            final int slot = slots.getOrDefault(in.identityKey(), -1);
            steps.add(new CraftStep(CraftStepType.TAKE_FROM_SOURCE, slot, in.gridIndex(), in.identityKey(), in.count()));
            steps.add(new CraftStep(CraftStepType.PLACE_INTO_GRID, -1, in.gridIndex(), in.identityKey(), in.count()));
        }
        for (CraftResult leftover : recipe.leftovers()) {
            if (leftover.count() > 0) {
                steps.add(new CraftStep(CraftStepType.RETURN_LEFTOVER, -1, -1, leftover.identityKey(), leftover.count()));
            }
        }
        steps.add(new CraftStep(CraftStepType.TAKE_PRODUCT, 0, -1, plan.output().identityKey(), Math.max(1, plan.output().count())));
        final CraftSequence sequence = new CraftSequence(plan.recipeId(), steps, backups, plan.output(), needsTable);
        final String check = CraftCheck.verify(plan, sequence);
        if (!check.isEmpty()) {
            return new CraftSequence(plan.recipeId(), List.of(), backups, plan.output(), needsTable);
        }
        return sequence;
    }

    public static Map<String, Integer> uniformSlots(List<String> identities, int slot) {
        final Map<String, Integer> out = new LinkedHashMap<>();
        if (identities != null) for (String key : identities) out.put(key, slot);
        return out;
    }
}
