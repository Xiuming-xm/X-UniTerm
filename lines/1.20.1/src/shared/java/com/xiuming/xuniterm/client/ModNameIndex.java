package com.xiuming.xuniterm.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class ModNameIndex {
    private static Map<String, String> names;

    private ModNameIndex() {}

    public static synchronized void invalidate() {
        names = null;
    }

    public static synchronized String name(String namespace) {
        ensure();
        return names.getOrDefault(namespace, "");
    }

    public static synchronized Map<String, String> snapshot() {
        ensure();
        return names;
    }

    private static void ensure() {
        if (names != null) return;
        final Map<String, String> result = new LinkedHashMap<>();
        final Set<String> generic = new HashSet<>();

        try {
            final List<CreativeModeTab> tabs = new ArrayList<>();
            for (CreativeModeTab tab : BuiltInRegistries.CREATIVE_MODE_TAB) {
                if (tab.getType() != CreativeModeTab.Type.CATEGORY) continue;
                tabs.add(tab);
                final ResourceLocation key = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
                if (key != null && "minecraft".equals(key.getNamespace())) {
                    final String title = tab.getDisplayName().getString();
                    if (!title.isEmpty()) generic.add(title);
                }
            }

            for (CreativeModeTab tab : tabs) {
                final ResourceLocation key = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
                if (key != null && "minecraft".equals(key.getNamespace())) continue;
                final String title = tab.getDisplayName().getString().trim();
                if (title.isEmpty() || generic.contains(title)) continue;
                final Map<String, Integer> counts = new HashMap<>();
                int total = 0;
                for (ItemStack stack : tab.getDisplayItems()) {
                    if (stack.isEmpty()) continue;
                    final String ns = BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace();
                    if ("minecraft".equals(ns)) continue;
                    counts.merge(ns, 1, Integer::sum);
                    total++;
                }
                for (Map.Entry<String, Integer> e : counts.entrySet()) {
                    if (total > 0 && e.getValue() * 2 > total) result.putIfAbsent(e.getKey(), title);
                }
            }

            for (Item item : BuiltInRegistries.ITEM) {
                final ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
                final String ns = id.getNamespace();
                if ("minecraft".equals(ns) || result.containsKey(ns)) continue;
                final String key = "itemGroup." + ns;
                final String translated = I18n.get(key);
                if (translated != null && !translated.isEmpty() && !translated.equals(key)) {
                    result.putIfAbsent(ns, translated);
                }
            }
        } catch (Throwable t) {
            XutLog.warn("mod name index failed: " + t);
        }

        names = result;
    }
}
