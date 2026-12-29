package com.xiuming.xuniterm.api.craft;

import java.util.List;

public final class CraftRecipe {
    private final String id;
    private final int gridWidth;
    private final int gridHeight;
    private final List<CraftIngredient> ingredients;
    private final CraftResult output;
    private final List<CraftResult> leftovers;
    private final boolean shapeless;

    public CraftRecipe(String id, int gridWidth, int gridHeight, List<CraftIngredient> ingredients,
                       CraftResult output, List<CraftResult> leftovers, boolean shapeless) {
        if (gridWidth < 1 || gridHeight < 1) throw new IllegalArgumentException("grid must be >= 1x1");
        if (output == null) throw new IllegalArgumentException("output == null");
        if (ingredients == null || ingredients.isEmpty()) throw new IllegalArgumentException("ingredients empty");
        for (CraftIngredient in : ingredients) {
            if (in == null) throw new IllegalArgumentException("ingredient null");
            if (in.gridIndex() >= gridWidth * gridHeight) throw new IllegalArgumentException("gridIndex out of grid");
        }
        this.id = id == null ? "" : id;
        this.gridWidth = gridWidth;
        this.gridHeight = gridHeight;
        this.ingredients = List.copyOf(ingredients);
        this.output = output;
        this.leftovers = leftovers == null ? List.of() : List.copyOf(leftovers);
        this.shapeless = shapeless;
    }

    public String id() { return id; }
    public int gridWidth() { return gridWidth; }
    public int gridHeight() { return gridHeight; }
    public List<CraftIngredient> ingredients() { return ingredients; }
    public CraftResult output() { return output; }
    public List<CraftResult> leftovers() { return leftovers; }
    public boolean shapeless() { return shapeless; }

    public boolean fits2x2() {
        return gridWidth <= 2 && gridHeight <= 2;
    }
}
