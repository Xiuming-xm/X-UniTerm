package com.xiuming.xuniterm.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

public final class InteractionEngine {
    public interface Callback {
        void onDone(boolean success, String reason, int moved);
    }

    public interface Task {
        default void onReady(Session s) {}

        default void onTick(Session s) {}

        default void onClosed(Session s, boolean success, String reason) {}

        default boolean flushCursor(Session s) { return false; }
    }

    public static final class Request {
        final BlockPos target;
        final Runnable opener;
        final Task task;
        final Callback callback;
        final boolean visible;
        final Screen host;
        final boolean record;
        final boolean keepMenu;

        public Request(BlockPos target, Runnable opener, Task task, Callback callback) {
            this(target, opener, task, callback, false, null);
        }

        public Request(BlockPos target, Runnable opener, Task task, Callback callback, boolean visible, Screen host) {
            this(target, opener, task, callback, visible, host, true, false);
        }

        public Request(BlockPos target, Runnable opener, Task task, Callback callback, boolean visible, Screen host, boolean record) {
            this(target, opener, task, callback, visible, host, record, false);
        }

        public Request(BlockPos target, Runnable opener, Task task, Callback callback, boolean visible, Screen host, boolean record, boolean keepMenu) {
            this.target = target;
            this.opener = opener;
            this.task = task == null ? new Task() {} : task;
            this.callback = callback;
            this.visible = visible;
            this.host = host;
            this.record = record;
            this.keepMenu = keepMenu;
        }
    }

    public static final class Session {
        private final Minecraft mc;
        private final AbstractContainerMenu menu;
        private final Task task;
        private final BlockPos target;
        private final int sessionId;
        private final int startedTick;
        private boolean finishing;
        private boolean success;
        private String reason = "";
        private int moved;
        private boolean returnCursor;

        private Session(Minecraft mc, AbstractContainerMenu menu, Task task, BlockPos target, int sessionId, int startedTick) {
            this.mc = mc;
            this.menu = menu;
            this.task = task;
            this.target = target;
            this.sessionId = sessionId;
            this.startedTick = startedTick;
        }

        public Minecraft mc() { return mc; }
        public LocalPlayer player() { return mc.player; }
        public AbstractContainerMenu menu() { return menu; }
        public BlockPos target() { return target; }
        public int sessionId() { return sessionId; }
        public int ticks() { return Math.max(0, ticksThisSession); }
        public int serverSyncs() { return serverSyncs; }
        public boolean contentSeen() { return contentSeen; }
        public boolean isFinishing() { return finishing; }
        public boolean success() { return success; }
        public String reason() { return reason; }
        public void returnCursor() { this.returnCursor = true; }
        boolean wantsReturnCursor() { return this.returnCursor; }
        public int moved() { return moved; }

        public int slotForInv(int invIndex) {
            return MenuSlots.menuSlotForInv(menu, invIndex);
        }

        public ItemStack invStack(int invIndex) {
            final int slot = slotForInv(invIndex);
            return slot < 0 || slot >= menu.slots.size() ? ItemStack.EMPTY : menu.slots.get(slot).getItem();
        }

        public boolean clickSlot(int slot, int button) {
            if (menu == null || mc.player == null || mc.player.containerMenu != menu
                    || slot < 0 || slot >= menu.slots.size()) return false;
            try {
                mc.gameMode.handleInventoryMouseClick(menu.containerId, slot, button, ClickType.PICKUP, mc.player);
                return true;
            } catch (Throwable t) {
                XutLog.warn("click slot failed: " + t);
                return false;
            }
        }

        public boolean clickInv(int invIndex, int button) {
            final int slot = slotForInv(invIndex);
            return slot >= 0 && clickSlot(slot, button);
        }

        public boolean cursorEmpty() {
            return menu == null || menu.getCarried().isEmpty();
        }

        public void complete(boolean ok, String why) {
            complete(ok, why, 0);
        }

        public void complete(boolean ok, String why, int movedCount) {
            if (finishing) return;
            finishing = true;
            success = ok;
            reason = why == null ? "" : why;
            moved = movedCount;
        }

        public void fail(String why) {
            complete(false, why, 0);
        }
    }

