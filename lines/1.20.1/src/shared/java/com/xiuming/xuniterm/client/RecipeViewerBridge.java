package com.xiuming.xuniterm.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Stream;

import com.xiuming.xuniterm.api.craft.CraftIngredient;
import com.xiuming.xuniterm.api.craft.CraftRecipe;
import com.xiuming.xuniterm.api.craft.CraftResult;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

public final class RecipeViewerBridge {
    private static boolean terminalContext;
    private static final Set<Object> AUGMENTED_EMI_INVENTORIES =
            Collections.newSetFromMap(new WeakHashMap<Object, Boolean>());
    private static long lastEmiDiagMs;

    private RecipeViewerBridge() {}

    public static void setTerminalContext(boolean active) {
        if (terminalContext == active) return;
        terminalContext = active;
        if (!active) RecipeViewerOverlay.clearProxy();
        xutDiag("terminal context active=" + active + " screen=" + xutScreenName()
                + " panel=" + (MiniTerminalOverlay.activePanel() != null));
        refreshEmiCraftables();
    }

    public static boolean isTerminalContext() {
        return terminalContext;
    }

    public static boolean isTerminalFillActive() {
        if (UniTermConfig.enumIndex("compat.recipe_viewer") == 0) return false;
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return false;
        if (terminalContext) return true;

        return RecipeViewerOverlay.handledScreenProxy() != null;
    }

