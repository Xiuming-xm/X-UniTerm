package com.xiuming.xuniterm.client;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.xiuming.xcore.config.Json;

import net.minecraft.client.Minecraft;

public final class ContainerDatabase {
    private static final long SAVE_DEBOUNCE_MS = 1000L;
    private static final List<ContainerRecord> records = new ArrayList<>();
    private static final ExecutorService SAVER = Executors.newSingleThreadExecutor(r -> {
        final Thread t = new Thread(r, "X-UniTerm-ContainerDB-Saver");
        t.setDaemon(true);
        return t;
    });
    private static final Object SAVE_LOCK = new Object();
    private static final Object IO_LOCK = new Object();
    private static boolean dirty;
    private static boolean scheduled;
    private static volatile long lastSaveMs;
    private static volatile long lastWrittenRevision = -1L;
    private static volatile String lastWrittenJson = "";
    private static volatile String worldKey = "";
    private static volatile String dimension = "";
    private static volatile Path file;
    private static Path gameDir;
    private static long revision;

    private ContainerDatabase() {}

    public static synchronized void bindWorld(Minecraft mc, Path dir) {
        if (mc == null || mc.level == null) return;
        gameDir = dir;
        final String dim = mc.level.dimension().identifier().toString();
        final String save = saveName(mc);
        final String key = save + "|" + dim;
        if (key.equals(worldKey)) return;

        flushSync();
        ContainerRescanService.clear();
        CraftGridModel.clearAll();
        worldKey = key;
        dimension = dim;
        String safe = key.replaceAll("[^A-Za-z0-9._-]", "_");
        if (safe.length() > 80) safe = safe.substring(0, 40) + "_" + Integer.toHexString(key.hashCode());
        file = UniTermPaths.worldDir(dir).resolve(safe).resolve("containers.json");
        lastWrittenRevision = -1L;
        lastWrittenJson = "";
        records.clear();
        load();
        ModNameIndex.invalidate();
        XutLog.info("container database bound: " + file + " records=" + records.size());
    }

    public static synchronized String currentDimension() {
        return dimension;
    }

    public static synchronized Path file() {
        return file;
    }

    public static synchronized List<ContainerRecord> all() {
        return new ArrayList<>(records);
    }

    public static synchronized int count() {
        return records.size();
    }

    public static synchronized long revision() {
        return revision;
    }

    public static synchronized ContainerRecord findAny(int x, int y, int z) {
        for (ContainerRecord rec : records) {
            if (rec.containsPart(x, y, z)) return rec;
        }
        return null;
    }

    private static boolean overlaps(ContainerRecord a, ContainerRecord b) {
        if (a == null || b == null) return false;
        for (String part : a.allParts()) {
            if (b.allParts().contains(part)) return true;
        }
        return false;
    }

    public static synchronized void upsert(ContainerRecord rec) {
        final long perf = XutPerf.start();
        try {
            upsertInner(rec);
        } finally {
            XutPerf.end("db.upsert", perf);
        }
    }

    private static void upsertInner(ContainerRecord rec) {
        if (rec == null) return;
        final long now = System.currentTimeMillis();
        ContainerRecord old = null;
        for (ContainerRecord r : records) {
            if (r.sameBlock(rec) || overlaps(r, rec)) {
                old = r;
                break;
            }
        }
        if (old != null) {
            if (old.firstSeen > 0) rec.firstSeen = old.firstSeen;
            rec.lastUsed = old.lastUsed;
            final java.util.Set<String> merged = new java.util.LinkedHashSet<>(rec.allParts());
            merged.addAll(old.allParts());
            rec.parts.clear();
            rec.parts.addAll(merged);
            if (old.sameContent(rec)) {

                rec.updatedAt = old.updatedAt;
                rec.lastSeen = old.lastSeen;
                rec.stale = old.stale;
                records.set(records.indexOf(old), rec);
                return;
            }
            final ContainerRecord oldRef = old;
            records.removeIf(r -> r == oldRef || r.sameBlock(rec) || r.sameBlock(oldRef) || overlaps(r, rec));
        }
        rec.stale = false;
        rec.lastSeen = now;
        rec.updatedAt = now;
        records.add(rec);
        revision++;
        save();
    }

