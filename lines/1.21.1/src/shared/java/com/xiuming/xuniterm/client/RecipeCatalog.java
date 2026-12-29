package com.xiuming.xuniterm.client;

import java.util.ArrayList;
import java.util.List;

import com.xiuming.xuniterm.api.craft.CraftIngredient;
import com.xiuming.xuniterm.api.craft.CraftRecipe;
import com.xiuming.xuniterm.api.craft.CraftResult;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;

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
        for (RecipeHolder<?> holder : mc.level.getRecipeManager().getRecipes()) {
            if (!(holder.value() instanceof CraftingRecipe cr)) continue;
            if (cr.isSpecial()) continue;
            final ItemStack output = cr.getResultItem(mc.level.registryAccess());
            if (output.isEmpty()) continue;
            final List<List<ItemStack>> samples = new ArrayList<>();
            final List<Ingredient> ings = cr.getIngredients();
            for (Ingredient ing : ings) {
                final List<ItemStack> list = new ArrayList<>();
                if (ing != null) for (ItemStack s : ing.getItems()) if (s != null && !s.isEmpty()) list.add(s);
                samples.add(list);
            }
            final int width;
            final int height;
            final boolean shaped = holder.value() instanceof ShapedRecipe;
            if (shaped) {
                final ShapedRecipe sr = (ShapedRecipe) holder.value();
                width = sr.getWidth();
                height = sr.getHeight();
            } else {
                width = samples.size() <= 4 ? 2 : 3;
                height = samples.size() <= 4 ? 2 : 3;
            }
            final CraftRecipe built = recipeFromSamples(holder.id().toString(), shaped, width, height, samples, output);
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
        final var item = stack.getItem();
        if (item.hasCraftingRemainingItem()) {
            return new ItemStack(item.getCraftingRemainingItem());
        }
        return ItemStack.EMPTY;
    }
}
