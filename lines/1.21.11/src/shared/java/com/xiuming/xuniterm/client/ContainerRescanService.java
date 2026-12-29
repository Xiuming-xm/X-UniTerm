package com.xiuming.xuniterm.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.xiuming.xuniterm.api.model.ReachPolicy;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

public final class ContainerRescanService {
    private static final int MAX_BATCH = 6;
    private static final Set<Long> queued = new HashSet<>();

    private ContainerRescanService() {}

    public static void clear() {
        queued.clear();
    }

    public static void onTerminalOpened(Minecraft mc) {
        final long perf = XutPerf.start();
        try {
            onTerminalOpenedInner(mc);
        } finally {
            XutPerf.end("rescan.opened", perf);
        }
    }

    private static void onTerminalOpenedInner(Minecraft mc) {
        if (!UniTermConfig.flag("scan.enabled") || !UniTermConfig.flag("scan.auto_scan")) return;
        if (mc == null || mc.player == null || mc.level == null) return;
        ContainerDatabase.purgeInvalid(mc);
        if (PointerModel.active()) return;

        if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) return;
        startNearby(mc);
    }

    public static int startNearby(Minecraft mc) {
        final long perf = XutPerf.start();
        try {
            return startNearbyInner(mc);
        } finally {
            XutPerf.end("rescan.startNearby", perf);
        }
    }

    private static int startNearbyInner(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null) return 0;

        if (InteractionEngine.isBusy() || queued.size() >= MAX_BATCH) return 0;
        final String dim = mc.level.dimension().identifier().toString();
        final boolean bypass = UniTermConfig.flag("terminal.bypass_mode");
        final double range = ReachPolicy.effectiveRange(UniTermConfig.dbl("terminal.interact_range"), bypass);
        final List<BlockPos> candidates = new ArrayList<>();
        final BlockPos center = mc.player.blockPosition();
        final int minCx = (center.getX() - (int) Math.ceil(range)) >> 4;
        final int maxCx = (center.getX() + (int) Math.ceil(range)) >> 4;
        final int minCz = (center.getZ() - (int) Math.ceil(range)) >> 4;
        final int maxCz = (center.getZ() + (int) Math.ceil(range)) >> 4;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                if (!mc.level.hasChunk(cx, cz)) continue;
                final LevelChunk chunk = mc.level.getChunk(cx, cz);
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    final BlockPos pos = be.getBlockPos();
                    if (!mc.level.isLoaded(pos)) continue;
                    if (ContainerDatabase.findAny(pos.getX(), pos.getY(), pos.getZ()) != null) continue;
                    if (mc.player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > range * range) continue;
                    if (!ContainerRecorder.whitelisted(mc, pos)) continue;
                    final long key = pos.asLong();
                    if (queued.contains(key)) continue;
                    candidates.add(pos.immutable());
                }
            }
        }
        candidates.sort(Comparator.comparingDouble(p -> mc.player.distanceToSqr(p.getX() + 0.5D, p.getY() + 0.5D, p.getZ() + 0.5D)));
        XutLog.debug("auto-scan candidates=" + candidates.size() + " range=" + range + " queued=" + queued.size());
        int submitted = 0;
        for (BlockPos pos : candidates) {
            final long key = pos.asLong();
            final InteractionEngine.Request request = new InteractionEngine.Request(pos, StealthBackend.blockUseOpener(pos),
                    new ScanTask(pos), (success, reason, moved) -> {
                        queued.remove(key);
                        if (success) {
                            XutLog.debug("auto-scanned container " + pos.getX() + "," + pos.getY() + "," + pos.getZ());
                        } else {
                            XutLog.debug("auto-scan failed " + pos.getX() + "," + pos.getY() + "," + pos.getZ() + ": " + reason);
                        }
                    });
            if (InteractionEngine.submit(request)) {
                submitted++;
                queued.add(key);
                if (submitted >= MAX_BATCH) break;
            } else {
                queued.remove(key);
            }
        }
        if (submitted > 0) {
            XutLog.debug("auto-scan queued " + submitted + " unrecorded containers in " + dim);
        }
        return submitted;
    }

    public static int rescanAll(java.util.Collection<ContainerRecord> records) {
        if (records == null || records.isEmpty()) return 0;
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) return 0;
        final boolean bypass = UniTermConfig.flag("terminal.bypass_mode");
        final double range = ReachPolicy.effectiveRange(UniTermConfig.dbl("terminal.interact_range"), bypass);
        int submitted = 0;
        for (ContainerRecord rec : records) {
            if (rec == null || rec.nested) continue;
            final BlockPos pos = new BlockPos(rec.x, rec.y, rec.z);
            if (!mc.level.isLoaded(pos)) {
                ContainerDatabase.markStale(rec.x, rec.y, rec.z);
                continue;
            }
            final double d = Math.sqrt(Math.pow(rec.x + 0.5D - mc.player.getX(), 2)
                    + Math.pow(rec.y + 0.5D - mc.player.getY(), 2) + Math.pow(rec.z + 0.5D - mc.player.getZ(), 2));
            if (!ReachPolicy.isReachable(d, range, bypass)) {
                ContainerDatabase.markStale(rec.x, rec.y, rec.z);
                continue;
            }
            final InteractionEngine.Request request = new InteractionEngine.Request(pos, StealthBackend.blockUseOpener(pos),
                    new RescanTask(rec, pos), (success, reason, moved) -> {
                        if (!success) ContainerDatabase.markStale(rec.x, rec.y, rec.z);
                    });
            if (InteractionEngine.submit(request)) submitted++;
        }
        return submitted;
    }

    public static boolean rescan(ContainerRecord rec, InteractionEngine.Callback callback) {
        if (rec == null || InteractionEngine.isBusy()) return false;
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) return false;
        final BlockPos pos = new BlockPos(rec.x, rec.y, rec.z);
        if (!mc.level.isLoaded(pos)) {
            ContainerDatabase.markStale(rec.x, rec.y, rec.z);
            if (callback != null) callback.onDone(false, "not_loaded", 0);
            return false;
        }
        final boolean bypass = UniTermConfig.flag("terminal.bypass_mode");
        final double range = ReachPolicy.effectiveRange(UniTermConfig.dbl("terminal.interact_range"), bypass);
        final double d = Math.sqrt(Math.pow(rec.x + 0.5D - mc.player.getX(), 2)
                + Math.pow(rec.y + 0.5D - mc.player.getY(), 2) + Math.pow(rec.z + 0.5D - mc.player.getZ(), 2));
        if (!ReachPolicy.isReachable(d, range, bypass)) {
            ContainerDatabase.markStale(rec.x, rec.y, rec.z);
            if (callback != null) callback.onDone(false, "out_of_range", 0);
            return false;
        }
        final InteractionEngine.Request request = new InteractionEngine.Request(pos, StealthBackend.blockUseOpener(pos),
                new RescanTask(rec, pos), (success, reason, moved) -> {
                    if (!success) ContainerDatabase.markStale(rec.x, rec.y, rec.z);
                    if (callback != null) callback.onDone(success, reason, 0);
                });
        return InteractionEngine.submit(request);
    }

    private static final class RescanTask implements InteractionEngine.Task {
        private final ContainerRecord rec;
        private final BlockPos pos;

        RescanTask(ContainerRecord rec, BlockPos pos) {
            this.rec = rec;
            this.pos = pos;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            try {
                final ContainerRecord written = ContainerRecorder.recordMenu(s.mc(), s.menu(), pos, "xuniterm:rescan");
                if (written == null) {
                    ContainerDatabase.markStale(rec.x, rec.y, rec.z);
                    s.fail("record_failed");
                } else {
                    s.complete(true, "", 0);
                }
            } catch (Throwable t) {
                XutLog.warn("rescan record failed: " + t);
                s.fail("record_error");
            }
        }
    }

    private static final class ScanTask implements InteractionEngine.Task {
        private final BlockPos pos;

        ScanTask(BlockPos pos) {
            this.pos = pos;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            try {
                final ContainerRecord written = ContainerRecorder.recordMenu(s.mc(), s.menu(), pos, "xuniterm:autoscan");
                if (written == null) {
                    s.fail("record_failed");
                } else {
                    s.complete(true, "", 0);
                }
            } catch (Throwable t) {
                XutLog.warn("auto-scan record failed: " + t);
                s.fail("record_error");
            }
        }
    }
}
