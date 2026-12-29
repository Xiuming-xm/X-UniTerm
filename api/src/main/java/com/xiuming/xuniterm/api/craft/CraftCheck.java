package com.xiuming.xuniterm.api.craft;

public final class CraftCheck {
    private CraftCheck() {}

    public static String verify(CraftPlan plan, CraftSequence sequence) {
        if (plan == null || sequence == null) return "null";
        if (!plan.isCraftable()) return "uncraftable";
        if (!plan.recipeId().equals(sequence.recipeId())) return "recipe_mismatch";

        long inputs = plan.totalInputCount();
        if (sequence.totalTakenFromSources() != inputs) return "input_conservation";
        if (sequence.totalPlacedIntoGrid() != inputs) return "grid_conservation";
        if (sequence.totalProductTaken() != plan.output().count()) return "output_mismatch";
        if (sequence.product().count() != plan.output().count()) return "output_mismatch";

        if (plan.gridWidth() * plan.gridHeight() > 4 && !sequence.needsCraftingTable()) return "missing_crafting_table";

        if (!plan.output().identityKey().isEmpty() && !plan.output().identityKey().equals(sequence.product().identityKey())) {
            return "product_identity_mismatch";
        }
        return "";
    }
}
