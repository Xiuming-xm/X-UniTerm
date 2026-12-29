package com.xiuming.xuniterm.client;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

public final class RecipeViewerOverlay {
    private static boolean emiBoundsRegistered;
    private static boolean jeiHandlerRegistered;
    private static Object jeiGuiHandler;
    private static String jeiMode = "none";
    private static EmiTerminalProxyScreen proxyScreen;

    private RecipeViewerOverlay() {}

    public static void onInit(UniTermScreen screen) {
        if (screen == null || screen.isMini() || screen.isOverlayAttached()) return;
        RecipeViewerBridge.setTerminalContext(true);
        if (proxyScreen == null || proxyScreen.terminalOwner() != screen) {
            proxyScreen = new EmiTerminalProxyScreen(screen);
        }
        final long perf = XutPerf.start();
        try {
            registerEmiBounds();
            captureJeiHandler();
            registerJeiScreenHandler();
            invokeEmi("dev.emi.emi.screen.EmiScreenManager", "addWidgets",
                    new Class[] {Screen.class}, screen);
            if (jeiGuiHandler != null) {
                invoke(jeiGuiHandler, "onGuiInit", new Class[] {Screen.class}, screen);
                invoke(jeiGuiHandler, "onGuiOpen", new Class[] {Screen.class}, screen);
            }
        } finally {
            XutPerf.end("emi.addWidgets", perf);
        }
    }

    public static void clearProxy() {
        proxyScreen = null;
    }