    public static synchronized void applyTake(int x, int y, int z, String identityKey, int amount) {
        if (amount <= 0) return;
        for (ContainerRecord rec : records) {
            if (!rec.containsPart(x, y, z)) continue;
            int left = amount;
            final List<ContainerRecord.Slot> next = new ArrayList<>();
            for (ContainerRecord.Slot s : rec.slots) {
                if (left > 0 && s.identityKey.equals(identityKey)) {
                    int take = Math.min(left, s.count);
                    left -= take;
                    if (s.count - take > 0) {
                        next.add(new ContainerRecord.Slot(s.index, s.itemId, s.identityKey, s.displayName, s.count - take, s.maxStack, s.nested));
                    }
                } else {
                    next.add(s);
                }
            }
            rec.slots.clear();
            rec.slots.addAll(next);
            if (left == 0) {
                final long now = System.currentTimeMillis();
                rec.updatedAt = now;
                rec.lastSeen = now;
                rec.lastUsed = now;
                rec.stale = false;
                revision++;
            }
            save();
            return;
        }
    }

    public static synchronized int purgeInvalid(Minecraft mc) {
        if (mc == null || mc.level == null) return 0;
        final String dim = mc.level.dimension().identifier().toString();
        int removed = 0;
        final java.util.Iterator<ContainerRecord> it = records.iterator();
        while (it.hasNext()) {
            final ContainerRecord rec = it.next();
            if (rec.nested) continue;
            if (!rec.dimension.isEmpty() && !rec.dimension.equals(dim)) continue;
            final net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(rec.x, rec.y, rec.z);
            if (!mc.level.isLoaded(pos)) continue;
            if (!ContainerRecorder.whitelisted(mc, pos)) {
                it.remove();
                removed++;
            }
        }
        if (removed > 0) {
            revision++;
            save();
            XutLog.info("purged invalid container records: " + removed);
        }
        return removed;
    }

    public static synchronized boolean markStale(int x, int y, int z) {
        final ContainerRecord rec = findAny(x, y, z);
        if (rec == null) return false;
        rec.stale = true;
        revision++;
        save();
        return true;
    }

    public static synchronized boolean markSeen(int x, int y, int z) {
        final ContainerRecord rec = findAny(x, y, z);
        if (rec == null) return false;
        rec.lastSeen = System.currentTimeMillis();
        rec.stale = false;
        revision++;
        save();
        return true;
    }

    public static synchronized boolean touchUsed(int x, int y, int z) {
        final ContainerRecord rec = findAny(x, y, z);
        if (rec == null) return false;
        final long now = System.currentTimeMillis();
        rec.lastUsed = now;
        rec.lastSeen = now;
        revision++;
        save();
        return true;
    }

    public static synchronized void clearAll() {
        records.clear();
        revision++;
        save();
    }

    public static synchronized void unbind() {
        flushSync();
        ContainerRescanService.clear();
        CraftGridModel.clearAll();
        records.clear();
        worldKey = "";
        dimension = "";
        file = null;
    }

    private static String saveName(Minecraft mc) {
        try {
            if (mc.getSingleplayerServer() != null) {
                return "sp-" + mc.getSingleplayerServer().getWorldData().getLevelName();
            }
            if (mc.getCurrentServer() != null) {
                return "mp-" + mc.getCurrentServer().ip;
            }
        } catch (Throwable ignored) {

        }
        return "unknown";
    }

    private static void load() {
        if (file == null) return;
        for (Path candidate : new Path[] {file, sibling("containers.json.bak1"), sibling("containers.json.bak2")}) {
            if (candidate == null || !Files.isRegularFile(candidate)) continue;
            try {
                final Object root = Json.parse(Files.readString(candidate, StandardCharsets.UTF_8));
                if (!(root instanceof Map<?, ?> rootMap)) continue;
                final Object list = rootMap.get("records");
                if (!(list instanceof List<?> l)) continue;
                for (Object o : l) {
                    if (o instanceof Map<?, ?> m) records.add(ContainerRecord.fromMap(m));
                }
                if (!candidate.equals(file)) XutLog.warn("container database restored from " + candidate.getFileName());
                return;
            } catch (Throwable t) {
                XutLog.warn("container database unreadable (" + candidate.getFileName() + "): " + t);
            }
        }
    }

    private static void save() {
        final long perf = XutPerf.start();
        try {
            saveInner();
        } finally {
            XutPerf.end("db.markDirty", perf);
        }
    }