    private static final int OPEN_TIMEOUT_TICKS = 40;
    private static final int REUSE_IDLE_TICKS = 30;
    private static final int LATE_SUPPRESS_TICKS = 20;
    private static final int MAX_CURSOR_FLUSH_CLICKS = 12;

    private static final Deque<Request> queue = new ArrayDeque<>();
    private static Request current;
    private static Session session;
    private static AbstractContainerMenu menu;
    private static boolean opening;
    private static boolean openerSent;
    private static int openDelay;
    private static int openingTicks;
    private static int readyTicks;
    private static boolean contentSeen;
    private static int serverSyncs;
    private static int lateSuppress;
    private static int ticksThisSession;
    private static int sessionSeq;

    public static int sessionCount() { return sessionSeq; }
    private static boolean usedStealth;
    private static boolean stuck;
    private static int stuckTicks;
    private static boolean relocating;
    private static boolean inputLocked;
    private static AbstractContainerMenu reusableMenu;
    private static BlockPos reusableTarget;
    private static int reusableIdleTicks;

    private InteractionEngine() {}

    public static boolean isBusy() {
        return current != null || !queue.isEmpty() || ServerRelocation.active()
                || CarryHandoff.hasPendingRestore();
    }

    public static String testDiag() {
        final String cur = current == null ? "none" : (current.task.getClass().getName() + " @ " + current.target + " opening=" + opening
                + " openerSent=" + openerSent + " openingTicks=" + openingTicks
                + " readyTicks=" + readyTicks + " contentSeen=" + contentSeen);
        final String sess = session == null ? "none" : ("ticks=" + session.ticks()
                + " syncs=" + session.serverSyncs() + " finishing=" + session.isFinishing()
                + " success=" + session.success() + " reason=" + session.reason()
                + " carried=" + (menu == null ? "null" : menu.getCarried()));
        return "current=" + cur + " session=" + sess + " stuck=" + stuck + " stuckTicks=" + stuckTicks
                + " queue=" + queue.size() + " carryRestore=" + CarryHandoff.hasPendingRestore()
                + " relocating=" + relocating;
    }

    public static boolean usedStealth() {
        return usedStealth;
    }

    public static boolean clickActiveSessionSlot(int slot, int button) {
        final Minecraft mc = Minecraft.getInstance();
        if (session == null || menu == null || mc == null || mc.player == null
                || mc.player.containerMenu != menu || slot < 0 || slot >= menu.slots.size()) return false;
        return session.clickSlot(slot, button);
    }

    private static boolean releaseReusable(Minecraft mc, boolean sendClose) {
        if (reusableMenu == null) return true;
        final AbstractContainerMenu old = reusableMenu;
        reusableMenu = null;
        reusableTarget = null;
        reusableIdleTicks = 0;
        if (sendClose && mc != null && mc.player != null && mc.player.containerMenu == old) {

            if (!old.getCarried().isEmpty()) {
                boolean staged = false;
                try {
                    staged = CarryHandoff.stageCursor(mc, old);
                } catch (Throwable t) {
                    XutLog.warn("reusable cursor handoff stage failed: " + t);
                }
                if (!staged) {

                    reusableMenu = old;
                    reusableIdleTicks = REUSE_IDLE_TICKS - 10;
                    return false;
                }
                CarryHandoff.afterSessionClosed();
            }
            closeMenu(mc, old);
        }
        return true;
    }

    public static void markTerminalOpened() {
        usedStealth = false;
    }

    public static boolean submit(Request request) {
        if (request == null) return false;
        queue.addLast(request);
        return true;
    }

    public static boolean shouldSuppress() {
        return current != null && ((opening && !current.visible) || lateSuppress > 0);
    }

    public static void clearPinned() {
        CraftGridModel.clearAll();
    }

    public static boolean visibleOpening() {
        return current != null && current.visible && opening;
    }

