package com.xiuming.xuniterm.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.item.ItemStack;

public final class TerminalEntry {
    public static final class Source {
        public final ContainerRecord record;
        public final int slot;
        public final int count;
        public final boolean reachable;
        public final double distance;

        public Source(ContainerRecord record, int slot, int count, boolean reachable, double distance) {
            this.record = record;
            this.slot = slot;
            this.count = count;
            this.reachable = reachable;
            this.distance = distance;
        }

        public boolean playerInventory() {
            return record == null;
        }
    }

    public final String identityKey;
    public final String itemId;
    public final String displayName;
    public final String modId;
    public final ItemStack icon;
    public final long totalCount;
    public final long reachableCount;
    public final List<Source> sources;
    public final boolean favorite;
    public final boolean reachable;
    public final double distance;

    public TerminalEntry(String identityKey, String itemId, String displayName, String modId, ItemStack icon,
                         long totalCount, long reachableCount, List<Source> sources,
                         boolean favorite, boolean reachable, double distance) {
        this.identityKey = identityKey;
        this.itemId = itemId;
        this.displayName = displayName;
        this.modId = modId;
        this.icon = icon;
        this.totalCount = totalCount;
        this.reachableCount = reachableCount;
        this.sources = sources == null ? List.of() : List.copyOf(sources);
        this.favorite = favorite;
        this.reachable = reachable;
        this.distance = distance;
    }

    public Source firstUsableSource() {
        for (Source s : sources) {
            if (s.record != null && s.reachable) return s;
        }
        return null;
    }

    public Source firstContainerSource() {
        for (Source s : sources) {
            if (s.record != null) return s;
        }
        return null;
    }

    public Source firstInventorySource() {
        for (Source s : sources) {
            if (s.record == null) return s;
        }
        return null;
    }

    public static List<Source> copySources(List<Source> in) {
        return in == null ? new ArrayList<>() : new ArrayList<>(in);
    }
}
