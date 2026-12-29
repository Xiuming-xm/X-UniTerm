package com.xiuming.xuniterm.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.xiuming.xuniterm.api.model.ReachFilter;
import com.xiuming.xuniterm.api.model.ReachPolicy;
import com.xiuming.xuniterm.api.query.QueryParser.Query;
import com.xiuming.xuniterm.api.query.QueryParser;
import com.xiuming.xuniterm.api.query.SearchCompleter;
import com.xiuming.xuniterm.api.query.SearchDoc;
import com.xiuming.xuniterm.api.sort.TerminalSortMode;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

public final class TerminalIndex {
    private static final class Acc {
        String identityKey;
        String itemId;
        String displayName;
        String modId;
        ItemStack icon;
        long total;
        long reachable;
        double distance = Double.MAX_VALUE;
        final List<TerminalEntry.Source> sources = new ArrayList<>();
    }

    private static final Map<String, ItemStack> ICON_CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    private TerminalIndex() {}

    public static ItemStack rememberIcon(ItemStack stack) {
        final long perf = XutPerf.start();
        try {
            return rememberIconInner(stack);
        } finally {
            XutPerf.end("icon.remember", perf);
        }
    }

    private static ItemStack rememberIconInner(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return ItemStack.EMPTY;
        final String key = StackIds.identityKey(stack);
        if (key.isEmpty()) return ItemStack.EMPTY;
        final ItemStack icon = stack.copy();
        icon.setCount(1);
        ICON_CACHE.put(key, icon);
        return icon;
    }

