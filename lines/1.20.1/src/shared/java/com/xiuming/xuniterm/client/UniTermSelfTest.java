package com.xiuming.xuniterm.client;

import java.util.List;

import com.xiuming.xcore.XCore;
import com.xiuming.xcore.config.ConfigGroup;
import com.xiuming.xcore.config.ConfigSchema;
import com.xiuming.xcore.config.Json;
import com.xiuming.xcore.config.OptionKind;
import com.xiuming.xcore.config.OptionSpec;
import com.xiuming.xuniterm.api.model.ItemIdentity;
import com.xiuming.xuniterm.api.model.ReachPolicy;
import com.xiuming.xuniterm.api.query.QueryParser;
import com.xiuming.xuniterm.api.query.SearchDoc;
import com.xiuming.xuniterm.api.query.SearchText;
import com.xiuming.xuniterm.api.sort.SlotSnapshot;
import com.xiuming.xuniterm.api.sort.SortPlan;
import com.xiuming.xuniterm.api.sort.SortPlanner;
import com.xiuming.xuniterm.api.sort.SortPolicy;

import net.minecraft.client.Minecraft;

public final class UniTermSelfTest {
    private static final boolean ARMED = Boolean.getBoolean("xuniterm.selftest");
    private static int ticks;
    private static int doneTicks;
    private static boolean stopping;
    private static boolean done;
    private static int ok;
    private static int fail;

    private UniTermSelfTest() {}

    public static void onInit(String loader) {
        if (ARMED) System.out.println("[XUT-SELFTEST] armed loader=" + loader);
    }

    public static void tick(Minecraft mc) {
        if (!ARMED || mc == null) return;
        if (done) {
            if (!stopping && ++doneTicks >= 20) {
                stopping = true;
                try {
                    mc.stop();
                } catch (Throwable t) {
                    System.exit(fail == 0 ? 0 : 1);
                }
            }
            return;
        }
        if (++ticks < 20) return;
        if (ticks % 40 == 0) {
            System.out.println("[XUT-SELFTEST] tick=" + ticks + " screen="
                    + (mc.screen == null ? "null" : mc.screen.getClass().getName()) + " player=" + (mc.player != null));
        }
        done = true;
        run();
        System.out.println("[XUT-SELFTEST] DONE ok=" + ok + " fail=" + fail);
    }

    private static void check(boolean condition, String name) {
        if (condition) {
            ok++;
        } else {
            fail++;
            System.out.println("[XUT-SELFTEST] FAIL " + name);
        }
    }

