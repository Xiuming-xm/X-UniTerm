package com.xiuming.xuniterm.client;

import java.util.ArrayList;
import java.util.List;

import com.xiuming.xcore.config.OptionValue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class XutOpenPerfTest {
    private static final boolean ENABLED = Boolean.getBoolean("xuniterm.openperf");
    private static final String TAG = "[XUT-OPENPERF] ";
    private static final int SAMPLE_TICKS = 100;

    private static int stage;
    private static int ticks;
    private static int minFps = Integer.MAX_VALUE;
    private static long fpsSum;
    private static int fpsSamples;
    private static BlockPos chestPos;
    private static BlockState oldChestState;
    private static boolean origScanEnabled;
    private static boolean origAutoScan;
    private static boolean done;
    private static boolean worldOpenRequested;
    private static int menuTicks;
    private static String setupError;
    private static boolean stressInjected;

    static {
        System.out.println(TAG + "INIT enabled=" + ENABLED);
    }

    private XutOpenPerfTest() {}

    public static void tick(Minecraft mc) {
        if (!ENABLED) return;
        if (done || mc == null) return;
        if (mc.player == null || mc.level == null) {
            if (!worldOpenRequested && ++menuTicks >= 400) {
                worldOpenRequested = true;
                System.out.println(TAG + "opening test world (测试存档)");
                mc.createWorldOpenFlows().openWorld("测试存档", () -> {});
            }
            return;
        }
        try {
            tickInner(mc);
        } catch (Throwable t) {
            System.out.println(TAG + "EXCEPTION stage=" + stage + " " + t);
            t.printStackTrace(System.out);
            cleanup(mc);
            done = true;
        }
    }

    private static void tickInner(Minecraft mc) {
        switch (stage) {
            case 0 -> {
                if (ticks == 0) {
                    try { mc.getWindow().setFramerateLimit(500); } catch (Throwable ignored) {}
                    final MinecraftServer server = mc.getSingleplayerServer();
                    if (server == null) {
                        System.out.println(TAG + "NO_INTEGRATED_SERVER");
                        cleanup(mc);
                        done = true;
                        return;
                    }
                    origScanEnabled = UniTermConfig.flag("scan.enabled");
                    origAutoScan = UniTermConfig.flag("scan.auto_scan");
                    server.execute(() -> {
                        try {
                            final ServerLevel level = server.getLevel(mc.level.dimension());
                            final ServerPlayer sp = server.getPlayerList().getPlayer(mc.player.getUUID());
                            if (level == null || sp == null) {
                                setupError = "no_level_or_player";
                                return;
                            }
                            chestPos = sp.blockPosition().offset(1, 0, 0);
                            level.getChunkAt(chestPos);
                            oldChestState = level.getBlockState(chestPos);
                            level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
                            final BlockEntity be = level.getBlockEntity(chestPos);
                            if (!(be instanceof ChestBlockEntity chest)) {
                                setupError = "no_chest_be " + be;
                                return;
                            }
                            for (int i = 0; i < chest.getContainerSize(); i++) {
                                chest.setItem(i, new ItemStack(i == 0 ? Items.OAK_PLANKS : Items.COBBLESTONE, 32));
                            }
                        } catch (Throwable t) {
                            setupError = String.valueOf(t);
                        }
                    });
                }
                if (setupError != null) {
                    System.out.println(TAG + "SETUP_FAILED " + setupError);
                    cleanup(mc);
                    done = true;
                    return;
                }
                if (++ticks > 200) {
                    System.out.println(TAG + "SETUP_TIMEOUT chest=" + chestPos);
                    cleanup(mc);
                    done = true;
                    return;
                }
                if (chestPos == null) return;
                final int extraRecords = Integer.getInteger("xuniterm.openperf.records", 0);
                if (extraRecords > 0 && !stressInjected) {
                    stressInjected = true;
                    final String dim = mc.level.dimension().location().toString();
                    final long now = System.currentTimeMillis();
                    for (int r = 0; r < extraRecords; r++) {
                        final List<ContainerRecord.Slot> slots = new ArrayList<>();
                        for (int s = 0; s < 27; s++) {
                            slots.add(new ContainerRecord.Slot(s, "minecraft:cobblestone",
                                    "minecraft:cobblestone|", "圆石", 32, 64, List.of()));
                        }
                        ContainerDatabase.upsert(new ContainerRecord(1000 + r, 64, 1000,
                                dim, 27, now, slots));
                    }
                }

                final Vec3 eye = mc.player.getEyePosition(1.0F);
                final Vec3 target = Vec3.atCenterOf(chestPos);
                final double dx = target.x - eye.x;
                final double dy = target.y - eye.y;
                final double dz = target.z - eye.z;
                final double horiz = Math.sqrt(dx * dx + dz * dz);
                mc.player.setYRot((float) Math.toDegrees(Math.atan2(-dx, dz)));
                mc.player.setXRot((float) Math.toDegrees(-Math.atan2(dy, horiz)));
                System.out.println(TAG + "SETUP chest=" + chestPos + " scan.enabled=" + origScanEnabled
                        + " scan.auto_scan=" + origAutoScan + " db.records=" + ContainerDatabase.count());
                begin(1);
            }
            case 1 -> sample(mc, "idle_no_screen", 2);
            case 2 -> {

                mc.hitResult = new BlockHitResult(Vec3.atCenterOf(chestPos), Direction.UP, chestPos, false);
                if (ticks == 0) {
                    XutPerf.reset();
                    final BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(chestPos),
                            Direction.UP, chestPos, false);
                    ClientHooks.get().sendUseBlock(mc.player, InteractionHand.MAIN_HAND, hit);
                }
                if (ticks < 20 || !(mc.screen instanceof AbstractContainerScreen<?> s)) {
                    if (++ticks > 120) {
                        System.out.println(TAG + "PHASE chest_native FAILED_TO_OPEN screen="
                                + (mc.screen == null ? "null" : mc.screen.getClass().getName()));
                        begin(3);
                    }
                    return;
                }
                if (ticks == 20) {
                    System.out.println(TAG + "CHEST_OPEN hit=" + mc.hitResult + " block="
                            + mc.level.getBlockState(chestPos).getBlock() + " lastPos="
                            + ContainerRecorder.lastBlockPos() + " menu=" + mc.player.containerMenu);
                }
                record(mc);
                if (++ticks >= 20 + SAMPLE_TICKS) {
                    report("chest_native_recorder_on", sName(mc));
                    setScan(mc, false, false);
                    begin(3);
                }
            }
            case 3 -> {
                mc.hitResult = new BlockHitResult(Vec3.atCenterOf(chestPos), Direction.UP, chestPos, false);
                if (ticks == 0) XutPerf.reset();
                if (!(mc.screen instanceof AbstractContainerScreen<?> s)) {
                    report("chest_recorder_off", "SCREEN_CLOSED");
                    setScan(mc, origScanEnabled, origAutoScan);
                    begin(4);
                    return;
                }
                record(mc);
                if (++ticks >= SAMPLE_TICKS) {
                    report("chest_recorder_off", sName(mc));
                    setScan(mc, origScanEnabled, origAutoScan);
                    mc.player.closeContainer();
                    begin(4);
                }
            }
            case 4 -> {
                if (ticks == 0) {
                    XutPerf.reset();
                    UniTermScreen.open(mc);
                }
                if (ticks < 20 || !(mc.screen instanceof UniTermScreen)) {
                    if (++ticks > 120) {
                        System.out.println(TAG + "PHASE terminal_scan_on FAILED_TO_OPEN");
                        begin(5);
                    }
                    return;
                }
                record(mc);
                if (++ticks >= 20 + SAMPLE_TICKS) {
                    report("terminal_scan_on", sName(mc));
                    setScan(mc, false, false);
                    begin(5);
                }
            }
            case 5 -> {
                if (ticks == 0) XutPerf.reset();
                record(mc);
                if (++ticks >= SAMPLE_TICKS) {
                    report("terminal_scan_off", sName(mc));
                    setScan(mc, origScanEnabled, origAutoScan);
                    cleanup(mc);
                    done = true;
                    try { mc.stop(); } catch (Throwable ignored) {}
                }
            }
            default -> {}
        }
    }

    private static void begin(int next) {
        stage = next;
        ticks = 0;
        minFps = Integer.MAX_VALUE;
        fpsSum = 0;
        fpsSamples = 0;
    }

    private static void sample(Minecraft mc, String name, int next) {
        if (ticks == 0) XutPerf.reset();
        record(mc);
        if (++ticks >= SAMPLE_TICKS) {
            report(name, sName(mc));
            begin(next);
        }
    }

    private static void record(Minecraft mc) {
        final int fps = mc.getFps();
        if (fps > 0) {
            fpsSum += fps;
            fpsSamples++;
            if (fps < minFps) minFps = fps;
        }
    }

    private static void report(String name, String screen) {
        final long avg = fpsSamples == 0 ? -1 : fpsSum / fpsSamples;
        final int min = minFps == Integer.MAX_VALUE ? -1 : minFps;
        System.out.println(TAG + "PHASE " + name + " screen=" + screen
                + " fps_avg=" + avg + " fps_min=" + min
                + " peaks[recorder.recordMenu=" + XutPerf.peakMs("recorder.recordMenu")
                + " recorder.tick=" + XutPerf.peakMs("recorder.tick")
                + " db.upsert=" + XutPerf.peakMs("db.upsert")
                + " db.markDirty=" + XutPerf.peakMs("db.markDirty")
                + " db.flushSync=" + XutPerf.peakMs("db.flushSync")
                + " db.save.async=" + XutPerf.peakMs("db.save.async")
                + " db.save=" + XutPerf.peakMs("db.save")
                + " rescan.opened=" + XutPerf.peakMs("rescan.opened")
                + " rescan.startNearby=" + XutPerf.peakMs("rescan.startNearby")
                + " index.build=" + XutPerf.peakMs("index.build")
                + " screen.render=" + XutPerf.peakMs("screen.render")
                + " recipe.viewer.render=" + XutPerf.peakMs("recipe.viewer.render")
                + " emi.augment=" + XutPerf.peakMs("emi.augment")
                + " emi.refresh=" + XutPerf.peakMs("emi.refresh")
                + " icon.remember=" + XutPerf.peakMs("icon.remember")
                + " stackids.identity=" + XutPerf.peakMs("stackids.identity")
                + " multiblock.resolve=" + XutPerf.peakMs("multiblock.resolve")
                + "] db.records=" + ContainerDatabase.count());
    }

    private static void setScan(Minecraft mc, boolean enabled, boolean autoScan) {
        if (UniTermConfig.store() == null) return;
        UniTermConfig.store().set("scan.enabled", OptionValue.ofBoolean(enabled));
        UniTermConfig.store().set("scan.auto_scan", OptionValue.ofBoolean(autoScan));
    }

    private static String sName(Minecraft mc) {
        return mc.screen == null ? "null" : mc.screen.getClass().getName();
    }

    private static void cleanup(Minecraft mc) {
        try { setScan(mc, origScanEnabled, origAutoScan); } catch (Throwable ignored) {}
        try {
            if (mc != null && mc.getSingleplayerServer() != null && chestPos != null && oldChestState != null) {
                final ServerLevel level = mc.getSingleplayerServer().getLevel(mc.level.dimension());
                if (level != null) level.setBlockAndUpdate(chestPos, oldChestState);
            }
        } catch (Throwable ignored) {}
    }
}
