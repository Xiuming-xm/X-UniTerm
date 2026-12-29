package com.xiuming.xuniterm.client;

import java.lang.reflect.Field;

import com.xiuming.xuniterm.api.screen.ScreenPolicy;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

public final class MiniTerminalOverlay {
    private static UniTermScreen panel;
    private static Screen host;
    private static boolean collapsed = true;
    private static boolean mouseCaptured;
    private static Screen suppressed;
    private static Screen lastSeen;
    private static Screen modalHost;
    private static boolean modalPending;
    private static boolean entryDragging;
    private static boolean entryMoved;
    private static int entryGrabX;
    private static int entryGrabY;
    private static double entryPressX;
    private static double entryPressY;
    private static int entryX;
    private static int entryY;
    private static boolean entryPositionValid;
    private static long lastBlockedNoticeMs;

    private MiniTerminalOverlay() {}

    public static UniTermScreen activePanel() {
        return panel;
    }

    public static void toggle() {
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || !testEnabled()) return;
        if (mc.screen instanceof UniTermScreen screen && screen.isMini()) { screen.onClose(); return; }
        if (mc.screen instanceof UniTermScreen) return;
        if (mc.screen instanceof AbstractContainerScreen<?> container) {
            if (host == container && panel != null) {
                if (collapsed) expandOverlay();
                else collapseOverlay();
            } else {
                attachToHost(mc, container, true);
            }
            return;
        }