    public static void onVisibleOpen(Minecraft mc) {
        if (current == null || !current.visible) return;
        if (mc == null || mc.player == null) {
            failRequest("open_invalid");
            return;
        }
        if (!opening) return;
        final AbstractContainerMenu m = mc.player.containerMenu;
        if (m == null) {
            failRequest("menu_null");
            return;
        }
        releaseReusable(mc, false);
        menu = m;
        opening = false;
        openerSent = false;
        openDelay = 0;
        openingTicks = 0;
        readyTicks = 0;
        contentSeen = false;
        serverSyncs = 0;
        ticksThisSession = 0;
        usedStealth = true;
    }

    public static void releaseReusableMenu(Minecraft mc) {
        releaseReusable(mc, true);
    }

    public static void setInputLocked(boolean locked) {
        inputLocked = locked;
    }

    public static boolean inputLocked() {
        return inputLocked || (current != null && current.visible);
    }

    public static void onOpenScreen(MenuType<?> type, int containerId, Minecraft mc) {
        if (mc == null || mc.player == null || type == null) {
            failRequest("open_invalid");
            return;
        }
        if (current != null && opening) {
            try {
                final AbstractContainerMenu created = type.create(containerId, mc.player.getInventory());
                if (created == null) {
                    lateSuppress = LATE_SUPPRESS_TICKS;
                    failRequest("menu_null");
                    return;
                }
                releaseReusable(mc, false);
                mc.player.containerMenu = created;
                menu = created;
                opening = false;
                openerSent = false;
                openDelay = 0;
                        openingTicks = 0;
                readyTicks = 0;
                contentSeen = false;
                serverSyncs = 0;
                ticksThisSession = 0;
                usedStealth = true;
                return;
            } catch (Throwable t) {
                lateSuppress = LATE_SUPPRESS_TICKS;
                failRequest("menu_create_failed");
                return;
            }
        }

        lateSuppress = LATE_SUPPRESS_TICKS;
        if (mc.player != null && mc.player.connection != null) {
            try {
                mc.player.connection.send(new ServerboundContainerClosePacket(containerId));
            } catch (Throwable ignored) {

            }
        }
        if (mc.player != null) {
            mc.player.containerMenu = mc.player.inventoryMenu;
        }
        if (current != null && !opening) {
            failRequest("unexpected_open");
        }
    }

    public static void onServerContent(Minecraft mc) {
        if (mc == null || mc.player == null || current == null || menu == null) return;
        if (mc.player.containerMenu == menu) {
            contentSeen = true;
            serverSyncs++;
        }
    }

    public static void onServerSlot(Minecraft mc) {
        if (mc == null || mc.player == null || current == null || menu == null) return;
        if (mc.player.containerMenu == menu) {
            contentSeen = true;
            serverSyncs++;
        }
    }

    public static void tick(Minecraft mc) {
        if (lateSuppress > 0) lateSuppress--;
        if (reusableMenu != null) {
            if (mc == null || mc.player == null || mc.level == null
                    || mc.player.containerMenu != reusableMenu
                    || (reusableTarget != null && !mc.level.isLoaded(reusableTarget))) {
                releaseReusable(mc, false);
            } else if (current == null && !CarryHandoff.hasPendingRestore() && !ServerRelocation.active()) {
                if (++reusableIdleTicks >= REUSE_IDLE_TICKS) {
                    releaseReusable(mc, true);
                    CarryHandoff.afterSessionClosed();
                }
            } else {
                reusableIdleTicks = 0;
            }
        }
        if (ServerRelocation.active() && (current == null || relocating)) {
            ServerRelocation.tick(mc);
        }
        if (relocating && current != null) {
            if (ServerRelocation.atTarget()) {
                relocating = false;
                beginOpen(mc);
            } else if (!ServerRelocation.active()) {
                relocating = false;
                failRequest("relocation_failed");
            }
            return;
        }
        if (stuck) {
            tryFlushStuck(mc);
            return;
        }
        if (current == null && CarryHandoff.hasPendingRestore() && !ServerRelocation.active()) {
            if (!CarryHandoff.tick(mc)) return;
        }
        if (current == null) {
            startNext(mc);
            if (current == null) return;
        }
        if (mc == null || mc.player == null || mc.level == null) {
            failRequest("player_gone");
            return;
        }
        ticksThisSession++;
        if (opening) {
            openingTicks++;
            if (openDelay > 0) {
                openDelay--;
                return;
            }
            if (!openerSent) {
                openerSent = true;
                try {
                    current.opener.run();
                } catch (Throwable t) {
                    lateSuppress = LATE_SUPPRESS_TICKS;
                    failRequest("open_exception");
                }
                return;
            }
            if (openingTicks > OPEN_TIMEOUT_TICKS) {
                lateSuppress = LATE_SUPPRESS_TICKS;
                failRequest("open_timeout");
            }
            return;
        }
        if (menu == null || mc.player.containerMenu != menu) {
            failRequest("menu_lost");
            return;
        }
        if (session == null) {
            readyTicks++;
            if (readyTicks < 2 || (!contentSeen && readyTicks < 4)) return;
            session = new Session(mc, menu, current.task, current.target, ++sessionSeq, ticksThisSession);
            if (current.record) ContainerRecorder.recordSessionMenu(mc, menu, current.target);
            try {
                current.task.onReady(session);
            } catch (Throwable t) {
                XutLog.warn("task onReady failed: " + t);
                session.fail("task_error");
            }
            if (session.finishing) {
                finishSession(mc);
                return;
            }
        }
        try {
            current.task.onTick(session);
        } catch (Throwable t) {
            XutLog.warn("task onTick failed: " + t);
            session.fail("task_error");
        }
        if (session.finishing) finishSession(mc);
    }

