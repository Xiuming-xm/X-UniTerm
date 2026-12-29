package com.xiuming.xuniterm.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.xiuming.xuniterm.api.craft.CraftIngredient;
import com.xiuming.xuniterm.api.craft.CraftRecipe;
import com.xiuming.xuniterm.api.craft.CraftResult;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;

public final class RecipeCatalog {
    private RecipeCatalog() {}

    private static List<CraftRecipe> cache = List.of();
    private static int cacheKey;

    public static List<CraftRecipe> all(Minecraft mc) {
        if (mc == null || mc.level == null) return List.of();
        final int key = System.identityHashCode(mc.level);
        if (key != cacheKey) {
            cacheKey = key;
            cache = build(mc);
        }
        return cache;
    }

    public static List<CraftRecipe> byOutput(Minecraft mc, String itemId) {
        final List<CraftRecipe> out = new java.util.ArrayList<>();
        if (itemId == null || itemId.isEmpty()) return out;
        for (CraftRecipe r : all(mc)) {
            if (r.output().identityKey().equals(itemId) || r.output().identityKey().startsWith(itemId + "|")) out.add(r);
        }
        return out;
    }

    public static CraftRecipe byId(Minecraft mc, String id) {
        if (id == null) return null;
        for (CraftRecipe r : all(mc)) if (r.id().equals(id)) return r;
        return null;
    }

    public static void invalidate() {
        cache = List.of();
        cacheKey = 0;
    }

    private static List<CraftRecipe> build(Minecraft mc) {
        final List<CraftRecipe> out = new ArrayList<>();
        if (mc.player == null) return out;
        final ContextMap ctx = SlotDisplayContext.fromLevel(mc.level);
        final Map<String, RecipeDisplayEntry> seen = new LinkedHashMap<>();
        for (RecipeCollection collection : mc.player.getRecipeBook().getCollections()) {
            for (RecipeDisplayEntry entry : collection.getRecipes()) {
                if (entry != null) seen.putIfAbsent(String.valueOf(entry.id()), entry);
            }
        }
        for (Map.Entry<String, RecipeDisplayEntry> e : seen.entrySet()) {
            final RecipeDisplayEntry entry = e.getValue();
            final RecipeDisplay display = entry.display();
            final boolean shaped = display instanceof ShapedCraftingRecipeDisplay;
            final List<SlotDisplay> slots;
            final int width;
            final int height;
            if (shaped) {
                final ShapedCraftingRecipeDisplay sd = (ShapedCraftingRecipeDisplay) display;
                slots = sd.ingredients();
                width = sd.width();
                height = sd.height();
            } else if (display instanceof ShapelessCraftingRecipeDisplay) {
                final ShapelessCraftingRecipeDisplay sd = (ShapelessCraftingRecipeDisplay) display;
                slots = sd.ingredients();
                width = slots.size() <= 4 ? 2 : 3;
                height = slots.size() <= 4 ? 2 : 3;
            } else {
                continue;
            }
            final List<List<ItemStack>> samples = new ArrayList<>();
            for (SlotDisplay slot : slots) {
                final List<ItemStack> stacks = new ArrayList<>();
                if (slot != null) {
                    for (ItemStack s : slot.resolveForStacks(ctx)) {
                        if (s != null && !s.isEmpty()) stacks.add(s);
                    }
                }
                samples.add(stacks);
            }
            final List<ItemStack> results = entry.resultItems(ctx);
            if (results.isEmpty() || results.get(0).isEmpty()) continue;
            final CraftRecipe built = recipeFromSamples("display:" + e.getKey(), shaped, width, height, samples, results.get(0));
            if (built != null) out.add(built);
        }
        return out;
    }

    private static CraftRecipe recipeFromSamples(String id, boolean shaped, int width, int height,
                                                   List<List<ItemStack>> samples, ItemStack output) {
        if (output == null || output.isEmpty()) return null;
        final List<CraftIngredient> ingredients = new ArrayList<>();
        final List<CraftResult> leftovers = new ArrayList<>();
        final int grid = width * height;
        for (int i = 0; i < samples.size() && i < grid; i++) {
            final List<ItemStack> stacks = samples.get(i);
            if (stacks == null || stacks.isEmpty()) continue;
            final List<String> itemIds = new ArrayList<>();
            final List<String> identityKeys = new ArrayList<>();
            ItemStack first = null;
            for (ItemStack s : stacks) {
                if (s == null || s.isEmpty()) continue;
                if (first == null) first = s;
                final String itemId = StackIds.itemId(s);
                if (!itemIds.contains(itemId)) itemIds.add(itemId);
                final String key = StackIds.identityKey(s);
                if (!identityKeys.contains(key)) identityKeys.add(key);
            }
            if (itemIds.isEmpty()) continue;
            ingredients.add(new CraftIngredient(shaped ? i : ingredients.size(), 1, itemIds, identityKeys));
            if (first != null) {
                final ItemStack remainder = craftingRemainder(first);
                if (!remainder.isEmpty()) leftovers.add(new CraftResult(StackIds.identityKey(remainder), remainder.getCount()));
            }
        }
        if (ingredients.isEmpty()) return null;
        return new CraftRecipe(id, width, height, ingredients, new CraftResult(StackIds.identityKey(output), output.getCount()), leftovers, !shaped);
    }

    private static ItemStack craftingRemainder(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return ItemStack.EMPTY;
        final ItemStack r = stack.getItem().getCraftingRemainder();
        return r == null ? ItemStack.EMPTY : r;
    }
}