    public static ItemStack iconFor(String identityKey) {
        if (identityKey == null || identityKey.isEmpty()) return ItemStack.EMPTY;
        final ItemStack cached = ICON_CACHE.get(identityKey);
        if (cached != null && !cached.isEmpty()) return cached.copy();
        try {
            final net.minecraft.resources.ResourceLocation id =
                    net.minecraft.resources.ResourceLocation.tryParse(CraftGridModel.itemIdOf(identityKey));
            if (id != null) {
                final net.minecraft.world.item.Item item =
                        net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id);
                if (item != null) return new ItemStack(item);
            }
        } catch (Throwable ignored) {

        }
        return ItemStack.EMPTY;
    }

    public static List<TerminalEntry> build(Minecraft mc, String rawQuery) {
        final long perf = XutPerf.start();
        try {
            return buildInner(mc, rawQuery);
        } finally {
            XutPerf.end("index.build", perf);
        }
    }

    private static List<TerminalEntry> buildInner(Minecraft mc, String rawQuery) {
        if (mc == null || mc.player == null) return List.of();
        final String dimension = ContainerDatabase.currentDimension();
        final double configured = UniTermConfig.dbl("terminal.interact_range");
        final boolean bypass = UniTermConfig.flag("terminal.bypass_mode");
        final double range = ReachPolicy.effectiveRange(configured, bypass);

        final Map<String, Acc> map = new LinkedHashMap<>();
        for (ContainerRecord rec : ContainerDatabase.all()) {
            if (!rec.dimension.isEmpty() && !rec.dimension.equals(dimension)) continue;

            final net.minecraft.core.BlockPos recPos = new net.minecraft.core.BlockPos(rec.x, rec.y, rec.z);
            if (mc.level.isLoaded(recPos) && !ContainerRecorder.whitelisted(mc, recPos)) continue;
            final double distance = Math.sqrt(Math.pow(rec.x + 0.5D - mc.player.getX(), 2)
                    + Math.pow(rec.y + 0.5D - mc.player.getY(), 2)
                    + Math.pow(rec.z + 0.5D - mc.player.getZ(), 2));
            final boolean reachable = ReachPolicy.isReachable(distance, range, bypass);
            for (ContainerRecord.Slot slot : rec.slots) {
                if (slot.count <= 0) continue;

                if (CraftGridModel.isBoundSlot(rec.key(), slot.index)) continue;
                final Acc acc = accumulate(map, slot.identityKey, slot.itemId, slot.displayName,
                        slot.icon != null ? slot.icon : iconFor(slot.identityKey));
                acc.total += slot.count;
                if (reachable) acc.reachable += slot.count;
                if (distance < acc.distance) acc.distance = distance;
                acc.sources.add(new TerminalEntry.Source(rec, slot.index, slot.count, reachable, distance));
            }
        }

        for (ContainerRecord box : NestedBoxIndex.all(mc)) {
            final double distance;
            final boolean reachable;
            if (box.nestedFromPlayer) {
                distance = 0.0D;
                reachable = true;
            } else {
                distance = Math.sqrt(Math.pow(box.x + 0.5D - mc.player.getX(), 2)
                        + Math.pow(box.y + 0.5D - mc.player.getY(), 2)
                        + Math.pow(box.z + 0.5D - mc.player.getZ(), 2));
                reachable = ReachPolicy.isReachable(distance, range, bypass);
            }
            for (ContainerRecord.Slot slot : box.slots) {
                if (slot.count <= 0) continue;
                final Acc acc = accumulate(map, slot.identityKey, slot.itemId, slot.displayName,
                        slot.icon != null ? slot.icon : iconFor(slot.identityKey));
                acc.total += slot.count;
                if (reachable) acc.reachable += slot.count;
                if (distance < acc.distance) acc.distance = distance;
                acc.sources.add(new TerminalEntry.Source(box, slot.index, slot.count, reachable, distance));
            }
        }

        final Query query = QueryParser.parse(rawQuery);
        final Set<String> favorites = new HashSet<>(UniTermConfig.list("favorites.items"));
        final ReachFilter reachFilter = reachFilter();
        final List<TerminalEntry> out = new ArrayList<>();

        for (Acc acc : map.values()) {
            final boolean favorite = favorites.contains(acc.itemId);
            final boolean reachable = acc.reachable > 0;
            final double distance = acc.distance == Double.MAX_VALUE ? 0.0D : acc.distance;
            final TerminalEntry entry = new TerminalEntry(acc.identityKey, acc.itemId, acc.displayName, acc.modId,
                    acc.icon, acc.total, acc.reachable, acc.sources, favorite, reachable, distance);
            if (!ReachPolicy.matchesFilter(reachFilter, reachable)) continue;
            if (!query.matches(docFor(entry))) continue;
            out.add(entry);
        }

        out.sort(comparator());
        return out;
    }

    private static Acc accumulate(Map<String, Acc> map, ItemStack stack) {
        final ItemStack icon = StackIds.copy(stack);
        return accumulate(map, StackIds.identityKey(stack), StackIds.itemId(stack), StackIds.displayName(stack), icon);
    }

    private static Acc accumulate(Map<String, Acc> map, String identityKey, String itemId, String displayName, ItemStack icon) {
        return map.computeIfAbsent(identityKey, k -> {
            final Acc acc = new Acc();
            acc.identityKey = identityKey;
            acc.itemId = itemId;
            acc.displayName = displayName == null || displayName.isEmpty() ? itemId : displayName;
            acc.modId = itemId.contains(":") ? itemId.substring(0, itemId.indexOf(':')) : "";
            if (icon != null) {
                final ItemStack one = icon.copy();
                one.setCount(1);
                acc.icon = one;
            } else {
                try {
                    final net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.tryParse(itemId);
                    if (id != null) {
                        final net.minecraft.world.item.Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id);
                        if (item != null) acc.icon = new ItemStack(item);
                    }
                } catch (Throwable ignored) {

                }
            }
            return acc;
        });
    }

    private static SearchDoc docFor(TerminalEntry entry) {
        final StringBuilder text = new StringBuilder();
        text.append(entry.displayName).append(' ').append(entry.itemId).append(' ').append(entry.modId);
        final List<String> modKeys = new ArrayList<>();
        modKeys.add(entry.modId);
        if (UniTermConfig.flag("search.mod_alias")) {
            final String cn = ModNameIndex.name(entry.modId);
            if (!cn.isEmpty()) {
                text.append(' ').append(cn);
                modKeys.add(cn);
            }
        }
        final List<String> tags = entry.icon == null ? List.of() : StackIds.tags(entry.icon);
        return new SearchDoc(text.toString(), modKeys, tags, "");
    }

    private static ReachFilter reachFilter() {
        final int index = UniTermConfig.enumIndex("terminal.reach_filter");
        final ReachFilter[] values = ReachFilter.values();
        return index >= 0 && index < values.length ? values[index] : ReachFilter.ALL;
    }

    private static Comparator<TerminalEntry> comparator() {
        final int modeIndex = UniTermConfig.enumIndex("terminal.sort_mode");
        final TerminalSortMode[] modes = TerminalSortMode.values();
        final TerminalSortMode mode = modeIndex >= 0 && modeIndex < modes.length ? modes[modeIndex] : TerminalSortMode.COUNT;
        final boolean ascending = UniTermConfig.flag("terminal.sort_ascending");
        final boolean reachableBasis = "REACHABLE".equals(UniTermConfig.enumName("terminal.sort_count_basis", "REACHABLE", "TOTAL"));

        return (a, b) -> {
            int c = Boolean.compare(b.favorite, a.favorite);
            if (c != 0) return c;
            c = Boolean.compare(b.reachable, a.reachable);
            if (c != 0) return c;
            switch (mode) {
                case COUNT -> c = Long.compare(reachableBasis ? a.reachableCount : a.totalCount,
                        reachableBasis ? b.reachableCount : b.totalCount);
                case MOD_ID -> c = a.modId.compareToIgnoreCase(b.modId);
                case ITEM_ID -> c = a.itemId.compareTo(b.itemId);
                case DISTANCE -> c = Double.compare(a.distance, b.distance);
                case RECENT -> c = Long.compare(RecentUseStore.last(a.itemId), RecentUseStore.last(b.itemId));
                default -> c = 0;
            }
            if (c != 0) return ascending ? c : -c;
            c = a.itemId.compareTo(b.itemId);
            if (c != 0) return c;
            return a.identityKey.compareTo(b.identityKey);
        };
    }

    public static List<String> complete(String value, Minecraft mc) {
        if (value == null || value.isEmpty()) return List.of();
        if (value.startsWith("@")) {
            final List<String> raw = new ArrayList<>();
            for (Map.Entry<String, String> e : ModNameIndex.snapshot().entrySet()) {
                raw.add(e.getKey());
                if (!e.getValue().isEmpty()) raw.add(e.getValue());
            }
            final List<String> out = new ArrayList<>();
            for (String c : SearchCompleter.complete(value.substring(1), raw)) out.add("@" + c);
            return out;
        }
        final List<TerminalEntry> all = build(mc, "");
        if (value.startsWith("#")) {
            final List<String> raw = new ArrayList<>();
            for (TerminalEntry e : all) if (e.icon != null) raw.addAll(StackIds.tags(e.icon));
            final List<String> out = new ArrayList<>();
            for (String c : SearchCompleter.complete(value.substring(1), raw)) out.add("#" + c);
            return out;
        }
        final List<String> raw = new ArrayList<>();
        for (TerminalEntry e : all) {
            raw.add(e.displayName);
            raw.add(e.itemId);
        }
        return SearchCompleter.complete(value, raw);
    }

    public static String toggleFavorite(String itemId) {
        if (itemId == null || itemId.isEmpty()) return "";
        final List<String> list = new ArrayList<>(UniTermConfig.list("favorites.items"));
        final boolean added;
        if (list.contains(itemId)) {
            list.remove(itemId);
            added = false;
        } else {
            list.add(itemId);
            added = true;
        }
        UniTermConfig.setList("favorites.items", list);
        return added ? "added" : "removed";
    }

    public static boolean isFavorite(String itemId) {
        return itemId != null && UniTermConfig.list("favorites.items").contains(itemId);
    }
}