    private static void startNext(Minecraft mc) {
        if (current != null || queue.isEmpty() || lateSuppress > 0 || ServerRelocation.active()) return;
        current = queue.pollFirst();
        if (current == null) return;
        if (mc == null || mc.player == null || mc.level == null) {
            failRequest("player_gone");
            return;
        }
        session = null;
        menu = null;
        opening = false;
        openerSent = false;
        openDelay = 0;
        openingTicks = 0;
        readyTicks = 0;
        contentSeen = false;
        serverSyncs = 0;
        ticksThisSession = 0;
        stuck = false;
        stuckTicks = 0;

        if (current.opener != null && current.target != null
                && reusableMenu != null && mc.player.containerMenu == reusableMenu
                && current.target.equals(reusableTarget)
                && !CarryHandoff.hasPendingRestore()) {
            menu = reusableMenu;
            contentSeen = true;

            readyTicks = 2;
            reusableIdleTicks = 0;
            return;
        }

        if (reusableMenu != null && !releaseReusable(mc, true)) {
            failRequest("no_space");
            return;
        }
        if (current.opener == null) {
            menu = mc.player.containerMenu;
            if (menu == null) {
                failRequest("menu_null");
                return;
            }

            if (menu != mc.player.inventoryMenu) {
                failRequest("menu_lost");
                return;
            }
            contentSeen = true;
            readyTicks = 0;
            return;
        }
        if (current.target != null && ServerRelocation.shouldRelocate(mc, current.target)) {
            if (!ServerRelocation.begin(mc, current.target)) {
                failRequest("relocation_failed");
                return;
            }
            relocating = true;
            return;
        }
        beginOpen(mc);
    }

    private static void beginOpen(Minecraft mc) {
        if (current == null) return;
        if (!CarryHandoff.beforeOpen(mc)) {
            failRequest("no_space");
            return;
        }
        opening = true;
        openerSent = false;
        openDelay = CarryHandoff.parkedThisSession() ? 2 : 0;
    }