    private static void run() {
        check(ReachPolicy.effectiveRange(10.0D, false) == 6.0D, "reach.clamp");
        check(SearchText.matches("石头", "shitou") && SearchText.matches("石头", "st"), "search.pinyin");
        final SearchDoc doc = new SearchDoc("Create Sandstone", List.of("create"), List.of("minecraft:sandstone"), "A stone block");
        check(QueryParser.parse("@create !gravel").matches(doc), "query.and.not");
        check(!QueryParser.parse("gravel | iron").matches(doc), "query.or");

        final ItemIdentity cobble = new ItemIdentity("minecraft:cobblestone|", "minecraft:cobblestone", "Cobblestone", "minecraft", 1);
        final ItemIdentity dirt = new ItemIdentity("minecraft:dirt|", "minecraft:dirt", "Dirt", "minecraft", 2);
        final List<SlotSnapshot> snapshots = List.of(
                new SlotSnapshot(0, cobble, 64, 64, false),
                new SlotSnapshot(1, dirt, 32, 64, false),
                new SlotSnapshot(2, cobble, 10, 64, false),
                new SlotSnapshot(3, null, 0, 0, false));
        final SortPlan plan = SortPlanner.plan(snapshots, SortPolicy.defaults());
        check(!plan.isSkipped() && plan.expectedTotal() == 106L, "sort.plan");
        check(SortPlanner.plan(plan.expectedFinal(), SortPolicy.defaults()).noOp(), "sort.idempotent");

        check(UniTermConfig.store() != null, "config.store");
        check(UniTermConfig.dbl("terminal.interact_range") > 0.0D, "config.range");
        check(UniTermConfig.list("favorites.items") != null, "config.favorites");

        final ConfigSchema schema = UniTermSchema.create();
        boolean optionsCategorized = true;
        for (ConfigGroup group : schema.groups()) {
            if (schema.optionsOf(group.id()).isEmpty()) continue;
            if (group.categoryId() == null || group.categoryId().isEmpty()) {
                optionsCategorized = false;
                System.out.println("[XUT-SELFTEST] uncategorized options group=" + group.id());
            }
        }
        check(optionsCategorized, "config.groups.options-categorized");
        boolean enumLabelsComplete = true;
        for (OptionSpec spec : schema.options()) {
            if (spec.kind() == OptionKind.ENUM && spec.enumLabels().size() != spec.enumNames().size()) {
                enumLabelsComplete = false;
                System.out.println("[XUT-SELFTEST] enum labels incomplete option=" + spec.id());
            }
        }
        check(enumLabelsComplete, "config.enums.labelled");
        final ConfigGroup generalGroup = schema.findGroup("xcore_general");
        check(generalGroup != null && "general".equals(generalGroup.categoryId()), "config.groups.general-category");
        check("X+U".equals(UniTermConfig.str("ui.open_config")), "config.open-config.default");
        check(UniTermConfig.str("mini.keybind").isEmpty()
                && UniTermConfig.str("terminal.keybind").isEmpty()
                && UniTermConfig.str("sort.keybind").isEmpty(), "config.keybinds.default-empty");
        check(UniTermConfig.intVal("mini.cols") == 9 && UniTermConfig.intVal("mini.rows") == 4
                && UniTermConfig.intVal("terminal.grid_cols") == 12 && UniTermConfig.intVal("terminal.grid_rows") == 12,
                "config.grid.defaults");

        final ContainerRecord rec = new ContainerRecord(1, 2, 3, "minecraft:overworld", 27, 123L,
                List.of(new ContainerRecord.Slot(0, "minecraft:cobblestone", "minecraft:cobblestone|", "Cobblestone", 64, 64)));
        try {
            final Object parsed = Json.parse(Json.write(rec.toMap()));
            final ContainerRecord back = parsed instanceof java.util.Map<?, ?> m ? ContainerRecord.fromMap(m) : null;
            check(back != null && back.x == 1 && back.y == 2 && back.z == 3 && back.containerSlots == 27
                    && back.slots.size() == 1 && back.slots.get(0).count == 64, "database.json-roundtrip");
        } catch (Throwable t) {
            check(false, "database.json-roundtrip");
        }

        check(XCore.API_VERSION != null && !XCore.API_VERSION.isEmpty(), "xcore.api-version");
        check(XCore.highlights() != null && XCore.highlightLabels() != null, "xcore.highlight-sinks");
        check(ModNameIndex.snapshot() != null, "search.mod-names");

        final com.xiuming.xuniterm.api.compat.QuickShulkerMode[] qsm = com.xiuming.xuniterm.api.compat.QuickShulkerMode.values();
        check(qsm.length == 3 && UniTermConfig.enumIndex("compat.quick_shulker") >= 0
                && UniTermConfig.enumIndex("compat.quick_shulker") < qsm.length, "compat.qs.mode");
        final com.xiuming.xuniterm.api.compat.QuickShulkerPolicy.Resolution qsAuto =
                com.xiuming.xuniterm.api.compat.QuickShulkerPolicy.resolve(qsm[2], true);
        check(qsAuto.enabled() && !qsAuto.fallbackOff(), "compat.qs.auto");
        final com.xiuming.xuniterm.api.compat.QuickShulkerPolicy.Resolution qsFallback =
                com.xiuming.xuniterm.api.compat.QuickShulkerPolicy.resolve(qsm[1], false);
        check(!qsFallback.enabled() && qsFallback.fallbackOff(), "compat.qs.fallback");
        check(com.xiuming.xuniterm.api.compat.QuickShulkerPolicy.resolve(qsm[0], true).enabled() == false, "compat.qs.off");

        final com.xiuming.xuniterm.api.model.RelocationPath.Point origin =
                new com.xiuming.xuniterm.api.model.RelocationPath.Point(0.0D, 64.0D, 0.0D);
        final com.xiuming.xuniterm.api.model.RelocationPath.Point target =
                new com.xiuming.xuniterm.api.model.RelocationPath.Point(17.0D, 66.0D, 0.0D);
        final List<com.xiuming.xuniterm.api.model.RelocationPath.Point> path =
                com.xiuming.xuniterm.api.model.RelocationPath.plan(origin, target, 4.0D);
        boolean stepOk = !path.isEmpty() && path.get(path.size() - 1).distanceTo(target) < 1.0e-9D;
        com.xiuming.xuniterm.api.model.RelocationPath.Point prev = origin;
        for (final com.xiuming.xuniterm.api.model.RelocationPath.Point p : path) {
            if (prev.distanceTo(p) > 4.000001D) stepOk = false;
            prev = p;
        }
        check(stepOk, "relocation.path");
        check(com.xiuming.xuniterm.api.model.RelocationPath.back(origin, path).size() == path.size(), "relocation.back");
        check(ReachPolicy.effectiveRange(999.0D, true) == 50.0D, "reach.bypass-cap");

        check(com.xiuming.xuniterm.api.screen.ScreenPolicy.matches("*.ChestScreen", "net.minecraft.client.gui.screens.inventory.ChestScreen")
                && com.xiuming.xuniterm.api.screen.ScreenPolicy.matchesList("a?,b*", "bc")
                && !com.xiuming.xuniterm.api.screen.ScreenPolicy.isDefaultExpanded("a", "a", "a", "a"), "screen.policy");

        checkClass("com.xiuming.xuniterm.client.UniTermScreen", "runtime.class.terminal");
        checkClass("com.xiuming.xuniterm.client.MiniTerminalOverlay", "runtime.class.mini");
        checkClass("com.xiuming.xuniterm.client.CraftingService", "runtime.class.craft");
        checkClass("com.xiuming.xuniterm.client.RecipeCatalog", "runtime.class.recipe-catalog");
        checkClass("com.xiuming.xuniterm.client.GlobalSortService", "runtime.class.sort");
        checkClass("com.xiuming.xuniterm.client.CarryHandoff", "runtime.class.carry");
        checkClass("com.xiuming.xuniterm.client.ScreenRestorer", "runtime.class.restore");
        checkClass("com.xiuming.xuniterm.client.ServerRelocation", "runtime.class.relocation");
        checkClass("com.xiuming.xuniterm.client.QuickShulkerService", "runtime.class.qs");
        checkClass("com.xiuming.xuniterm.client.RecipeViewerBridge", "runtime.class.viewer");
        checkClass("com.xiuming.xuniterm.client.ReflectiveClientHooks", "runtime.class.hooks");
        check(ClientHooks.get() != ClientHooks.NONE, "runtime.hooks.installed");
        check(!UniTermConfig.flag("mini.enabled"), "config.mini.default-off");

        check(UniTermConfig.enumIndex("ui.accent") == 0 && UniTermConfig.intVal("ui.opacity") == 94
                && UniTermConfig.intVal("ui.radius") == 4 && UniTermConfig.enumIndex("ui.cell_style") == 0
                && !UniTermConfig.flag("ui.blur"), "config.appearance.defaults");
        check(UniTermConfig.flag("search.focus_on_open"), "config.search.focus-on-open");
        check(UniTermConfig.enumIndex("compat.quick_shulker") == 2, "config.qs.default-auto");
        check(!UniTermConfig.flag("debug.test_features"), "config.test-features-default-off");
        check(UniTermConfig.flag("scan.auto_scan"), "config.scan.auto-scan");
        check(UniTermConfig.list("scan.containers").size() >= 20, "config.scan.whitelist");
        System.out.println("[XUT-SELFTEST] INFO services=ok hooks=" + ClientHooks.get().getClass().getSimpleName()
                + " viewer=" + ClientHooks.get().recipeViewerName());
    }

    private static void checkClass(String name, String label) {
        try {
            Class.forName(name);
            check(true, label);
        } catch (Throwable t) {
            check(false, label + " (" + t.getClass().getSimpleName() + ")");
        }
    }
}
