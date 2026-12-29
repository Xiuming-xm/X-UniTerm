package com.xiuming.xuniterm.client;

import java.util.Arrays;

import com.xiuming.xcore.config.ConfigGroup;
import com.xiuming.xcore.config.ConfigSchema;
import com.xiuming.xcore.config.ListKind;
import com.xiuming.xcore.config.ListValue;
import com.xiuming.xcore.config.OptionKind;
import com.xiuming.xcore.config.OptionSpec;

public final class UniTermSchema {
    public static final String OWNER_ID = "xuniterm";

    private static final String[] DEFAULT_CONTAINERS = {
            "minecraft:chest", "minecraft:trapped_chest", "minecraft:barrel",
            "minecraft:shulker_box",
            "minecraft:white_shulker_box", "minecraft:orange_shulker_box", "minecraft:magenta_shulker_box",
            "minecraft:light_blue_shulker_box", "minecraft:yellow_shulker_box", "minecraft:lime_shulker_box",
            "minecraft:pink_shulker_box", "minecraft:gray_shulker_box", "minecraft:light_gray_shulker_box",
            "minecraft:cyan_shulker_box", "minecraft:purple_shulker_box", "minecraft:blue_shulker_box",
            "minecraft:brown_shulker_box", "minecraft:green_shulker_box", "minecraft:red_shulker_box",
            "minecraft:black_shulker_box"
    };

    private UniTermSchema() {}