    private static void finishSession(Minecraft mc) {
        if (session == null) return;
        final boolean success = session.success;
        final String reason = session.reason;
        final int moved = session.moved;

        final boolean realInventoryMenu = mc != null && mc.player != null && menu == mc.player.inventoryMenu;
        if (menu != null && !menu.getCarried().isEmpty() && !realInventoryMenu) {
            final boolean deliver = session.wantsReturnCursor()
                    || (CarryHandoff.parkedConsumed() && !menu.getCarried().isEmpty());
            boolean staged = false;
            if (deliver) {
                try {
                    staged = CarryHandoff.stageCursor(session);
                } catch (Throwable t) {
                    XutLog.warn("cursor handoff stage failed: " + t);
                }
            }
            if (!staged) {
                try {
                    if (!current.task.flushCursor(session)) {
                        genericFlushCursor(session);
                    } else if (!menu.getCarried().isEmpty()) {
                        genericFlushCursor(session);
                    }
                } catch (Throwable t) {
                    XutLog.warn("cursor flush failed: " + t);
                }
            }
            if (!menu.getCarried().isEmpty()) {
                stuck = true;
                XutLog.warn("stealth session cursor stuck; keeping session open instead of closing");
                return;
            }
        }

        final Request finishedRequest = current;
        if (CarryHandoff.parkedConsumed() && menu != null && menu.getCarried().isEmpty()
                && !CarryHandoff.hasPendingDelivery() && !CarryHandoff.hasPendingRestore()) {

            CarryHandoff.settleConsumed();
        }
        final boolean keep = mc != null && mc.player != null
                && finishedRequest.opener != null && !finishedRequest.visible
                && finishedRequest.target != null && menu != null
                && menu != mc.player.inventoryMenu && mc.player.containerMenu == menu
                && !stuck && menu.getCarried().isEmpty()
                && !CarryHandoff.parkedThisSession()
                && !CarryHandoff.hasPendingDelivery()
                && !CarryHandoff.hasPendingRestore() && !ServerRelocation.active();
        if (keep) {
            reusableMenu = menu;
            reusableTarget = finishedRequest.target;
            reusableIdleTicks = 0;
        } else {
            closeMenu(mc, menu);
            CarryHandoff.afterSessionClosed();
        }
        restoreHost(mc, finishedRequest);
        final Task task = finishedRequest.task;
        final Callback callback = finishedRequest.callback;
        final Session finished = session;
        current = null;
        session = null;
        menu = null;
        opening = false;
        readyTicks = 0;
        try {
            task.onClosed(finished, success, reason);
        } catch (Throwable t) {
            XutLog.warn("task onClosed failed: " + t);
        }
        if (ServerRelocation.active() && current == null) {
            ServerRelocation.beginReturn(mc);
        }
        if (callback != null) {
            try {
                callback.onDone(success, reason, moved);
            } catch (Throwable t) {
                XutLog.warn("callback failed: " + t);
            }
        }
    }

    private static void restoreHost(Minecraft mc, Request req) {
        if (req == null || !req.visible) return;
        try {
            if (mc != null && mc.screen != req.host) mc.setScreen(req.host);
        } catch (Throwable t) {
            XutLog.warn("restore visible host failed: " + t);
        }
    }

    private static void failRequest(String reason) {
        if (current == null) return;
        final Request req = current;
        final Session old = session;
        final boolean wasRelocating = relocating;
        relocating = false;
        if (menu != null && !menu.getCarried().isEmpty() && old != null) {
            boolean staged = false;
            if (menu != mcInstanceInventoryMenu()) {
                try {
                    staged = CarryHandoff.stageCursor(old);
                } catch (Throwable ignored) {

                }
            }
            if (!staged) {
                try {
                    if (!req.task.flushCursor(old)) genericFlushCursor(old);
                    if (!menu.getCarried().isEmpty()) genericFlushCursor(old);
                } catch (Throwable t) {
                    XutLog.warn("failure cursor flush failed: " + t);
                }
            }
        }
        if (menu != null && menu != mcInstanceInventoryMenu()) {
            closeMenu(Minecraft.getInstance(), menu);
        }
        releaseReusable(Minecraft.getInstance(), true);
        CarryHandoff.afterSessionClosed();
        restoreHost(Minecraft.getInstance(), req);
        current = null;
        session = null;
        menu = null;
        opening = false;
        openerSent = false;
        openDelay = 0;
        if (ServerRelocation.active()) ServerRelocation.beginReturn(Minecraft.getInstance());
        try {
            if (old != null) req.task.onClosed(old, false, reason);
        } catch (Throwable ignored) {

        }
        if (req.callback != null) {
            try {
                req.callback.onDone(false, reason == null ? "" : reason, 0);
            } catch (Throwable ignored) {

            }
        }
    }

    private static AbstractContainerMenu mcInstanceInventoryMenu() {
        final Minecraft mc = Minecraft.getInstance();
        return mc == null || mc.player == null ? null : mc.player.inventoryMenu;
    }