        UniTermScreen.openMini(mc);
    }

    public static void markClosed(Minecraft mc) {
        final Screen underlying = ScreenRestorer.underlying();
        suppressed = underlying != null ? underlying : (mc == null ? null : mc.screen);
    }

    public static void tick(Minecraft mc) {
        if (mc == null) return;
        if (!testEnabled()) {
            detachPanel(true);
            lastSeen = null;
            suppressed = null;
            modalHost = null;
            modalPending = false;
            return;
        }
        final Screen current = mc.screen;
        if (modalPending) {
            if (current == modalHost) {
                modalPending = false;
                modalHost = null;
                lastSeen = current;
                if (panel != null && current instanceof AbstractContainerScreen<?> container) {

                    host = container;
                    collapsed = false;
                    panel.attachOverlay(mc, container);
                    panel.focusSearchIfWanted();
                    syncSearchFocus(panel);
                } else {
                    attachToHost(mc, (AbstractContainerScreen<?>) current, true);
                }
            } else {
                lastSeen = current;
                if (current == null) {

                    detachPanel(true);
                    modalPending = false;
                    modalHost = null;
                }
            }
            return;
        }
        if (current != lastSeen) {
            detachPanel(true);
            lastSeen = current;
            suppressed = null;
            if (current instanceof AbstractContainerScreen<?> container && allowed(container)) {
                attachToHost(mc, container, true);
            }
        }
        if (panel == null || host != current) return;
        if (host.width != panel.overlayWidth() || host.height != panel.overlayHeight()) {
            panel.reflowOverlay(host.width, host.height);
            entryPositionValid = false;
            if (MiniLayoutStore.x < 0 && MiniLayoutStore.y < 0) {
                final int[] pos = defaultPosition(host, panel.overlayPanelWidth(), panel.overlayPanelHeight(), false);
                panel.placeOverlay(pos[0], pos[1]);
            }
        }
        panel.overlayTick();
        syncSearchFocus(panel);
    }

    public static boolean testEnabled() {
        return UniTermConfig.flag("mini.enabled") && UniTermConfig.flag("debug.test_features");
    }

    private static boolean allowed(Screen screen) {
        if (screen == null || screen == suppressed) return false;
        final String id = screen.getClass().getName();
        return ScreenPolicy.matchesList(ScreenPolicy.joinList(UniTermConfig.list("mini.screens")), id);
    }

    private static void attachToHost(Minecraft mc, AbstractContainerScreen<?> container, boolean expand) {
        detachPanel(false);

        CraftGridModel.clearAll();
        final UniTermScreen created = new UniTermScreen(container, true);
        panel = created;
        host = container;
        lastSeen = container;
        collapsed = !expand;
        suppressed = expand ? null : container;
        mouseCaptured = false;
        entryDragging = false;
        entryPositionValid = false;
        created.attachOverlay(mc, container);
        ensureEntryPosition();
        if (!expand) {
            created.blurSearch();
        }
        if (expand && MiniLayoutStore.x < 0 && MiniLayoutStore.y < 0) {
            final int[] pos = defaultPosition(container, created.overlayPanelWidth(), created.overlayPanelHeight(), false);
            created.placeOverlay(pos[0], pos[1]);
        }
        RecipeViewerBridge.setTerminalContext(expand);
        syncSearchFocus(created);
    }

    public static void expandOverlay() {
        if (panel == null || host == null) return;
        collapsed = false;
        suppressed = null;
        if (MiniLayoutStore.x < 0 && MiniLayoutStore.y < 0) {
            final int[] pos = defaultPosition(host, panel.overlayPanelWidth(), panel.overlayPanelHeight(), false);
            panel.placeOverlay(pos[0], pos[1]);
        } else {

            panel.placeOverlay(MiniLayoutStore.x, MiniLayoutStore.y);
        }
        panel.focusSearchIfWanted();
        RecipeViewerBridge.setTerminalContext(true);
        syncSearchFocus(panel);
    }

    public static void collapseOverlay() {
        if (panel == null || host == null) return;
        if (PointerModel.active()) PointerModel.clear();
        panel.blurSearch();
        collapsed = true;
        suppressed = host;
        entryPositionValid = false;
        RecipeViewerBridge.setTerminalContext(false);
        syncSearchFocus(panel);
    }

    public static void prepareModal(Screen hostScreen) {
        if (host == null || hostScreen == null || hostScreen != host) return;
        modalHost = host;
        modalPending = true;
        if (panel != null) {
            panel.blurSearch();
            panel.detachOverlay();
        }
        RecipeViewerBridge.setTerminalContext(false);
        lastSeen = null;
    }

    private static void detachedUiOnly() {
        if (panel != null) {
            panel.blurSearch();
            panel.detachOverlay();
        }
        panel = null;
        host = null;
        collapsed = true;
        mouseCaptured = false;
        entryDragging = false;
        entryPositionValid = false;
        RecipeViewerBridge.setTerminalContext(false);
    }

    public static void detachAfterClose() {
        if (panel != null) {
            if (PointerModel.active()) PointerModel.clear();
            panel.detachOverlay();
        }
        recipeOff();
    }

    public static void closeOverlay() {
        final Minecraft mc = Minecraft.getInstance();
        final Screen current = mc == null ? null : mc.screen;
        detachPanel(true);
        lastSeen = current;
        suppressed = current;
    }

    private static void recipeOff() {
        RecipeViewerBridge.setTerminalContext(false);
    }

    private static void detachPanel(boolean clearPointer) {
        if (panel != null) {
            panel.blurSearch();
            panel.detachOverlay();
        }
        panel = null;
        host = null;
        collapsed = true;
        mouseCaptured = false;
        entryDragging = false;
        entryPositionValid = false;
        if (clearPointer && PointerModel.active()) PointerModel.clear();
        RecipeViewerBridge.setTerminalContext(false);
    }

    public static boolean coversMouse(int mouseX, int mouseY) {
        return panel != null && host != null && !collapsed && panel.isInsideOverlay(mouseX, mouseY);
    }

    public static boolean renderOnScreen(Screen current, GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        if (current == null || current != host || panel == null) return false;
        if (collapsed) {
            ensureEntryPosition();
            drawEntry(gg, mouseX, mouseY);
            return true;
        }
        panel.renderOverlay(gg, mouseX, mouseY, partialTick);
        return true;
    }

    private static void drawEntry(GuiGraphics gg, int mouseX, int mouseY) {
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        final int x = entryX;
        final int y = entryY;
        final boolean hover = mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18;
        gg.fill(x, y, x + 18, y + 18, hover ? 0xE0222C3A : 0xC0141A22);
        gg.fill(x, y, x + 18, y + 2, 0xFF4F8CC9);
        gg.drawString(mc.font, "U", x + 5, y + 5, 0xFFD9E6EE);
    }

    public static void render(GuiGraphics gg) {
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null || !testEnabled()) return;
        if (mc.screen != null) return;
        final Font font = mc.font;
        final int sw = mc.getWindow().getGuiScaledWidth();
        final int x = sw - 24;
        final int y = 6;
        gg.fill(x, y, x + 18, y + 16, 0xC0141A22);
        gg.fill(x, y, x + 18, y + 1, 0xFF4F8CC9);
        gg.drawString(font, "U", x + 5, y + 4, 0xFFD9E6EE);
    }

    public static boolean mouseClicked(Screen current, double mouseX, double mouseY, int button) {
        if (current == null || current != host || panel == null) return false;
        if (collapsed) {
            ensureEntryPosition();
            if (mouseX >= entryX && mouseX < entryX + 18 && mouseY >= entryY && mouseY < entryY + 18) {
                entryDragging = true;
                entryMoved = false;
                entryPressX = mouseX;
                entryPressY = mouseY;
                entryGrabX = (int) mouseX - entryX;
                entryGrabY = (int) mouseY - entryY;
                mouseCaptured = true;
                return true;
            }
            return false;
        }
        if (panel.isInsideOverlay(mouseX, mouseY)) {
            mouseCaptured = true;
            final boolean handled = panel.handleOverlayMouseDown(mouseX, mouseY, button);
            syncSearchFocus(panel);
            return handled || mouseCaptured;
        }
        panel.blurSearch();
        syncSearchFocus(panel);

        return false;
    }

    public static boolean mouseDragged(Screen current, double mouseX, double mouseY, int button) {
        if (current == null || current != host || panel == null) return false;
        if (collapsed) {
            if (!entryDragging) return false;
            final int sw = current.width;
            final int sh = current.height;
            entryX = Math.max(0, Math.min(Math.max(0, sw - 18), (int) mouseX - entryGrabX));
            entryY = Math.max(0, Math.min(Math.max(0, sh - 18), (int) mouseY - entryGrabY));
            MiniLayoutStore.x = entryX;
            MiniLayoutStore.y = entryY;
            entryMoved = entryMoved || Math.abs(mouseX - entryPressX) > 2.0D
                    || Math.abs(mouseY - entryPressY) > 2.0D;
            entryPositionValid = true;
            return true;
        }
        if (!mouseCaptured) return false;
        panel.handleOverlayMouseDragged(mouseX, mouseY, button);
        syncSearchFocus(panel);
        return true;
    }

    public static boolean mouseReleased(Screen current, double mouseX, double mouseY, int button) {
        if (current == null || current != host || panel == null) return false;
        if (collapsed) {
            if (!entryDragging) return false;
            entryDragging = false;
            final boolean click = !entryMoved;
            final boolean moved = entryMoved;
            entryMoved = false;
            mouseCaptured = false;
            if (moved) {
                MiniLayoutStore.x = entryX;
                MiniLayoutStore.y = entryY;
                MiniLayoutStore.save();
            } else if (click) {
                expandOverlay();
            }
            return true;
        }
        if (!mouseCaptured) return false;
        panel.handleOverlayMouseUp(mouseX, mouseY, button);
        mouseCaptured = false;
        syncSearchFocus(panel);
        return true;
    }

    public static boolean mouseScrolled(Screen current, double mouseX, double mouseY, double delta) {
        if (current == null || current != host || panel == null || collapsed) return false;
        if (!panel.isInsideOverlay(mouseX, mouseY)) return false;
        panel.handleOverlayScroll(mouseX, mouseY, delta);
        return true;
    }

    public static UniTermScreen overlayPanel(Screen current) {
        return current != null && current == host && panel != null && !collapsed ? panel : null;
    }

    public static void syncSearchFocus(UniTermScreen p) {
        if (p == null) return;

        p.ensureSearchCapture();
    }

    private static void ensureEntryPosition() {
        if (host == null || entryPositionValid) return;
        final int sw = host.width;
        final int sh = host.height;
        if (MiniLayoutStore.x >= 0 || MiniLayoutStore.y >= 0) {
            entryX = Math.max(0, Math.min(Math.max(0, sw - 18), MiniLayoutStore.x));
            entryY = Math.max(0, Math.min(Math.max(0, sh - 18), MiniLayoutStore.y));
        } else {
            final int[] pos = defaultPosition(host, 18, 18, true);
            entryX = pos[0];
            entryY = pos[1];
        }
        entryPositionValid = true;
    }

    private static int[] defaultPosition(Screen screen, int w, int h, boolean entry) {
        final int sw = screen.width;
        final int sh = screen.height;
        final int[] occupied = containerBounds(screen);
        final int[] reserved = ClientHooks.get().recipeViewerReservedArea(screen);
        final int hotbarX = sw / 2 - 91;
        final int hotbarY = sh - 22;
        final int margin = 8;
        final int[][] candidates = new int[][] {
                { sw - w - margin, margin },
                { margin, margin },
                { sw - w - margin, sh - h - margin },
                { margin, sh - h - margin },
                { occupied == null ? sw - w - margin : occupied[0] + occupied[2] + 4, occupied == null ? margin : occupied[1] },
                { occupied == null ? margin : occupied[0] - w - 4, occupied == null ? margin : occupied[1] }
        };
        int[] best = candidates[0];
        long bestScore = Long.MAX_VALUE;
        for (int i = 0; i < candidates.length; i++) {
            final int x = Math.max(0, Math.min(Math.max(0, sw - w), candidates[i][0]));
            final int y = Math.max(0, Math.min(Math.max(0, sh - h), candidates[i][1]));
            long score = overlap(x, y, w, h, occupied) * 1000L
                    + overlap(x, y, w, h, reserved) * 800L
                    + overlap(x, y, w, h, new int[] { hotbarX, hotbarY, 182, 22 }) * 500L;
            if (entry && occupied != null) {
                final int expectedX = occupied[0] + occupied[2] + 2;
                if (x == expectedX) score -= 50L;
            }

            score += Math.abs(y - margin);
            if (score < bestScore) {
                bestScore = score;
                best = new int[] { x, y };
            }
        }
        return best;
    }

    private static long overlap(int x, int y, int w, int h, int[] rect) {
        if (rect == null || rect.length < 4) return 0L;
        final int x1 = Math.max(x, rect[0]);
        final int y1 = Math.max(y, rect[1]);
        final int x2 = Math.min(x + w, rect[0] + rect[2]);
        final int y2 = Math.min(y + h, rect[1] + rect[3]);
        if (x2 <= x1 || y2 <= y1) return 0L;
        return (long) (x2 - x1) * (long) (y2 - y1);
    }

    private static int[] containerBounds(Screen screen) {
        if (!(screen instanceof AbstractContainerScreen<?>)) return null;
        try {
            final int x = fieldInt(screen, "leftPos");
            final int y = fieldInt(screen, "topPos");
            final int w = fieldInt(screen, "imageWidth");
            final int h = fieldInt(screen, "imageHeight");
            if (w > 0 && h > 0) return new int[] { x, y, w, h };
        } catch (Throwable ignored) {

        }
        return null;
    }

    private static int fieldInt(Object target, String name) throws Exception {
        for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) {
            try {
                final Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.getInt(target);
            } catch (NoSuchFieldException ignored) {

            }
        }
        throw new NoSuchFieldException(name);
    }

    public static void clear() {
        detachPanel(true);
        lastSeen = null;
        suppressed = null;
        modalHost = null;
        modalPending = false;
        entryPositionValid = false;
    }
}
