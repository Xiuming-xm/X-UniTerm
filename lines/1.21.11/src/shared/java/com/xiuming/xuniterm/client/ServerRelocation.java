package com.xiuming.xuniterm.client;

import java.util.ArrayList;
import java.util.List;

import com.xiuming.xuniterm.api.model.ReachPolicy;
import com.xiuming.xuniterm.api.model.RelocationPath;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class ServerRelocation {
    private enum Phase { NONE, OUT, AT_TARGET, RETURN }

    private static Phase phase = Phase.NONE;
    private static Vec3 origin = Vec3.ZERO;
    private static boolean originOnGround = true;
    private static final List<Vec3> outbound = new ArrayList<>();
    private static int outIndex;
    private static int backIndex;
    private static int cooldownTicks;
    private static BlockPos target;
    private static boolean externalChecked;
    private static boolean externalPresent;

    private ServerRelocation() {}

    public static boolean active() { return phase != Phase.NONE; }
    public static boolean atTarget() { return phase == Phase.AT_TARGET; }
    public static boolean suppressing(LocalPlayer player) { return phase != Phase.NONE && player != null; }
    public static int cooldown() { return cooldownTicks; }
    public static BlockPos target() { return target; }
    public static int steps() { return outbound.size(); }

    public static void tick(Minecraft mc) {
        if (cooldownTicks > 0) cooldownTicks--;
        if (phase == Phase.NONE) return;
        final LocalPlayer player = mc == null ? null : mc.player;
        if (player == null || mc.level == null || player.connection == null || !player.isAlive()
                || player.isSpectator() || player.isPassenger()) {

            reset();
            return;
        }
        switch (phase) {
            case OUT -> stepOut(player);
            case RETURN -> stepBack(player);
            default -> {

            }
        }
    }

    public static boolean shouldRelocate(Minecraft mc, BlockPos pos) {
        if (mc == null || mc.player == null || pos == null) return false;
        if (!UniTermConfig.flag("terminal.bypass_mode")) return false;
        final double d = distance(mc, pos);

        if (d <= ReachPolicy.NORMAL_MAX + 1.0e-6) return false;
        return ReachPolicy.isReachable(d, ReachPolicy.BYPASS_MAX, true);
    }

    private static double distance(Minecraft mc, BlockPos pos) {
        final double dx = pos.getX() + 0.5D - mc.player.getX();
        final double dy = pos.getY() + 0.5D - mc.player.getY();
        final double dz = pos.getZ() + 0.5D - mc.player.getZ();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public static boolean begin(Minecraft mc, BlockPos pos) {
        if (mc == null || mc.player == null || mc.level == null || pos == null) return false;
        if (phase != Phase.NONE || cooldownTicks > 0) return false;
        if (externalBusy()) return false;
        final LocalPlayer player = mc.player;
        if (player.connection == null || !player.isAlive() || player.isSpectator() || player.isPassenger()) return false;
        final Vec3 stand = findStandPos(mc.level, player, pos);
        if (stand == null) return false;
        final List<Vec3> path = buildPath(mc.level, player, player.position(), stand);
        if (path == null || path.isEmpty()) return false;
        origin = player.position();
        originOnGround = player.onGround();
        outbound.clear();
        outbound.addAll(path);
        target = pos.immutable();
        outIndex = 0;
        backIndex = -1;
        phase = Phase.OUT;
        stepOut(player);
        return phase != Phase.NONE;
    }

    public static void beginReturn(Minecraft mc) {
        if (phase == Phase.NONE) return;
        if (phase == Phase.RETURN) return;
        if (mc == null || mc.player == null || mc.player.connection == null) {
            reset();
            return;
        }
        phase = Phase.RETURN;
        backIndex = Math.min(outbound.size() - 2, Math.max(-1, outIndex - 2));
        stepBack(mc.player);
    }

    public static void reset() {
        phase = Phase.NONE;
        origin = Vec3.ZERO;
        originOnGround = true;
        outbound.clear();
        outIndex = 0;
        backIndex = -1;
        target = null;
    }

    public static void clear() {
        reset();
        cooldownTicks = 0;
    }

    private static void stepOut(LocalPlayer player) {
        if (outIndex >= outbound.size()) {
            phase = Phase.AT_TARGET;
            return;
        }
        final Vec3 next = outbound.get(outIndex++);
        send(player, next, true);
        if (outIndex >= outbound.size()) phase = Phase.AT_TARGET;
    }

    private static void stepBack(LocalPlayer player) {
        if (backIndex >= 0) {
            send(player, outbound.get(backIndex--), true);
            return;
        }
        send(player, origin, originOnGround);
        reset();
        cooldownTicks = Math.max(0, UniTermConfig.intVal("terminal.bypass_cooldown_ticks"));
    }

    private static void send(LocalPlayer player, Vec3 pos, boolean onGround) {
        player.connection.send(new ServerboundMovePlayerPacket.PosRot(pos.x, pos.y, pos.z,
                player.getYRot(), player.getXRot(), onGround, false));
    }

    private static boolean externalBusy() {
        try {
            if (!externalChecked) {
                externalChecked = true;
                Class.forName("com.xiuming.xtfctools.feature.RemotePickup");
                externalPresent = true;
            }
            if (!externalPresent) return false;
            final Class<?> c = Class.forName("com.xiuming.xtfctools.feature.RemotePickup");
            final java.lang.reflect.Method m = c.getMethod("isActive");
            return Boolean.TRUE.equals(m.invoke(null));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Vec3 findStandPos(ClientLevel level, LocalPlayer player, BlockPos pos) {
        final double cx = pos.getX() + 0.5D;
        final double cy = pos.getY() + 0.5D;
        final double cz = pos.getZ() + 0.5D;
        Vec3 best = null;
        double bestDist = Double.MAX_VALUE;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                for (int dy = 0; dy >= -2; dy--) {
                    final BlockPos stand = pos.offset(dx, dy, dz);
                    if (stand.equals(pos)) continue;
                    final BlockPos below = stand.below();
                    if (level.getBlockState(below).getCollisionShape(level, below).isEmpty()) continue;
                    final Vec3 feet = new Vec3(stand.getX() + 0.5D, stand.getY(), stand.getZ() + 0.5D);
                    final double d = Math.sqrt(Math.pow(feet.x - cx, 2) + Math.pow(feet.y + 0.9D - cy, 2)
                            + Math.pow(feet.z - cz, 2));
                    if (d > 4.4D || d >= bestDist) continue;
                    if (isHazardAt(level, feet) || !isFree(level, player, feet)) continue;
                    best = feet;
                    bestDist = d;
                }
            }
        }
        return best;
    }

    private static boolean isFree(ClientLevel level, LocalPlayer player, Vec3 pos) {
        final double half = player.getBbWidth() / 2.0D;
        final double height = player.getBbHeight();
        final AABB box = new AABB(pos.x - half, pos.y, pos.z - half,
                pos.x + half, pos.y + height, pos.z + half);
        return level.noCollision(player, box);
    }

    private static boolean isHazardAt(ClientLevel level, Vec3 pos) {
        return isHazardBlock(level.getBlockState(BlockPos.containing(pos)))
                || isHazardBlock(level.getBlockState(BlockPos.containing(pos).below()));
    }

    private static boolean isHazardBlock(BlockState state) {
        if (state.getFluidState().is(FluidTags.LAVA)) return true;
        return state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.CACTUS)
                || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.SWEET_BERRY_BUSH)
                || state.is(Blocks.POWDER_SNOW);
    }

    private static final double STEP = 4.0D;

    public static List<Vec3> buildPath(ClientLevel level, LocalPlayer player, Vec3 from, Vec3 to) {
        final List<Vec3> direct = new ArrayList<>();
        if (appendSegment(level, player, direct, from, to)) return direct;
        final double baseTop = Math.max(from.y, to.y);
        for (int lift = 1; lift <= 8; lift++) {
            final double top = baseTop + lift;
            final List<Vec3> route = new ArrayList<>();
            final Vec3 up = new Vec3(from.x, top, from.z);
            final Vec3 across = new Vec3(to.x, top, to.z);
            if (appendSegment(level, player, route, from, up)
                    && appendSegment(level, player, route, up, across)
                    && appendSegment(level, player, route, across, to)) return route;
        }
        return null;
    }

    private static boolean appendSegment(ClientLevel level, LocalPlayer player, List<Vec3> out, Vec3 a, Vec3 b) {
        final double distance = a.distanceTo(b);
        if (distance < 1.0e-6D) return true;
        final int steps = (int) Math.ceil(distance / STEP);
        for (int i = 1; i <= steps; i++) {
            final double t = (double) i / (double) steps;
            final Vec3 point = new Vec3(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t);
            if (!isFree(level, player, point) || isHazardAt(level, point)) return false;
            out.add(point);
        }

        final RelocationPath.Point p0 = new RelocationPath.Point(a.x, a.y, a.z);
        final RelocationPath.Point p1 = new RelocationPath.Point(b.x, b.y, b.z);
        return RelocationPath.plan(p0, p1, STEP).size() == steps;
    }
}
