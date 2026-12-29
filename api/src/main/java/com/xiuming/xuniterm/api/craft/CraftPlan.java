package com.xiuming.xuniterm.api.craft;

import java.util.ArrayList;
import java.util.List;

import com.xiuming.xuniterm.api.model.Saturated;

public final class CraftPlan {
    private final String recipeId;
    private final int gridWidth;
    private final int gridHeight;
    private final List<CraftInput> inputs;
    private final CraftResult output;
    private final List<String> sourceKeys;
    private final List<CraftInput> missing;

    public CraftPlan(String recipeId, int gridWidth, int gridHeight,
                     List<CraftInput> inputs, CraftResult output,
                     List<String> sourceKeys, List<CraftInput> missing) {
        if (recipeId == null) recipeId = "";
        if (gridWidth < 1 || gridHeight < 1) throw new IllegalArgumentException("grid must be >= 1x1");
        if (output == null) throw new IllegalArgumentException("output == null");
        this.recipeId = recipeId;
        this.gridWidth = gridWidth;
        this.gridHeight = gridHeight;
        this.inputs = inputs == null ? List.of() : List.copyOf(inputs);
        this.output = output;
        this.sourceKeys = sourceKeys == null ? List.of() : List.copyOf(sourceKeys);
        this.missing = missing == null ? List.of() : List.copyOf(missing);
        for (CraftInput in : this.inputs) {
            if (in.gridIndex() >= gridWidth * gridHeight) throw new IllegalArgumentException("gridIndex out of grid");
        }
    }

    public String recipeId() { return recipeId; }
    public int gridWidth() { return gridWidth; }
    public int gridHeight() { return gridHeight; }
    public List<CraftInput> inputs() { return inputs; }
    public CraftResult output() { return output; }
    public List<String> sourceKeys() { return sourceKeys; }
    public List<CraftInput> missing() { return missing; }

    public long totalInputCount() {
        long t = 0;
        for (CraftInput in : inputs) t = Saturated.add(t, in.count());
        return t;
    }

    public boolean isCraftable() {
        return missing.isEmpty() && output.count() > 0 && !inputs.isEmpty();
    }

    public List<String> missingKeys() {
        List<String> out = new ArrayList<>();
        for (CraftInput in : missing) out.add(in.identityKey());
        return out;
    }
}
