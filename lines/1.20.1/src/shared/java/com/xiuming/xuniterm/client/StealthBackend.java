package com.xiuming.xuniterm.client;

import java.util.List;

import com.xiuming.xuniterm.api.model.ReachPolicy;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class StealthBackend {
    public interface Callback {
        void onDone(boolean success, String reason, int taken);
    }

    private StealthBackend() {}

    public static boolean isBusy() { return InteractionEngine.isBusy(); }
    public static boolean usedStealth() { return InteractionEngine.usedStealth(); }
    public static void markTerminalOpened() { InteractionEngine.markTerminalOpened(); }

    public static boolean take(ContainerRecord rec, int slot, String identityKey, String itemId, boolean halfAmount, Callback cb) {
        if (InteractionEngine.isBusy()) return false;
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null || rec == null) return false;
        final BlockPos pos = new BlockPos(rec.x, rec.y, rec.z);
        final double distance = Math.sqrt(Math.pow(rec.x + 0.5D - mc.player.getX(), 2)
                + Math.pow(rec.y + 0.5D - mc.player.getY(), 2)
                + Math.pow(rec.z + 0.5D - mc.player.getZ(), 2));
        if (!ReachPolicy.isReachable(distance, UniTermConfig.dbl("terminal.interact_range"), UniTermConfig.flag("terminal.bypass_mode"))) {
            if (cb != null) cb.onDone(false, "out_of_range", 0);
            return false;
        }
        final BlockPos immutable = pos.immutable();
        final TakeTask task = new TakeTask(slot, identityKey == null ? "" : identityKey, itemId == null ? "" : itemId, halfAmount, rec);
        final InteractionEngine.Request request = new InteractionEngine.Request(immutable, blockUseOpener(immutable), task, (success, reason, moved) -> {
            if (cb != null) cb.onDone(success, reason, moved);
        });
        return InteractionEngine.submit(request);
    }

    public static Runnable blockUseOpener(BlockPos pos) {
        return () -> {
            final Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.player == null || mc.gameMode == null) return;
            final BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);

            try {
                ClientHooks.get().sendUseBlock(mc.player, InteractionHand.MAIN_HAND, hit);
            } catch (Throwable t) {
                XutLog.warn("use block packet failed: " + t);
            }
        };
    }

    public static boolean openSession(ContainerRecord rec, InteractionEngine.Task task, InteractionEngine.Callback cb) {
        if (InteractionEngine.isBusy() || rec == null) return false;
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) return false;
        final BlockPos pos = new BlockPos(rec.x, rec.y, rec.z);
        final double distance = Math.sqrt(Math.pow(rec.x + 0.5D - mc.player.getX(), 2)
                + Math.pow(rec.y + 0.5D - mc.player.getY(), 2)
                + Math.pow(rec.z + 0.5D - mc.player.getZ(), 2));
        if (!ReachPolicy.isReachable(distance, UniTermConfig.dbl("terminal.interact_range"), UniTermConfig.flag("terminal.bypass_mode"))) {
            return false;
        }
        return InteractionEngine.submit(new InteractionEngine.Request(pos.immutable(), blockUseOpener(pos), task, cb));
    }

    public static boolean shouldSuppress() { return InteractionEngine.shouldSuppress(); }

    public static void onOpenScreen(MenuType<?> type, int containerId, Minecraft mc) {
        InteractionEngine.onOpenScreen(type, containerId, mc);
    }

    public static boolean visibleOpening() { return InteractionEngine.visibleOpening(); }

    public static void onVisibleOpen(Minecraft mc) { InteractionEngine.onVisibleOpen(mc); }

    public static void tick(Minecraft mc) {
        InteractionEngine.tick(mc);
    }

    public static void cancel() {
        InteractionEngine.cancelAll();
    }

    private static final class TakeTask implements InteractionEngine.Task {
        private final int preferredSlot;
        private final String identityKey;
        private final String itemId;
        private final boolean half;
        private final ContainerRecord record;

        TakeTask(int preferredSlot, String identityKey, String itemId, boolean half, ContainerRecord record) {
            this.preferredSlot = preferredSlot;
            this.identityKey = identityKey;
            this.itemId = itemId;
            this.half = half;
            this.record = record;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            final List<Integer> dsts = MenuSlots.storageSlots(mc, menu);
            if (dsts.isEmpty()) {
                s.fail("menu_too_small");
                return;
            }
            int source = -1;
            if (preferredSlot >= 0 && dsts.contains(preferredSlot)) {
                final ItemStack st = menu.slots.get(preferredSlot).getItem();
                if (!st.isEmpty() && StackIds.identityKey(st).equals(identityKey)) source = preferredSlot;
            }
            if (source < 0) {
                for (int i : dsts) {
                    final ItemStack st = menu.slots.get(i).getItem();
                    if (!st.isEmpty() && StackIds.identityKey(st).equals(identityKey)) {
                        source = i;
                        break;
                    }
                }
            }
            if (source < 0) {
                s.fail("item_missing");
                return;
            }
            final ItemStack src = menu.slots.get(source).getItem();
            final int want = half ? (src.getCount() + 1) / 2 : src.getCount();
            int target = -1;
            for (int inv = 9; inv <= 35; inv++) {
                final int slot = s.slotForInv(inv);
                if (slot < 0) continue;
                final ItemStack st = menu.slots.get(slot).getItem();
                if (st.isEmpty()) { target = slot; break; }
                if (StackIds.identityKey(st).equals(identityKey) && st.getCount() + want <= st.getMaxStackSize()) {
                    target = slot;
                    break;
                }
            }
            if (target < 0) {
                for (int inv = 0; inv <= 8; inv++) {
                        final int slot = s.slotForInv(inv);
                    if (slot < 0) continue;
                    final ItemStack st = menu.slots.get(slot).getItem();
                    if (st.isEmpty()) { target = slot; break; }
                    if (StackIds.identityKey(st).equals(identityKey) && st.getCount() + want <= st.getMaxStackSize()) {
                        target = slot;
                        break;
                    }
                }
            }
            if (target < 0) {
                s.fail("no_space");
                return;
            }
            if (!s.clickSlot(source, half ? 1 : 0)) {
                s.fail("click_failed");
                return;
            }
            if (menu.getCarried().isEmpty()) {
                s.fail("click_failed");
                return;
            }
            s.clickSlot(target, 0);
            if (!menu.getCarried().isEmpty()) {
                s.clickSlot(source, 0);
                s.fail("cursor_left");
                return;
            }
            ContainerDatabase.applyTake(record.x, record.y, record.z, identityKey, want);
            RecentUseStore.touch(itemId);
            s.complete(true, "", want);
        }
    }
}