    public static AbstractContainerScreen<?> handledScreenProxy() {
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) return null;
        final Screen current = mc.screen;
        if (current instanceof UniTermScreen s && !s.isMini() && !s.isOverlayAttached()) {
            RecipeViewerBridge.setTerminalContext(true);
            if (proxyScreen == null || proxyScreen.terminalOwner() != s) {
                proxyScreen = new EmiTerminalProxyScreen(s);
            }
            return proxyScreen;
        }
        if (proxyScreen == null) return null;
        final String name = current == null ? "" : current.getClass().getName();
        if (name.startsWith("dev.emi.emi.screen.RecipeScreen")
                || name.startsWith("dev.emi.emi.screen.BoMScreen")) {

            try {
                final Field old = current.getClass().getField("old");
                if (old.get(current) == proxyScreen) {
                    RecipeViewerBridge.setTerminalContext(true);
                    return proxyScreen;
                }
            } catch (Throwable ignored) {

            }
        }
        return null;
    }

    private static void registerEmiBounds() {
        if (emiBoundsRegistered) return;
        try {
            final Class<?> provider = Class.forName("dev.emi.emi.api.EmiScreenBoundsProvider");
            final Class<?> boundsCls = Class.forName("dev.emi.emi.api.widget.Bounds");
            final Constructor<?> boundsCtor = boundsCls.getConstructor(int.class, int.class, int.class, int.class);
            final Method add = Class.forName("dev.emi.emi.screen.EmiScreenBase")
                    .getMethod("addScreenBoundsProvider", Class.class, provider);
            final Object proxy = Proxy.newProxyInstance(provider.getClassLoader(), new Class<?>[] {provider},
                    (p, m, args) -> {
                        if (!"getBounds".equals(m.getName())) return null;
                        if (!(args != null && args.length == 1 && args[0] instanceof UniTermScreen s)) return null;
                        final int[] b = s.panelBounds();
                        return boundsCtor.newInstance(b[0], b[1], b[2], b[3]);
                    });
            add.invoke(null, UniTermScreen.class, proxy);
            emiBoundsRegistered = true;
            XutLog.info("EMI screen bounds provider registered for UniTermScreen");
        } catch (Throwable t) {
            XutLog.info("EMI bounds provider skipped: " + t);
        }
    }

    private static void captureJeiHandler() {
        if (jeiGuiHandler != null || !"none".equals(jeiMode)) return;
        String stage = "runtime";
        try {
            final Class<?> internal = Class.forName("mezz.jei.common.Internal");
            final Object runtime = internal.getMethod("getJeiRuntime").invoke(null);
            if (runtime == null) {
                jeiMode = "none";
                return;
            }
            stage = "components";
            final Object screenHelper = invoke(runtime, "getScreenHelper", new Class[0]);
            final Object bookmarkOverlay = invoke(runtime, "getBookmarkOverlay", new Class[0]);
            final Object ingredientOverlay = invoke(runtime, "getIngredientListOverlay", new Class[0]);
            if (screenHelper == null || bookmarkOverlay == null || ingredientOverlay == null) return;

            final String ovName = ingredientOverlay.getClass().getName();
            if (ovName.startsWith("dev.emi.emi.jemi.")) {
                jeiMode = "emi";
                XutLog.info("JEI runtime is driven by EMI JEMI (" + ovName + "), EMI sidebar bridge active");
                return;
            }
            if (!"mezz.jei.gui.overlay.IngredientListOverlay".equals(ovName)
                    || !"mezz.jei.gui.overlay.bookmarks.BookmarkOverlay".equals(bookmarkOverlay.getClass().getName())) {
                jeiMode = "unknown";
                XutLog.info("JEI overlay implementation unknown: " + ovName + " / "
                        + bookmarkOverlay.getClass().getName());
                return;
            }

            stage = "scene";
            final Class<?> focusCls = Class.forName("mezz.jei.gui.input.focus.GuiKeyboardFocus");
            final Class<?> inputAreaCls = Class.forName("mezz.jei.gui.input.InputArea");
            final Object emptyAreas = Array.newInstance(inputAreaCls, 0);
            final Constructor<?> sceneCtor = Class.forName("mezz.jei.gui.input.GuiInputScene")
                    .getConstructor(focusCls, emptyAreas.getClass());
            final Object scene = sceneCtor.newInstance(
                    new Object[] {focusCls.getConstructor().newInstance(), emptyAreas});

            stage = "handler";
            final Constructor<?> handlerCtor = Class.forName("mezz.jei.gui.events.GuiEventHandler")
                    .getConstructor(Class.forName("mezz.jei.api.runtime.IScreenHelper"),
                            Class.forName("mezz.jei.gui.overlay.bookmarks.BookmarkOverlay"),
                            Class.forName("mezz.jei.gui.overlay.IngredientListOverlay"),
                            Class.forName("mezz.jei.gui.input.GuiInputScene"));
            jeiGuiHandler = handlerCtor.newInstance(
                    new Object[] {screenHelper, bookmarkOverlay, ingredientOverlay, scene});
            jeiMode = "native";
            XutLog.info("JEI GuiEventHandler bridged from runtime");
        } catch (Throwable t) {
            XutLog.info("JEI overlay bridge skipped at " + stage + ": " + t);
        }
    }

    private static void registerJeiScreenHandler() {
        if (jeiHandlerRegistered || jeiGuiHandler == null) return;
        try {
            final Field helperField = jeiGuiHandler.getClass().getDeclaredField("screenHelper");
            helperField.setAccessible(true);
            final Object helper = helperField.get(jeiGuiHandler);
            final Field handlersField = helper.getClass().getDeclaredField("guiScreenHandlers");
            handlersField.setAccessible(true);
            @SuppressWarnings("unchecked")
            final Map<Class<?>, Object> handlers = (Map<Class<?>, Object>) handlersField.get(helper);
            if (handlers == null) return;

            final Class<?> screenHandlerCls = Class.forName("mezz.jei.api.gui.handlers.IScreenHandler");
            final Class<?> propertiesCls = Class.forName("mezz.jei.api.gui.handlers.IGuiProperties");
            final Object screenHandler = Proxy.newProxyInstance(screenHandlerCls.getClassLoader(),
                    new Class<?>[] {screenHandlerCls}, (p, m, args) -> {
                        if (!"apply".equals(m.getName())) return null;
                        if (!(args != null && args.length == 1 && args[0] instanceof UniTermScreen s)) return null;
                        final int[] b = s.panelBounds();
                        return Proxy.newProxyInstance(propertiesCls.getClassLoader(),
                                new Class<?>[] {propertiesCls}, (q, pm, pargs) -> {
                                    final String name = pm.getName();
                                    if ("screenClass".equals(name)) return UniTermScreen.class;
                                    if ("guiLeft".equals(name)) return b[0];
                                    if ("guiTop".equals(name)) return b[1];
                                    if ("guiXSize".equals(name)) return b[2];
                                    if ("guiYSize".equals(name)) return b[3];
                                    if ("screenWidth".equals(name)) return s.width;
                                    if ("screenHeight".equals(name)) return s.height;
                                    if ("guiRight".equals(name)) return b[0] + b[2];
                                    if ("guiBottom".equals(name)) return b[1] + b[3];
                                    if ("toString".equals(name)) return "UniTermScreenGuiProperties";
                                    if ("hashCode".equals(name)) return System.identityHashCode(q);
                                    if ("equals".equals(name)) {
                                        return q == (pargs != null && pargs.length > 0 ? pargs[0] : null);
                                    }
                                    return null;
                                });
                    });
            handlers.put(UniTermScreen.class, screenHandler);
            jeiHandlerRegistered = true;
            XutLog.info("JEI screen handler registered for UniTermScreen");
        } catch (Throwable t) {
            XutLog.info("JEI screen handler skipped: " + t);
        }
    }

    public static void updateForScreenRender(UniTermScreen screen, int mx, int my) {
        if (screen == null || screen.isMini() || jeiGuiHandler == null) return;
        invoke(jeiGuiHandler, "updateForScreenRender",
                new Class[] {Screen.class, int.class, int.class}, screen, mx, my);
        invoke(jeiGuiHandler, "onClientTick", new Class[0]);
    }

    public static void drawBackground(UniTermScreen screen, GuiGraphics gg, int mx, int my, float pt) {
        if (screen == null || screen.isMini() || screen.isOverlayAttached()) return;
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return;
        final Object ctx = emiContext(gg);
        if (ctx != null) {
            invokeStatic("dev.emi.emi.screen.EmiScreenManager", "drawBackground",
                    new Class[] {emiContextClass(), int.class, int.class, float.class}, ctx, mx, my, pt);
        }
    }

    public static void drawForeground(UniTermScreen screen, GuiGraphics gg, int mx, int my, float pt) {
        if (screen == null || screen.isMini() || screen.isOverlayAttached()) return;
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.screen != screen) return;
        final long perf = XutPerf.start();
        try {
            screen.flushOverlayGraphics(gg);
            final Object ctx = emiContext(gg);
            if (ctx != null) {
                invokeStatic("dev.emi.emi.screen.EmiScreenManager", "render",
                        new Class[] {emiContextClass(), int.class, int.class, float.class}, ctx, mx, my, pt);
                invokeStatic("dev.emi.emi.screen.EmiScreenManager", "drawForeground",
                        new Class[] {emiContextClass(), int.class, int.class, float.class}, ctx, mx, my, pt);
            }
            if (jeiGuiHandler != null) {
                invoke(jeiGuiHandler, "drawForScreenForeground",
                        new Class[] {Screen.class, GuiGraphics.class, int.class, int.class}, screen, gg, mx, my);
            }
        } finally {
            XutPerf.end("recipe.viewer.render", perf);
        }
    }

    public static boolean mouseClicked(UniTermScreen screen, double mx, double my, int button) {
        if (!emiInputArea(screen, mx, my)) return false;
        final Object r = invokeStatic("dev.emi.emi.screen.EmiScreenManager", "mouseClicked",
                new Class[] {double.class, double.class, int.class}, mx, my, button);
        return Boolean.TRUE.equals(r);
    }

    public static boolean mouseReleased(UniTermScreen screen, double mx, double my, int button) {
        if (!emiInputArea(screen, mx, my)) return false;
        final Object r = invokeStatic("dev.emi.emi.screen.EmiScreenManager", "mouseReleased",
                new Class[] {double.class, double.class, int.class}, mx, my, button);
        return Boolean.TRUE.equals(r);
    }

    public static boolean mouseDragged(UniTermScreen screen, double mx, double my, int button,
                                       double dx, double dy) {
        if (!emiInputArea(screen, mx, my)) return false;
        final Object r = invokeStatic("dev.emi.emi.screen.EmiScreenManager", "mouseDragged",
                new Class[] {double.class, double.class, int.class, double.class, double.class},
                mx, my, button, dx, dy);
        return Boolean.TRUE.equals(r);
    }

    public static boolean mouseScrolled(UniTermScreen screen, double mx, double my, double dx, double delta) {
        if (!emiInputArea(screen, mx, my)) return false;
        final Object r = invokeStatic("dev.emi.emi.screen.EmiScreenManager", "mouseScrolled",
                new Class[] {double.class, double.class, double.class}, mx, my, delta);
        return Boolean.TRUE.equals(r);
    }

    public static boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        final Object r = invokeStatic("dev.emi.emi.screen.EmiScreenManager", "keyPressed",
                new Class[] {int.class, int.class, int.class}, keyCode, scanCode, modifiers);
        return Boolean.TRUE.equals(r);
    }

    public static boolean emiSearchActive() {
        final Object search = emiSearchWidget();
        return search != null && Boolean.TRUE.equals(invoke(search, "canConsumeInput", new Class[0]));
    }

    public static boolean charTyped(char codePoint, int modifiers) {
        final Object search = emiSearchWidget();
        if (search == null) return false;
        return Boolean.TRUE.equals(invoke(search, "charTyped",
                new Class[] {char.class, int.class}, codePoint, modifiers));
    }

    private static Object emiSearchWidget() {
        try {
            return Class.forName("dev.emi.emi.screen.EmiScreenManager").getField("search").get(null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean outsidePanel(UniTermScreen screen, double mx, double my) {
        if (screen == null || screen.isMini() || screen.isOverlayAttached()) return false;
        final int[] b = screen.panelBounds();
        return mx < b[0] || mx >= b[0] + b[2] || my < b[1] || my >= b[1] + b[3];
    }

    private static boolean emiInputArea(UniTermScreen screen, double mx, double my) {
        return outsidePanel(screen, mx, my) || emiWidgetAt(mx, my);
    }

    private static boolean emiWidgetAt(double mx, double my) {
        try {
            final Class<?> mgr = Class.forName("dev.emi.emi.screen.EmiScreenManager");
            for (String name : new String[] {"search", "emi", "tree"}) {
                final Object w = mgr.getField(name).get(null);
                if (w == null) continue;
                final int x = w.getClass().getField("x").getInt(w);
                final int y = w.getClass().getField("y").getInt(w);
                final int wdt = w.getClass().getField("width").getInt(w);
                final int hgt = w.getClass().getField("height").getInt(w);
                if (mx >= x && mx < x + wdt && my >= y && my < y + hgt) return true;
            }
        } catch (Throwable ignored) {

        }
        return false;
    }

    private static Class<?> emiContextClass() {
        try {
            return Class.forName("dev.emi.emi.runtime.EmiDrawContext");
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object emiContext(GuiGraphics gg) {
        final Class<?> c = emiContextClass();
        if (c == null) return null;
        return invokeStatic("dev.emi.emi.runtime.EmiDrawContext", "wrap", new Class[] {GuiGraphics.class}, gg);
    }

    private static String emiSidebarDiag() {
        try {
            final Object current = invokeStatic("dev.emi.emi.screen.EmiScreenBase", "getCurrent", new Class[0]);
            final Method isEmpty = current.getClass().getMethod("isEmpty");
            final boolean empty = Boolean.TRUE.equals(isEmpty.invoke(current));
            int activePanels = 0;
            final Field panelsField = Class.forName("dev.emi.emi.screen.EmiScreenManager")
                    .getDeclaredField("panels");
            panelsField.setAccessible(true);
            final List<?> panels = (List<?>) panelsField.get(null);
            if (panels != null) {
                for (Object panel : panels) {
                    final Field space = panel.getClass().getDeclaredField("space");
                    space.setAccessible(true);
                    if (space.get(panel) != null) activePanels++;
                }
            }
            return "emiActive=" + (!empty) + " emiPanels=" + activePanels;
        } catch (Throwable t) {
            return "emiActive=false emiPanels=0";
        }
    }

    private static void invokeEmi(String cls, String method, Class<?>[] params, Object... args) {
        invokeStatic(cls, method, params, args);
    }

    private static Object invokeStatic(String cls, String method, Class<?>[] params, Object... args) {
        try {
            final Class<?> c = Class.forName(cls);
            final Method m = c.getMethod(method, params);
            return m.invoke(null, args);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object invoke(Object target, String method, Class<?>[] params, Object... args) {
        try {
            final Method m = target.getClass().getMethod(method, params);
            return m.invoke(target, args);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean emiMixinApplied(String cls, String fragment) {
        try {
            for (Method m : Class.forName(cls).getDeclaredMethods()) {
                if (m.getName().contains(fragment)) return true;
            }
        } catch (Throwable ignored) {

        }
        return false;
    }

    private static String emiHandledByApi() {
        try {
            final Object s = Class.forName("dev.emi.emi.api.EmiApi").getMethod("getHandledScreen").invoke(null);
            return s == null ? "null" : s.getClass().getSimpleName();
        } catch (Throwable t) {
            return "error:" + t.getClass().getSimpleName();
        }
    }

    public static String testDiag() {
        return "emiBounds=" + emiBoundsRegistered + " " + emiSidebarDiag()
                + " jeiMode=" + jeiMode + " jeiHandler=" + (jeiGuiHandler != null)
                + " jeiBounds=" + jeiHandlerRegistered
                + " emiApiMixin=" + emiMixinApplied("dev.emi.emi.api.EmiApi", "xuniterm$terminalHandledScreen")
                + " emiSetPagesMixin=" + emiMixinApplied("dev.emi.emi.api.EmiApi", "xuniterm$terminalSetPages")
                + " emiFillMixin=" + emiMixinApplied("dev.emi.emi.api.widget.RecipeFillButtonWidget", "xuniterm$fill")
                + " emiFillTooltipMixin=" + emiMixinApplied("dev.emi.emi.api.widget.RecipeFillButtonWidget", "xuniterm$fillTooltip")
                + " terminalContext=" + RecipeViewerBridge.isTerminalContext()
                + " screen=" + (Minecraft.getInstance().screen == null ? "null" : Minecraft.getInstance().screen.getClass().getSimpleName())
                + " emiHandledByApi=" + emiHandledByApi()
                + " emiSearch=" + emiSearchActive();
    }
}