    public static ConfigSchema create() {
        final ConfigSchema.Builder b = ConfigSchema.of(OWNER_ID);
        b.group(ConfigGroup.of("xcore_general", "xcore.group.general", -1000)
                .category("general", "xcore.category.general")
                .comment("xcore.group.general.comment"));
        b.group(ConfigGroup.section("ui", "xuniterm.config.group.ui", 0)
                .category("xuniterm_ui", "xuniterm.category.ui"));
        b.group(ConfigGroup.section("mini", "xuniterm.config.group.mini", 10)
                .category("xuniterm_mini", "xuniterm.category.mini"));
        b.group(ConfigGroup.section("terminal", "xuniterm.config.group.terminal", 20)
                .category("xuniterm_terminal", "xuniterm.category.terminal"));
        b.group(ConfigGroup.section("search", "xuniterm.config.group.search", 30)
                .category("xuniterm_terminal", "xuniterm.category.terminal"));
        b.group(ConfigGroup.section("scan", "xuniterm.config.group.scan", 40)
                .category("xuniterm_container", "xuniterm.category.container"));
        b.group(ConfigGroup.section("sort", "xuniterm.config.group.sort", 50)
                .category("xuniterm_container", "xuniterm.category.container"));
        b.group(ConfigGroup.section("compat", "xuniterm.config.group.compat", 70)
                .category("xuniterm_compat", "xuniterm.category.compat"));
        b.group(ConfigGroup.section("favorites", "xuniterm.config.group.favorites", 90)
                .category("xuniterm_container", "xuniterm.category.container"));
        b.group(ConfigGroup.section("debug", "xuniterm.config.group.debug", 100)
                .category("xuniterm_debug", "xuniterm.category.debug"));

        b.option(OptionSpec.of("ui.open_config", OptionKind.KEYBIND).defaultKeyBind("X+U").group("xcore_general")
                .label("xcore.opt.general.open_config.label").comment("xcore.opt.general.open_config.comment.0").build());

        b.option(OptionSpec.bool("ui.sounds", true).group("ui")
                .label("xuniterm.opt.ui.sounds.label").comment("xuniterm.opt.ui.sounds.comment.0").build());
        b.option(OptionSpec.enumOf("ui.theme", 0, "DARK", "LIGHT").enumLabels("xuniterm.opt.ui.theme.enum.0", "xuniterm.opt.ui.theme.enum.1").group("ui")
                .label("xuniterm.opt.ui.theme.label").comment("xuniterm.opt.ui.theme.comment.0").build());
        b.option(OptionSpec.enumOf("ui.accent", 0, "BLUE", "GREEN", "PURPLE", "GOLD", "RED").enumLabels(
                "xuniterm.opt.ui.accent.enum.0", "xuniterm.opt.ui.accent.enum.1", "xuniterm.opt.ui.accent.enum.2",
                "xuniterm.opt.ui.accent.enum.3", "xuniterm.opt.ui.accent.enum.4").group("ui")
                .label("xuniterm.opt.ui.accent.label").comment("xuniterm.opt.ui.accent.comment.0").build());
        b.option(OptionSpec.intRange("ui.opacity", 94, 30, 100).group("ui")
                .label("xuniterm.opt.ui.opacity.label").comment("xuniterm.opt.ui.opacity.comment.0").build());
        b.option(OptionSpec.intRange("ui.radius", 4, 0, 12).group("ui")
                .label("xuniterm.opt.ui.radius.label").comment("xuniterm.opt.ui.radius.comment.0").build());
        b.option(OptionSpec.enumOf("ui.cell_style", 0, "SOLID", "OUTLINE", "MINIMAL").enumLabels(
                "xuniterm.opt.ui.cell_style.enum.0", "xuniterm.opt.ui.cell_style.enum.1", "xuniterm.opt.ui.cell_style.enum.2").group("ui")
                .label("xuniterm.opt.ui.cell_style.label").comment("xuniterm.opt.ui.cell_style.comment.0").build());
        b.option(OptionSpec.bool("ui.blur", false).group("ui")
                .label("xuniterm.opt.ui.blur.label").comment("xuniterm.opt.ui.blur.comment.0").build());
        b.option(OptionSpec.bool("ui.keyboard", true).group("ui")
                .label("xuniterm.opt.ui.keyboard.label").comment("xuniterm.opt.ui.keyboard.comment.0").build());

        b.option(OptionSpec.bool("mini.enabled", false).group("mini")
                .label("xuniterm.opt.mini.enabled.label").comment("xuniterm.opt.mini.enabled.comment.0").build());
        b.option(OptionSpec.intRange("mini.cols", 9, 9, 20).group("mini")
                .label("xuniterm.opt.mini.cols.label").comment("xuniterm.opt.mini.cols.comment.0").build());
        b.option(OptionSpec.intRange("mini.rows", 4, 3, 24).group("mini")
                .label("xuniterm.opt.mini.rows.label").comment("xuniterm.opt.mini.rows.comment.0").build());
        b.option(OptionSpec.of("mini.keybind", OptionKind.KEYBIND).defaultKeyBind("").group("mini")
                .label("xuniterm.opt.mini.keybind.label").comment("xuniterm.opt.mini.keybind.comment.0").build());
        b.option(OptionSpec.bool("mini.focus_search", true).group("mini")
                .label("xuniterm.opt.mini.focus_search.label").comment("xuniterm.opt.mini.focus_search.comment.0").build());
        b.option(OptionSpec.bool("mini.keep_query", false).group("mini")
                .label("xuniterm.opt.mini.keep_query.label").comment("xuniterm.opt.mini.keep_query.comment.0").build());
        b.option(OptionSpec.stringList("mini.screens", "net.minecraft.client.gui.screens.inventory.CraftingScreen").group("mini")
                .label("xuniterm.opt.mini.screens.label").comment("xuniterm.opt.mini.screens.comment.0").build());

        b.option(OptionSpec.of("terminal.keybind", OptionKind.KEYBIND).defaultKeyBind("").group("terminal")
                .label("xuniterm.opt.terminal.keybind.label").comment("xuniterm.opt.terminal.keybind.comment.0").build());
        b.option(OptionSpec.intRange("terminal.grid_cols", 12, 9, 20).group("terminal")
                .label("xuniterm.opt.terminal.grid_cols.label").comment("xuniterm.opt.terminal.grid_cols.comment.0").build());
        b.option(OptionSpec.intRange("terminal.grid_rows", 12, 4, 24).group("terminal")
                .label("xuniterm.opt.terminal.grid_rows.label").comment("xuniterm.opt.terminal.grid_rows.comment.0").build());
        b.option(OptionSpec.doubleRange("terminal.interact_range", 5.5, 0.5, 50.0, 0.5).group("terminal")
                .label("xuniterm.opt.terminal.interact_range.label").comment("xuniterm.opt.terminal.interact_range.comment.0").build());
        b.option(OptionSpec.bool("terminal.bypass_mode", false).group("terminal")
                .label("xuniterm.opt.terminal.bypass_mode.label").comment("xuniterm.opt.terminal.bypass_mode.comment.0").build());
        b.option(OptionSpec.intRange("terminal.bypass_cooldown_ticks", 5, 0, 100).group("terminal")
                .label("xuniterm.opt.terminal.bypass_cooldown_ticks.label").comment("xuniterm.opt.terminal.bypass_cooldown_ticks.comment.0").build());
        b.option(OptionSpec.enumOf("terminal.reach_filter", 0, "ALL", "REACHABLE_ONLY", "UNREACHABLE_ONLY").enumLabels("xuniterm.opt.terminal.reach_filter.enum.0", "xuniterm.opt.terminal.reach_filter.enum.1", "xuniterm.opt.terminal.reach_filter.enum.2").group("terminal")
                .label("xuniterm.opt.terminal.reach_filter.label").comment("xuniterm.opt.terminal.reach_filter.comment.0").build());
        b.option(OptionSpec.enumOf("terminal.sort_mode", 0, "COUNT", "MOD_ID", "ITEM_ID", "DISTANCE", "RECENT").enumLabels("xuniterm.opt.terminal.sort_mode.enum.0", "xuniterm.opt.terminal.sort_mode.enum.1", "xuniterm.opt.terminal.sort_mode.enum.2", "xuniterm.opt.terminal.sort_mode.enum.3", "xuniterm.opt.terminal.sort_mode.enum.4").group("terminal")
                .label("xuniterm.opt.terminal.sort_mode.label").comment("xuniterm.opt.terminal.sort_mode.comment.0").build());
        b.option(OptionSpec.enumOf("terminal.sort_count_basis", 0, "REACHABLE", "TOTAL").enumLabels("xuniterm.opt.terminal.sort_count_basis.enum.0", "xuniterm.opt.terminal.sort_count_basis.enum.1").group("terminal")
                .label("xuniterm.opt.terminal.sort_count_basis.label").comment("xuniterm.opt.terminal.sort_count_basis.comment.0").build());
        b.option(OptionSpec.bool("terminal.sort_ascending", false).group("terminal")
                .label("xuniterm.opt.terminal.sort_ascending.label").comment("xuniterm.opt.terminal.sort_ascending.comment.0").build());
        b.option(OptionSpec.bool("terminal.reverse_take_order", false).group("terminal")
                .label("xuniterm.opt.terminal.reverse_take_order.label").comment("xuniterm.opt.terminal.reverse_take_order.comment.0").build());

        b.option(OptionSpec.bool("search.mod_alias", true).group("search")
                .label("xuniterm.opt.search.mod_alias.label").comment("xuniterm.opt.search.mod_alias.comment.0").build());
        b.option(OptionSpec.bool("search.complete", true).group("search")
                .label("xuniterm.opt.search.complete.label").comment("xuniterm.opt.search.complete.comment.0").build());
        b.option(OptionSpec.bool("search.keep_query", false).group("search")
                .label("xuniterm.opt.search.keep_query.label").comment("xuniterm.opt.search.keep_query.comment.0").build());
        b.option(OptionSpec.bool("search.focus_on_open", true).group("search")
                .label("xuniterm.opt.search.focus_on_open.label").comment("xuniterm.opt.search.focus_on_open.comment.0").build());

        b.option(OptionSpec.bool("scan.enabled", true).group("scan")
                .label("xuniterm.opt.scan.enabled.label").comment("xuniterm.opt.scan.enabled.comment.0").build());
        b.option(OptionSpec.bool("scan.auto_scan", true).group("scan")
                .label("xuniterm.opt.scan.auto_scan.label").comment("xuniterm.opt.scan.auto_scan.comment.0").build());
        b.option(OptionSpec.list("scan.containers", ListKind.BLOCK_TAG,
                ListValue.of(ListValue.Mode.WHITELIST, Arrays.asList(DEFAULT_CONTAINERS))).group("scan")
                .label("xuniterm.opt.scan.containers.label").comment("xuniterm.opt.scan.containers.comment.0").build());

        b.option(OptionSpec.of("sort.keybind", OptionKind.KEYBIND).defaultKeyBind("").group("sort")
                .label("xuniterm.opt.sort.keybind.label").comment("xuniterm.opt.sort.keybind.comment.0").build());
        b.option(OptionSpec.bool("sort.enabled", true).group("sort")
                .label("xuniterm.opt.sort.enabled.label").comment("xuniterm.opt.sort.enabled.comment.0").build());
        b.option(OptionSpec.bool("sort.confirm_before_run", true).group("sort")
                .label("xuniterm.opt.sort.confirm_before_run.label").comment("xuniterm.opt.sort.confirm_before_run.comment.0").build());
        b.option(OptionSpec.bool("sort.show_container_ui", false).group("sort")
                .label("xuniterm.opt.sort.show_container_ui.label").comment("xuniterm.opt.sort.show_container_ui.comment.0").build());
        b.option(OptionSpec.enumOf("sort.key", 0, "TOTAL_QUANTITY", "STACK_QUANTITY", "DISPLAY_NAME", "CREATIVE_ORDER", "MOD_NAME").enumLabels("xuniterm.opt.sort.key.enum.0", "xuniterm.opt.sort.key.enum.1", "xuniterm.opt.sort.key.enum.2", "xuniterm.opt.sort.key.enum.3", "xuniterm.opt.sort.key.enum.4").group("sort")
                .label("xuniterm.opt.sort.key.label").comment("xuniterm.opt.sort.key.comment.0").build());
        b.option(OptionSpec.enumOf("sort.order", 0, "DESC", "ASC").enumLabels("xuniterm.opt.sort.order.enum.0", "xuniterm.opt.sort.order.enum.1").group("sort")
                .label("xuniterm.opt.sort.order.label").comment("xuniterm.opt.sort.order.comment.0").build());
        b.option(OptionSpec.enumOf("sort.fill", 0, "ROWS", "COLUMNS").enumLabels("xuniterm.opt.sort.fill.enum.0", "xuniterm.opt.sort.fill.enum.1").group("sort")
                .label("xuniterm.opt.sort.fill.label").comment("xuniterm.opt.sort.fill.comment.0").build());

        b.option(OptionSpec.enumOf("compat.recipe_viewer", 1, "OFF", "AUTO").enumLabels("xuniterm.opt.compat.recipe_viewer.enum.0", "xuniterm.opt.compat.recipe_viewer.enum.1").group("compat")
                .label("xuniterm.opt.compat.recipe_viewer.label").comment("xuniterm.opt.compat.recipe_viewer.comment.0").build());
        b.option(OptionSpec.enumOf("compat.quick_shulker", 2, "OFF", "ON", "AUTO").enumLabels("xuniterm.opt.compat.quick_shulker.enum.0", "xuniterm.opt.compat.quick_shulker.enum.1", "xuniterm.opt.compat.quick_shulker.enum.2").group("compat")
                .label("xuniterm.opt.compat.quick_shulker.label").comment("xuniterm.opt.compat.quick_shulker.comment.0").build());

        b.option(OptionSpec.stringList("favorites.items").group("favorites")
                .label("xuniterm.opt.favorites.items.label").comment("xuniterm.opt.favorites.items.comment.0").build());
        b.option(OptionSpec.bool("debug.test_features", false).group("debug")
                .label("xuniterm.opt.debug.test_features.label").comment("xuniterm.opt.debug.test_features.comment.0").build());
        b.option(OptionSpec.bool("debug.log", false).group("debug")
                .label("xuniterm.opt.debug.log.label").comment("xuniterm.opt.debug.log.comment.0").build());
        return b.build();
    }
}