    public static List<?> emiFillTooltip(Object button) {
        if (!isTerminalFillActive() || button == null) return null;
        try {
            setField(button, "canFill", Boolean.TRUE);
            final Class<?> compCls = Class.forName("net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent");
            final Class<?> fcsCls = Class.forName("net.minecraft.util.FormattedCharSequence");
            final Method create = compCls.getMethod("create", fcsCls);
            final Method visual = net.minecraft.network.chat.Component.class.getMethod("getVisualOrderText");
            final Object line1 = create.invoke(null,
                    visual.invoke(net.minecraft.network.chat.Component.translatable("tooltip.emi.fill_recipe")));
            final Object line2 = create.invoke(null,
                    visual.invoke(net.minecraft.network.chat.Component.literal("\u00a7a填充到终端合成区")));
            return List.of(line1, line2);
        } catch (Throwable t) {
            xutDiag("emi fill tooltip patch skipped: " + t);
            return null;
        }
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Class<?> c = target.getClass();
        while (c != null) {
            try {
                final Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                f.set(target, value);
                return;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static void refreshEmiCraftables() {
        final long perf = XutPerf.start();
        try {
            final Class<?> manager = Class.forName("dev.emi.emi.screen.EmiScreenManager");
            for (String field : new String[] {"lastPlayerInventory", "lastWidth"}) {
                try {
                    final Field f = manager.getDeclaredField(field);
                    f.setAccessible(true);
                    f.set(null, field.equals("lastWidth") ? -1 : null);
                } catch (Throwable ignored) {

                }
            }
        } catch (Throwable ignored) {

        } finally {
            XutPerf.end("emi.refresh", perf);
        }
    }

    public static boolean canCapture() {
        return terminalContext && UniTermConfig.enumIndex("compat.recipe_viewer") != 0
                && Minecraft.getInstance() != null;
    }

    public static boolean addTerminalStacksToEmi(Object emiInventory) {
        final long perf = XutPerf.start();
        try {
            return addTerminalStacksToEmiInner(emiInventory);
        } finally {
            XutPerf.end("emi.augment", perf);
        }
    }

    private static boolean addTerminalStacksToEmiInner(Object emiInventory) {
        if (emiInventory == null) return false;
        if (!terminalContext) {
            xutDiag("skip active=false inv=" + emiInventory.getClass().getName());
            return false;
        }
        synchronized (AUGMENTED_EMI_INVENTORIES) {
            if (AUGMENTED_EMI_INVENTORIES.contains(emiInventory)) return false;
        }
        if (UniTermConfig.enumIndex("compat.recipe_viewer") == 0) return false;
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return false;
        final UniTermScreen terminal = mc.screen instanceof UniTermScreen ts
                ? ts : MiniTerminalOverlay.activePanel();
        if (terminal == null) {
            xutDiag("skip no-terminal screen=" + xutScreenName());
            return false;
        }
        Method addStack = null;
        for (Class<?> c = emiInventory.getClass(); c != null && addStack == null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (m.getName().equals("addStack") && m.getParameterCount() == 1
                        && m.getParameterTypes()[0] == ItemStack.class) {
                    addStack = m;
                    break;
                }
            }
        }
        if (addStack == null) {
            xutDiag("skip no-addStack inv=" + emiInventory.getClass().getName());
            return false;
        }
        try {
            addStack.setAccessible(true);
        } catch (Throwable t) {
            xutDiag("skip addStack-accessible " + t);
            return false;
        }
        boolean added = false;
        int addedEntries = 0;
        int totalStacks = 0;

        final int MAX_ENTRIES = 128;
        final int MAX_STACKS_PER_ENTRY = 4;
        final int MAX_TOTAL_STACKS = 256;
        final List<TerminalEntry> entries = terminal.viewerEntries();
        for (TerminalEntry entry : entries) {
            if (addedEntries >= MAX_ENTRIES || totalStacks >= MAX_TOTAL_STACKS) break;
            long available = 0L;
            for (TerminalEntry.Source source : entry.sources) {
                if (source.record != null && source.reachable && source.count > 0) available += source.count;
            }
            if (available <= 0L || entry.icon == null || entry.icon.isEmpty()) continue;
            final int per = Math.max(1, entry.icon.getMaxStackSize());
            long remaining = available;
            boolean entryAdded = false;
            for (int i = 0; i < MAX_STACKS_PER_ENTRY && remaining > 0L && totalStacks < MAX_TOTAL_STACKS; i++) {
                final ItemStack stack = entry.icon.copy();
                stack.setCount((int) Math.min(per, remaining));
                try {
                    addStack.invoke(emiInventory, stack);
                    added = true;
                    entryAdded = true;
                    totalStacks++;
                } catch (Throwable t) {
                    xutDiag("addStack-failed " + t.getClass().getSimpleName() + ": " + t.getMessage()
                            + " inv=" + emiInventory.getClass().getName());
                    break;
                }
                remaining -= stack.getCount();
            }
            if (entryAdded) addedEntries++;
        }
        if (added) {
            synchronized (AUGMENTED_EMI_INVENTORIES) {
                AUGMENTED_EMI_INVENTORIES.add(emiInventory);
            }
        }
        xutDiag("add active=true inv=" + emiInventory.getClass().getName()
                + " entries=" + entries.size() + " addedEntries=" + addedEntries
                + " screen=" + xutScreenName()
                + " panel=" + (MiniTerminalOverlay.activePanel() != null));
        return added;
    }

    private static String xutScreenName() {
        final Minecraft mc = Minecraft.getInstance();
        return mc == null || mc.screen == null ? "null" : mc.screen.getClass().getName();
    }

    private static void xutDiag(String message) {
        final long now = System.currentTimeMillis();
        if (now - lastEmiDiagMs < 500L) return;
        lastEmiDiagMs = now;
        XutLog.debug("recipe-viewer " + message);
    }

    public static boolean captureEmiButton(Object button) {
        if (!isTerminalFillActive() || button == null) return false;
        try {
            final Object recipe = field(button, "recipe");
            if (recipe == null) {
                xutDiag("emi-fill no recipe field on " + button.getClass().getName());
                return false;
            }
            final CraftRecipe craft = emiRecipe(recipe);
            if (craft == null) {
                xutDiag("emi-fill recipe convert failed: " + recipe.getClass().getName());
                return false;
            }
            final Minecraft mc = Minecraft.getInstance();
            xutDiag("emi-fill captured " + craft.id() + " screen=" + xutScreenName());
            UniTermScreen.openCraft(mc, craft);
            return true;
        } catch (Throwable t) {
            xutDiag("emi-fill error " + t);
            return false;
        }
    }

    public static boolean captureJeiButton(Object button) {
        if (!canCapture() || button == null) return false;
        try {
            final Object layout = field(button, "recipeLayout");
            if (layout == null) return false;
            final CraftRecipe craft = jeiRecipe(layout);
            if (craft == null) return false;
            final Minecraft mc = Minecraft.getInstance();
            UniTermScreen.openCraft(mc, craft);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static CraftRecipe emiRecipe(Object recipe) throws Exception {
        final List<?> outputs = list(invoke(recipe, "getOutputs"));
        if (outputs.isEmpty()) return null;
        final ItemStack out = emiStack(outputs.get(0));
        if (out.isEmpty()) return null;
        boolean twoByTwo = false;
        try {
            final Method canFit = recipe.getClass().getMethod("canFit", int.class, int.class);
            twoByTwo = Boolean.TRUE.equals(canFit.invoke(recipe, 2, 2));
        } catch (Throwable ignored) {

        }
        final int width = twoByTwo ? 2 : 3;
        final int height = twoByTwo ? 2 : 3;
        final List<?> inputs = list(invoke(recipe, "getInputs"));
        final List<CraftIngredient> ingredients = new ArrayList<>();
        for (int i = 0; i < inputs.size() && i < width * height; i++) {
            final List<String> ids = new ArrayList<>();
            final List<String> identities = new ArrayList<>();
            try {
                final List<?> stacks = list(invoke(inputs.get(i), "getEmiStacks"));
                for (Object s : stacks) {
                    final ItemStack stack = emiStack(s);
                    if (stack.isEmpty()) continue;
                    ids.add(StackIds.itemId(stack));
                    identities.add(StackIds.identityKey(stack));
                }
            } catch (Throwable ignored) {

            }
            if (!ids.isEmpty() || !identities.isEmpty()) {
                ingredients.add(new CraftIngredient(i, 1L, ids, identities));
            }
        }
        if (ingredients.isEmpty()) return null;
        boolean shapeless = false;
        try {
            final Field f = recipe.getClass().getField("shapeless");
            shapeless = f.getBoolean(recipe);
        } catch (Throwable ignored) {

        }
        final String id = String.valueOf(invoke(recipe, "getId"));
        return new CraftRecipe(id, width, height, ingredients,
                new CraftResult(StackIds.identityKey(out), Math.max(1, out.getCount())), List.of(), shapeless);
    }

    private static CraftRecipe jeiRecipe(Object layout) throws Exception {
        final Object slotsView = invoke(layout, "getRecipeSlotsView");
        final List<?> slots = list(invoke(slotsView, "getSlotViews"));
        final List<CraftIngredient> ingredients = new ArrayList<>();
        ItemStack output = ItemStack.EMPTY;
        int inputIndex = 0;
        for (Object slot : slots) {
            final Object role = invoke(slot, "getRole");
            final String roleName = String.valueOf(role);
            final List<ItemStack> stacks = new ArrayList<>();
            final Object raw = invoke(slot, "getItemStacks");
            if (raw instanceof Stream<?> stream) {
                stream.forEach(o -> { if (o instanceof ItemStack is && !is.isEmpty()) stacks.add(is); });
            }
            if (stacks.isEmpty()) continue;
            if ("OUTPUT".equals(roleName)) {
                output = stacks.get(0).copy();
            } else if ("INPUT".equals(roleName) && inputIndex < 9) {
                final List<String> ids = new ArrayList<>();
                final List<String> identities = new ArrayList<>();
                for (ItemStack s : stacks) {
                    ids.add(StackIds.itemId(s));
                    identities.add(StackIds.identityKey(s));
                }
                ingredients.add(new CraftIngredient(inputIndex, 1L, ids, identities));
                inputIndex++;
            }
        }
        if (ingredients.isEmpty() || output.isEmpty()) return null;
        final String id = String.valueOf(invoke(layout, "getRecipe"));
        return new CraftRecipe(id, 3, 3, ingredients,
                new CraftResult(StackIds.identityKey(output), Math.max(1, output.getCount())), List.of(), false);
    }

    private static ItemStack emiStack(Object stack) throws Exception {
        final Object result = invoke(stack, "getItemStack");
        return result instanceof ItemStack is ? is : ItemStack.EMPTY;
    }

    private static List<?> list(Object value) {
        return value instanceof List<?> l ? l : List.of();
    }

    private static Object invoke(Object target, String name) throws Exception {
        final Method m = target.getClass().getMethod(name);
        return m.invoke(target);
    }

    private static Object field(Object target, String name) throws Exception {
        Class<?> c = target.getClass();
        while (c != null) {
            try {
                final Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(target);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            }
        }
        return null;
    }
}
