package com.xiuming.xuniterm.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.world.item.ItemStack;

public final class ContainerRecord {
    public static final class Slot {
        public final int index;
        public final String itemId;
        public final String identityKey;
        public final String displayName;
        public final int count;
        public final int maxStack;

        public final List<Slot> nested;

        public transient ItemStack icon;

        public Slot(int index, String itemId, String identityKey, String displayName, int count, int maxStack) {
            this(index, itemId, identityKey, displayName, count, maxStack, List.of());
        }

        public Slot(int index, String itemId, String identityKey, String displayName, int count, int maxStack,
                    List<Slot> nested) {
            this.index = index;
            this.itemId = itemId == null ? "" : itemId;
            this.identityKey = identityKey == null ? "" : identityKey;
            this.displayName = displayName == null ? "" : displayName;
            this.count = count;
            this.maxStack = maxStack;
            this.nested = nested == null ? List.of() : List.copyOf(nested);
        }

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("index", index);
            m.put("itemId", itemId);
            m.put("identityKey", identityKey);
            m.put("displayName", displayName);
            m.put("count", count);
            m.put("maxStack", maxStack);
            if (!nested.isEmpty()) {
                List<Object> list = new ArrayList<>();
                for (Slot s : nested) list.add(s.toMap());
                m.put("nested", list);
            }
            return m;
        }

        public static Slot fromMap(Map<?, ?> m) {
            final List<Slot> nested = new ArrayList<>();
            final Object n = m.get("nested");
            if (n instanceof List<?> nl) {
                for (Object o : nl) {
                    if (o instanceof Map<?, ?> nm) nested.add(Slot.fromMap(nm));
                }
            }
            return new Slot(
                    intOf(m.get("index")),
                    strOf(m.get("itemId")),
                    strOf(m.get("identityKey")),
                    strOf(m.get("displayName")),
                    intOf(m.get("count")),
                    intOf(m.get("maxStack")),
                    nested);
        }
    }

    public final int x;
    public final int y;
    public final int z;
    public final String dimension;
    public int containerSlots;
    public long updatedAt;
    public final List<Slot> slots;

    public long firstSeen;
    public long lastSeen;
    public long lastUsed;
    public boolean stale;
    public final List<String> parts = new ArrayList<>();

    public transient boolean nested;

    public transient boolean nestedFromPlayer;

    public transient int nestedBoxInv = -1;

    public transient String nestedParentKey = "";

    public transient int nestedParentSlot = -1;

    public transient String nestedBoxIdentity = "";

    public ContainerRecord(int x, int y, int z, String dimension, int containerSlots, long updatedAt, List<Slot> slots) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.dimension = dimension == null ? "" : dimension;
        this.containerSlots = containerSlots;
        this.updatedAt = updatedAt;
        this.slots = slots == null ? new ArrayList<>() : new ArrayList<>(slots);
        final long now = updatedAt > 0 ? updatedAt : System.currentTimeMillis();
        this.firstSeen = now;
        this.lastSeen = now;
    }

    public boolean sameBlock(ContainerRecord other) {
        return other != null && x == other.x && y == other.y && z == other.z && dimension.equals(other.dimension);
    }

    public boolean sameContent(ContainerRecord other) {
        if (!sameBlock(other)) return false;
        if (containerSlots != other.containerSlots) return false;
        if (!sameSlots(slots, other.slots)) return false;
        return new LinkedHashSet<>(parts).equals(new LinkedHashSet<>(other.parts));
    }

    private static boolean sameSlots(List<Slot> a, List<Slot> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            final Slot x = a.get(i);
            final Slot y = b.get(i);
            if (x.index != y.index || x.count != y.count || x.maxStack != y.maxStack) return false;
            if (!x.itemId.equals(y.itemId) || !x.identityKey.equals(y.identityKey)
                    || !x.displayName.equals(y.displayName)) return false;
            if (!sameSlots(x.nested, y.nested)) return false;
        }
        return true;
    }

    public static String partKey(int x, int y, int z) {
        return x + "," + y + "," + z;
    }

    public String key() {
        return partKey(x, y, z);
    }

    public List<String> allParts() {
        final Set<String> set = new LinkedHashSet<>();
        set.add(key());
        for (String p : parts) {
            if (p != null && !p.isEmpty()) set.add(p);
        }
        return new ArrayList<>(set);
    }

    public boolean containsPart(int px, int py, int pz) {
        final String k = partKey(px, py, pz);
        for (String p : allParts()) if (p.equals(k)) return true;
        return false;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("x", x);
        m.put("y", y);
        m.put("z", z);
        m.put("dimension", dimension);
        m.put("containerSlots", containerSlots);
        m.put("updatedAt", updatedAt);
        m.put("firstSeen", firstSeen);
        m.put("lastSeen", lastSeen);
        m.put("lastUsed", lastUsed);
        m.put("stale", stale);
        m.put("parts", allParts());
        List<Object> list = new ArrayList<>();
        for (Slot s : slots) list.add(s.toMap());
        m.put("slots", list);
        return m;
    }

    public static ContainerRecord fromMap(Map<?, ?> m) {
        List<ContainerRecord.Slot> slots = new ArrayList<>();
        Object list = m.get("slots");
        if (list instanceof List<?> l) {
            for (Object o : l) {
                if (o instanceof Map<?, ?> sm) slots.add(Slot.fromMap(sm));
            }
        }
        final ContainerRecord r = new ContainerRecord(
                intOf(m.get("x")), intOf(m.get("y")), intOf(m.get("z")),
                strOf(m.get("dimension")), intOf(m.get("containerSlots")),
                longOf(m.get("updatedAt")), slots);
        final long first = longOf(m.get("firstSeen"));
        if (first > 0) r.firstSeen = first;
        final long last = longOf(m.get("lastSeen"));
        if (last > 0) r.lastSeen = last;
        r.lastUsed = longOf(m.get("lastUsed"));
        r.stale = boolOf(m.get("stale"));
        final Object p = m.get("parts");
        if (p instanceof List<?> pl) {
            for (Object o : pl) {
                if (o instanceof Map<?, ?> pm) {
                    r.parts.add(partKey(intOf(pm.get("x")), intOf(pm.get("y")), intOf(pm.get("z"))));
                } else if (o != null && !String.valueOf(o).isEmpty()) {
                    r.parts.add(String.valueOf(o));
                }
            }
        }
        return r;
    }

    private static String strOf(Object o) { return o == null ? "" : String.valueOf(o); }
    private static int intOf(Object o) { return o instanceof Number n ? n.intValue() : 0; }
    private static long longOf(Object o) { return o instanceof Number n ? n.longValue() : 0L; }
    private static boolean boolOf(Object o) { return o instanceof Boolean b ? b : Boolean.parseBoolean(String.valueOf(o)); }
}
