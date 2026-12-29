package com.xiuming.xuniterm.client;

import java.nio.file.Path;

import com.xiuming.xcore.XCore;
import com.xiuming.xcore.client.KeyBinds;
import com.xiuming.xcore.config.ConfigStore;
import com.xiuming.xcore.config.KeybindSettings;
import com.xiuming.xcore.keybind.KeyBindSpec;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class UniTermClient {
    public interface ScreenFactory {
        Screen create(ConfigStore store, Screen parent);
    }

    private static boolean installed;
    private static Path gameDir;
    private static String loader = "";
    private static KeyBinds keyBinds;
    private static ScreenFactory screenFactory;
    private static ClientHooks hooks = ClientHooks.NONE;
    private static boolean diagLogged;
    private static Screen activeConfigScreen;

    private UniTermClient() {}

    public static void installScreenFactory(ScreenFactory factory) {
        screenFactory = factory;
    }

    public static void installHooks(ClientHooks impl) {
        hooks = impl == null ? ClientHooks.NONE : impl;
        ClientHooks.install(hooks);
    }

    public static ClientHooks hooks() {
        return hooks;
    }

    public static void init(Path dir, String loaderName) {
        if (installed) return;
        gameDir = dir;
        loader = loaderName == null ? "" : loaderName;
        UniTermConfig.init(dir);
        installHooks(new ReflectiveClientHooks());
        buildKeyBinds();
        installed = true;
        XutLog.info("client init loader=" + loader + " dir=" + dir + " xcore=" + com.xiuming.xcore.XCore.API_VERSION);
        UniTermSelfTest.onInit(loader);
    }

    public static boolean installed() { return installed; }
    public static Path gameDir() { return gameDir; }
    public static String loader() { return loader; }

    private static void buildKeyBinds() {
        final KeyBinds binds = new KeyBinds();
        binds.setChordProvider(id -> UniTermConfig.str(id));
        binds.setSettingsProvider(id -> KeybindSettings.defaults()
                .withContext(KeybindSettings.Context.ANY)
                .withAllowExtraKeys(true)
                .withOrderSensitive(false)
                .withExclusive(true));
        binds.register(KeyBindSpec.of("ui.open_config", "xuniterm.key.category", "xcore.opt.general.open_config.label", "X+U")
                .allowInGui(true), () -> { if (!typing(Minecraft.getInstance())) openConfigFromKey(); });
        binds.register(KeyBindSpec.of("mini.keybind", "xuniterm.key.category", "xuniterm.opt.mini.keybind.label", "")
                .allowInGui(true), () -> { if (!typing(Minecraft.getInstance())) MiniTerminalOverlay.toggle(); });
        binds.register(KeyBindSpec.of("terminal.keybind", "xuniterm.key.category", "xuniterm.opt.terminal.keybind.label", "")
                .allowInGui(false), () -> {
                    final Minecraft mc = Minecraft.getInstance();
                    if (mc == null || mc.player == null || mc.screen != null || typing(mc)) return;
                    UniTermScreen.open(mc);
                });
        binds.register(KeyBindSpec.of("sort.keybind", "xuniterm.key.category", "xuniterm.opt.sort.keybind.label", "")
                .allowInGui(true), () -> runSortKeybind());
        keyBinds = binds;
        XutLog.info("keybinds terminal='" + UniTermConfig.str("terminal.keybind") + "' mini='"
                + UniTermConfig.str("mini.keybind") + "' sort='" + UniTermConfig.str("sort.keybind")
                + "' config='" + UniTermConfig.str("ui.open_config") + "'");
    }

    private static boolean typing(Minecraft mc) {
        return mc != null && mc.screen != null && mc.screen.getFocused() instanceof EditBox;
    }

    private static void runSortKeybind() {
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || typing(mc)) return;
        if (GlobalSortService.isPlanning() || GlobalSortService.isRunning()) return;
        final Screen parent = mc.screen;
        if (parent != null && !(parent instanceof UniTermScreen)) return;
        if (!GlobalSortService.prepare(mc, plan -> {
            if (mc.screen != parent) return;
            if (!plan.reason.isEmpty()) {
                if (mc.player != null) mc.player.displayClientMessage(Component.translatable("xuniterm.ui.take.fail",
                        Component.literal(plan.reason)), false);
                return;
            }
            if (plan.noOp) {
                if (mc.player != null) mc.player.displayClientMessage(Component.translatable("xuniterm.ui.sort.noop"), false);
                return;
            }
            if (!plan.executable()) return;
            final Runnable run = () -> {
                if (!GlobalSortService.execute(plan, (success, reason, moved) -> {
                    if (mc.player != null) {
                        if (success) {
                            mc.player.displayClientMessage(Component.translatable("xuniterm.ui.sort.done",
                                    Component.literal(String.valueOf(moved))), false);
                        } else {
                            mc.player.displayClientMessage(Component.translatable("xuniterm.ui.take.fail",
                                    Component.literal(reason)), false);
                        }
                    }
                    if (mc.screen instanceof UniTermScreen screen) screen.refresh();
                })) {
                    if (mc.player != null) mc.player.displayClientMessage(Component.translatable("xuniterm.ui.take.fail",
                            Component.literal("start_failed")), false);
                }
            };

            run.run();
        })) {
            return;
        }
    }

    private static void openConfigFromKey() {
        XCore.configUi().open(UniTermConfig.store(), "xuniterm.config.title");
    }

    public static Screen configScreen(Screen parent) {
        final ConfigStore store = UniTermConfig.store();
        if (store == null || screenFactory == null) return parent;
        try {
            final Screen screen = screenFactory.create(store, parent);
            if (screen == null) return parent;
            activeConfigScreen = screen;
            return screen;
        } catch (Throwable t) {
            XutLog.warn("config screen failed: " + t);
            return parent;
        }
    }

    public static void tick(Minecraft mc) {
        if (mc == null) return;
        try {
            if (activeConfigScreen != null && mc.screen != activeConfigScreen) activeConfigScreen = null;
            if (gameDir != null && mc.level != null && mc.player != null) {
                ContainerDatabase.bindWorld(mc, gameDir);
                if (!diagLogged) {
                    diagLogged = true;
                    XutLog.info("runtime keybinds terminal='" + UniTermConfig.str("terminal.keybind") + "' mini='"
                            + UniTermConfig.str("mini.keybind") + "' sort='" + UniTermConfig.str("sort.keybind")
                            + "' config='" + UniTermConfig.str("ui.open_config") + "' debug.log="
                            + UniTermConfig.flag("debug.log") + " mini.enabled=" + UniTermConfig.flag("mini.enabled")
                            + " test=" + UniTermConfig.flag("debug.test_features"));
                }
            }
            if (keyBinds != null) {
                final long p = XutPerf.start();
                try { keyBinds.tick(mc); } finally { XutPerf.end("tick.keybinds", p); }
            }
            ContainerRecorder.tick(mc);
            final long p1 = XutPerf.start();
            try { StealthBackend.tick(mc); } finally { XutPerf.end("tick.stealth", p1); }
            final long p2 = XutPerf.start();
            try { ScreenRestorer.tick(mc); } finally { XutPerf.end("tick.restorer", p2); }
            final long p3 = XutPerf.start();
            try { PointerModel.validate(mc); } finally { XutPerf.end("tick.pointer", p3); }
            final long p4 = XutPerf.start();
            try { QuickShulkerService.tick(mc); } finally { XutPerf.end("tick.quickshulker", p4); }
            final long p5 = XutPerf.start();
            try { XutHighlightBridge.tick(mc); } finally { XutPerf.end("tick.highlight", p5); }
            final long p6 = XutPerf.start();
            try { MiniTerminalOverlay.tick(mc); } finally { XutPerf.end("tick.mini", p6); }
            UniTermSelfTest.tick(mc);
            UniTermRunTest.tick(mc);
            XutOpenPerfTest.tick(mc);
            XutPerf.tick(mc);
        } catch (Throwable t) {
            XutLog.warn("client tick failed: " + t);
        }
    }

    public static void onLogout() {
        StealthBackend.cancel();
        ServerRelocation.clear();
        QuickShulkerService.reset();
        PointerModel.clear();
        ScreenRestorer.clear();
        ContainerDatabase.unbind();
        MiniTerminalOverlay.clear();
        XutHighlightBridge.clear();
        InteractionEngine.clearPinned();
    }
}