    private static void saveInner() {
        if (file == null) return;
        synchronized (SAVE_LOCK) {
            dirty = true;
            if (!scheduled) {
                scheduled = true;
                try {
                    SAVER.execute(ContainerDatabase::drainSave);
                } catch (Throwable t) {
                    scheduled = false;
                    flushSync();
                }
            }
        }
    }

    private static void drainSave() {
        while (true) {
            final long wait = Math.max(0L, SAVE_DEBOUNCE_MS - (System.currentTimeMillis() - lastSaveMs));
            if (wait > 0L) {
                synchronized (SAVE_LOCK) {
                    if (!dirty) { scheduled = false; return; }
                    try { SAVE_LOCK.wait(wait); } catch (InterruptedException ignored) {}
                }
                continue;
            }
            synchronized (SAVE_LOCK) {
                if (!dirty) { scheduled = false; return; }
                dirty = false;
            }

            final List<ContainerRecord> snapshot;
            final long rev;
            final String key;
            final String dim;
            final Path target;
            synchronized (ContainerDatabase.class) {
                snapshot = new ArrayList<>(records);
                rev = revision;
                key = worldKey;
                dim = dimension;
                target = file;
            }
            if (target != null && rev != lastWrittenRevision) {
                writeFile(target, key, buildRoot(snapshot, key, dim), rev);
            }
            lastSaveMs = System.currentTimeMillis();
        }
    }

    private static void flushSync() {
        final long perf = XutPerf.start();
        try {
            flushSyncInner();
        } finally {
            XutPerf.end("db.flushSync", perf);
        }
    }

    private static void flushSyncInner() {
        final List<ContainerRecord> snapshot;
        final long rev;
        final String key;
        final String dim;
        final Path target;
        synchronized (ContainerDatabase.class) {
            snapshot = new ArrayList<>(records);
            rev = revision;
            key = worldKey;
            dim = dimension;
            target = file;
            synchronized (SAVE_LOCK) { dirty = false; }
        }
        if (target != null && rev != lastWrittenRevision) {
            writeFile(target, key, buildRoot(snapshot, key, dim), rev);
        }
        lastSaveMs = System.currentTimeMillis();
    }

    private static Map<String, Object> buildRoot(List<ContainerRecord> snapshot, String key, String dim) {
        final long perf = XutPerf.start();
        try {
            final Map<String, Object> root = new LinkedHashMap<>();
            root.put("world", key);
            root.put("dimension", dim);
            final List<Object> list = new ArrayList<>();
            for (ContainerRecord r : snapshot) list.add(r.toMap());
            root.put("records", list);
            return root;
        } finally {
            XutPerf.end("db.buildRoot", perf);
        }
    }

    private static void writeFile(Path target, String key, Map<String, Object> root, long rev) {
        if (target == null) return;
        final long perf = XutPerf.start();
        synchronized (IO_LOCK) {
            try {

                if (!target.equals(file) || key == null || !key.equals(worldKey)) return;
                if (rev < lastWrittenRevision) return;
                final String json = Json.write(root);
                if (json.equals(lastWrittenJson) && Files.isRegularFile(target)) {
                    lastWrittenRevision = rev;
                    return;
                }
                Files.createDirectories(target.getParent());
                final Path tmp = target.resolveSibling("containers.json.tmp");
                Files.writeString(tmp, json, StandardCharsets.UTF_8);
                rotateBackups(target);
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                lastWrittenJson = json;
                lastWrittenRevision = rev;
            } catch (Throwable t) {
                XutLog.warn("container database save failed: " + t);
            } finally {
                XutPerf.end("db.save.async", perf);
            }
        }
    }

    private static Path sibling(String name) {
        return file == null ? null : file.resolveSibling(name);
    }

    private static void rotateBackups(Path target) {
        try {
            if (!Files.isRegularFile(target)) return;
            for (int i = 2; i >= 1; i--) {
                final Path from = target.resolveSibling("containers.json.bak" + i);
                final Path to = target.resolveSibling("containers.json.bak" + (i + 1));
                if (Files.isRegularFile(from)) Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
            }
            Files.copy(target, target.resolveSibling("containers.json.bak1"), StandardCopyOption.REPLACE_EXISTING);
        } catch (Throwable t) {
            XutLog.warn("container database backup failed: " + t);
        }
    }
}
