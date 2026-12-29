package com.xiuming.xuniterm.api.craft;

import java.util.List;

import com.xiuming.xuniterm.api.model.Saturated;

public final class CraftSequence {
    private final String recipeId;
    private final List<CraftStep> steps;
    private final List<CraftBackup> backups;
    private final CraftResult product;
    private final boolean needsCraftingTable;

    public CraftSequence(String recipeId, List<CraftStep> steps, List<CraftBackup> backups,
                         CraftResult product, boolean needsCraftingTable) {
        if (recipeId == null) recipeId = "";
        if (product == null) throw new IllegalArgumentException("product == null");
        this.recipeId = recipeId;
        this.steps = steps == null ? List.of() : List.copyOf(steps);
        this.backups = backups == null ? List.of() : List.copyOf(backups);
        this.product = product;
        this.needsCraftingTable = needsCraftingTable;
    }

    public String recipeId() { return recipeId; }
    public List<CraftStep> steps() { return steps; }
    public List<CraftBackup> backups() { return backups; }
    public CraftResult product() { return product; }
    public boolean needsCraftingTable() { return needsCraftingTable; }

    public long totalTakenFromSources() {
        long t = 0;
        for (CraftStep s : steps) if (s.type() == CraftStepType.TAKE_FROM_SOURCE) t = Saturated.add(t, s.count());
        return t;
    }

    public long totalPlacedIntoGrid() {
        long t = 0;
        for (CraftStep s : steps) if (s.type() == CraftStepType.PLACE_INTO_GRID) t = Saturated.add(t, s.count());
        return t;
    }

    public long totalProductTaken() {
        long t = 0;
        for (CraftStep s : steps) if (s.type() == CraftStepType.TAKE_PRODUCT) t = Saturated.add(t, s.count());
        return t;
    }

    public long backupTotal() {
        long t = 0;
        for (CraftBackup b : backups) t = Saturated.add(t, b.count());
        return t;
    }
}