    private static void genericFlushCursor(Session s) {
        final AbstractContainerMenu m = s.menu();
        if (m == null) return;
        final LocalPlayer p = s.player();
        for (int attempt = 0; attempt < MAX_CURSOR_FLUSH_CLICKS && !m.getCarried().isEmpty(); attempt++) {
            final ItemStack carried = m.getCarried();
            final String key = StackIds.identityKey(carried);
            int target = -1;
            for (int inv = 0; inv < 36; inv++) {
                final int slot = MenuSlots.menuSlotForInv(m, inv);
                if (slot < 0) continue;
                final ItemStack stack = m.slots.get(slot).getItem();
                if (stack.isEmpty()) {
                    target = slot;
                    break;
                }
                if (StackIds.identityKey(stack).equals(key) && stack.getCount() + carried.getCount() <= stack.getMaxStackSize()) {
                    target = slot;
                    break;
                }
            }
            if (target < 0) break;
            if (!s.clickSlot(target, 0)) break;
            if (m.getCarried().getCount() >= carried.getCount() && !m.getCarried().isEmpty()) break;
        }
    }

    private static void tryFlushStuck(Minecraft mc) {
        if (session == null || menu == null) {
            stuck = false;
            stuckTicks = 0;
            return;
        }
        genericFlushCursor(session);
        if (menu.getCarried().isEmpty()) {
            stuck = false;
            stuckTicks = 0;
            finishSession(mc);
            return;
        }

        if (++stuckTicks > 60) {
            XutLog.warn("stealth session cursor stuck timeout (" + (current == null ? "" : current.target)
                    + "); forcing close to restore responsiveness");
            stuck = false;
            stuckTicks = 0;
            failRequest("cursor_stuck");
        }
    }

    private static void closeMenu(Minecraft mc, AbstractContainerMenu m) {
        if (mc == null || mc.player == null || m == null) return;
        if (m == mc.player.inventoryMenu) return;
        try {
            if (mc.player.connection != null && mc.player.containerMenu == m) {
                mc.player.connection.send(new ServerboundContainerClosePacket(m.containerId));
            }
        } catch (Throwable t) {
            XutLog.warn("close packet failed: " + t);
        }
        mc.player.containerMenu = mc.player.inventoryMenu;
    }

    public static void cancelAll() {
        stuck = false;
        stuckTicks = 0;
        if (current != null) {
            if (session != null && menu != null && !menu.getCarried().isEmpty()) {
                boolean staged = false;
                if (menu != mcInstanceInventoryMenu()) {
                    try {
                        staged = CarryHandoff.stageCursor(session);
                    } catch (Throwable ignored) {

                    }
                }
                if (!staged) {
                    try {
                        if (!current.task.flushCursor(session)) genericFlushCursor(session);
                        if (!menu.getCarried().isEmpty()) genericFlushCursor(session);
                    } catch (Throwable ignored) {

                    }
                }
            }
            final Request req = current;
            final Session old = session;
            if (menu != null) closeMenu(Minecraft.getInstance(), menu);
            releaseReusable(Minecraft.getInstance(), true);
            CarryHandoff.afterSessionClosed();
            current = null;
            session = null;
            menu = null;
            opening = false;
            openerSent = false;
            openDelay = 0;
            restoreHost(Minecraft.getInstance(), req);
            if (old != null) {
                try { req.task.onClosed(old, false, "cancelled"); } catch (Throwable ignored) {  }
            }
            if (req.callback != null) {
                try { req.callback.onDone(false, "cancelled", 0); } catch (Throwable ignored) {  }
            }
        }
        final List<Request> rest = new ArrayList<>(queue);
        queue.clear();
        for (Request r : rest) {
            if (r.callback != null) {
                try { r.callback.onDone(false, "cancelled", 0); } catch (Throwable ignored) {  }
            }
        }
        lateSuppress = 0;
        relocating = false;
        if (ServerRelocation.active()) ServerRelocation.beginReturn(Minecraft.getInstance());
    }

    public static boolean contentSeenNow() {
        return contentSeen;
    }
}
