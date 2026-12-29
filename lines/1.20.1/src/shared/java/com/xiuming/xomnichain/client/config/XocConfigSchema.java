package com.xiuming.xomnichain.client.config;

import com.xiuming.xcore.config.ConfigGroup;
import com.xiuming.xcore.config.ConfigSchema;
import com.xiuming.xcore.config.ListKind;
import com.xiuming.xcore.config.ListValue;
import com.xiuming.xcore.config.OptionFlag;
import com.xiuming.xcore.config.OptionKind;
import com.xiuming.xcore.config.OptionSpec;

public final class XocConfigSchema
{
    private static String label(String legacy)
    {
        return "xomnichain.config.name." + legacy;
    }

    private static String comment(String legacy)
    {
        return "xomnichain.config.comment." + legacy;
    }

    private XocConfigSchema()
    {
    }

    public static ConfigSchema create()
    {
        ConfigSchema.Builder b = ConfigSchema.of("xomnichain");

        b.group(ConfigGroup.section("keys", "xomnichain.tab.keys", 10).category("keys", "xomnichain.tab.keys"));
        b.group(ConfigGroup.section("chain", "xomnichain.tab.chain", 20).category("chain", "xomnichain.tab.chain"));
        b.group(ConfigGroup.section("chain_actions", "xomnichain.tab.chain_actions", 25)
                .category("chain", "xomnichain.tab.chain").collapsed(true));
        b.group(ConfigGroup.section("shape", "xomnichain.tab.shape", 30).category("shape", "xomnichain.tab.shape"));
        b.group(ConfigGroup.section("blast", "xomnichain.tab.blast", 40).category("blast", "xomnichain.tab.blast"));
        b.group(ConfigGroup.section("storage", "xomnichain.tab.storage", 50).category("storage", "xomnichain.tab.storage"));
        b.group(ConfigGroup.section("groups", "xomnichain.tab.groups", 60).category("groups", "xomnichain.tab.groups"));
        b.group(ConfigGroup.section("update", "xomnichain.tab.update", 70).category("update", "xomnichain.tab.update"));
        b.group(ConfigGroup.section("render", "xomnichain.tab.render", 80).category("render", "xomnichain.tab.render"));
        b.group(ConfigGroup.section("advanced", "xomnichain.tab.advanced", 90)
                .category("advanced", "xomnichain.tab.advanced").collapsed(true));

        b.option(keybind("open_config_gui", "openConfigGui", "X+D", "keys", null));
        b.option(keybind("chain_key", "chainKey", "TAB", "keys", null));
        b.option(keybind("bind_key", "bindKey", "LEFT_SHIFT", "keys", null));
        b.option(keybind("cancel_chain", "cancelChain", "", "keys", null));
        b.option(keybind("undo_chain", "undoChain", "", "keys", null));
        b.option(keybind("bypass_route", "bypassRoute", "", "keys", null));

        b.option(intOpt("mining_cooldown_ticks", "miningCooldownTicks", 10, 0, 72000, "chain"));
        b.option(intOpt("normal_max_blocks", "normalMaxBlocks", 2048, 1, 500000, "chain"));
        b.option(OptionSpec.enumOf("normal_step", 0, "2", "4", "8")
                .enumLabels("xomnichain.step.2", "xomnichain.step.4", "xomnichain.step.8")
                .group("chain").label(label("normalStep")).comment(comment("normalStep")).build());
        b.option(boolOpt("route_to_containers", "routeToContainers", true, "chain"));
        b.option(boolOpt("route_to_networks", "routeToNetworks", true, "chain"));
        b.option(boolOpt("chain_interact_all", "chainInteractAll", false, "chain"));
        b.option(boolOpt("leaf_drop_capture", "leafDropCapture", true, "chain"));
        b.option(boolOpt("leaf_instant_sweep", "leafInstantSweep", false, "chain"));
        b.option(intOpt("tool_durability_reserve", "toolDurabilityReserve", 1, 0, 1024, "chain"));
        b.option(boolOpt("require_correct_tool", "requireCorrectTool", true, "chain"));
        b.option(boolOpt("chain_block_entities", "chainBlockEntities", true, "chain"));
        b.option(boolOpt("normal_uses_groups", "normalUsesGroups", true, "chain"));
        b.option(boolOpt("normal_diagonal", "normalDiagonal", true, "chain"));
        b.option(boolOpt("wide_grass", "wideGrass", true, "chain"));
        b.option(intOpt("undo_window_seconds", "undoWindowSeconds", 10, 0, 60, "chain"));
        b.option(boolOpt("enable_right_click_actions", "enableRightClickActions", true, "chain_actions"));
        b.option(visibleBool("enable_strip", "enableStrip", true, "chain_actions", "enable_right_click_actions"));
        b.option(visibleBool("enable_scrape", "enableScrape", true, "chain_actions", "enable_right_click_actions"));
        b.option(visibleBool("enable_till", "enableTill", true, "chain_actions", "enable_right_click_actions"));
        b.option(visibleBool("enable_path", "enablePath", true, "chain_actions", "enable_right_click_actions"));
        b.option(visibleBool("enable_harvest", "enableHarvest", true, "chain_actions", "enable_right_click_actions"));
        b.option(visibleBool("enable_knife", "enableKnife", true, "chain_actions", "enable_right_click_actions"));
        b.option(visibleBool("enable_shear", "enableShear", true, "chain_actions", "enable_right_click_actions"));
        b.option(visibleBool("enable_wrench", "enableWrench", true, "chain_actions", "enable_right_click_actions"));
        b.option(visibleBool("enable_apply", "enableApply", true, "chain_actions", "enable_right_click_actions"));
        b.option(listOpt("bypass_tool_check", "bypassToolCheck", "chain"));
        b.option(listOpt("force_break", "forceBreak", "chain"));
        b.option(intOpt("ore_scan_radius", "oreScanRadius", 0, 0, 8, "chain"));
        b.option(boolOpt("ore_family", "oreFamily", true, "chain"));

        b.option(OptionSpec.enumOf("shape_kind", 0, "small_tunnel", "tunnel_1x2", "large_tunnel", "square", "custom")
                .enumLabels("xomnichain.shape.small_tunnel", "xomnichain.shape.tunnel_1x2",
                        "xomnichain.shape.large_tunnel", "xomnichain.shape.square", "xomnichain.shape.custom")
                .group("shape").label(label("shapeKind")).comment(comment("shapeKind")).build());
        b.option(intOpt("shape_max_distance", "shapeMaxDistance", 40, 1, 256, "shape"));
        b.option(boolOpt("shape_stop_at_gap", "shapeStopAtGap", false, "shape"));
        b.option(intOpt("shape_width", "shapeWidth", 2, 1, 9, "shape"));
        b.option(intOpt("shape_height", "shapeHeight", 1, 1, 9, "shape"));
        b.option(keybind("shape_width_key", "shapeWidthKey", "LEFT_ALT", "shape", null));
        b.option(keybind("shape_height_key", "shapeHeightKey", "RIGHT_ALT", "shape", null));

        b.option(intOpt("blast_chunk_radius", "blastChunkRadius", 1, 0, 16, "blast"));
        b.option(intOpt("blast_warn_threshold", "blastWarnThreshold", 32768, 0, 1000000, "blast"));
        b.option(intOpt("blast_confirm_min_ticks", "blastConfirmMinTicks", 10, 0, 200, "blast"));

        b.option(boolOpt("only_miner_pickup", "onlyMinerPickup", true, "storage"));
        b.option(boolOpt("bind_whole_structure", "bindWholeStructure", true, "storage"));
        b.option(intOpt("structure_scan_limit", "structureScanLimit", 1024, 16, 4096, "storage"));

        b.option(OptionSpec.structuredList("groups", groupSchema(false), "name",
                        XocChainGroups.toStructured(XocChainGroups.defaults(true), false))
                .group("groups").label(label("groups")).comment(comment("groups"))
                .newItemTitleKey("xomnichain.group.new")
                .newItemHintKey("xomnichain.gui.group.new_hint")
                .build());
        b.option(OptionSpec.structuredList("force_update_groups", groupSchema(true), "name",
                        XocChainGroups.toStructured(XocChainGroups.defaults(false), true))
                .group("update").label(label("forceUpdateGroups")).comment(comment("forceUpdateGroups"))
                .newItemTitleKey("xomnichain.group.new")
                .newItemHintKey("xomnichain.gui.group.new_hint")
                .build());

        b.option(intOpt("preview_alpha", "previewAlpha", 72, 0, 255, "render"));
        b.option(intOpt("preview_limit", "previewLimit", 2048, 0, 65536, "render"));
        b.option(boolOpt("incremental_preview", "incrementalPreview", false, "render"));
        b.option(boolOpt("show_mode_list", "showModeList", true, "render"));
        b.option(OptionSpec.enumOf("hud_anchor", 4, "top_left", "top_right", "bottom_left", "bottom_right",
                        "crosshair_right", "crosshair_left")
                .enumLabels("xomnichain.hud.anchor.top_left", "xomnichain.hud.anchor.top_right",
                        "xomnichain.hud.anchor.bottom_left", "xomnichain.hud.anchor.bottom_right",
                        "xomnichain.hud.anchor.crosshair_right", "xomnichain.hud.anchor.crosshair_left")
                .group("render").label(label("hudAnchor")).comment(comment("hudAnchor")).build());
        b.option(intOpt("hud_offset_x", "hudOffsetX", 12, -800, 800, "render"));
        b.option(intOpt("hud_offset_y", "hudOffsetY", -24, -800, 800, "render"));
        b.option(OptionSpec.of("edit_hud", OptionKind.ACTION).defaultAction()
                .group("render").label("xomnichain.gui.hud.edit")
                .comment("xomnichain.gui.hud.edit.hint")
                .actionLabel("xomnichain.gui.hud.edit")
                .onAction(store -> XocConfigManager.openHudEditScreen()).build());

        b.option(intOpt("blocks_per_tick", "blocksPerTick", 1024, 1, 4096, "advanced"));
        b.option(intOpt("tick_budget_ms", "tickBudgetMs", 30, 1, 100, "advanced"));
        b.option(OptionSpec.intRange("keybind_repair_revision", 0, 0, 1).group("advanced")
                .label("xomnichain.config.name.keybindRepairRevision")
                .comment("xomnichain.config.comment.keybindRepairRevision")
                .flags(OptionFlag.HIDDEN).build());

        return b.build();
    }

    private static ConfigSchema groupSchema(boolean force)
    {
        ConfigSchema.Builder b = ConfigSchema.of(force ? "xoc_force_group" : "xoc_chain_group");

        b.group(ConfigGroup.section("basic", "xomnichain.gui.group.basic", 10));
        b.group(ConfigGroup.section("tags", "xomnichain.gui.section.tags", 20).collapsed(true));
        b.group(ConfigGroup.section("blocks", "xomnichain.gui.section.blocks", 30).collapsed(true));
        b.group(ConfigGroup.section("names", "xomnichain.gui.section.names", 40).collapsed(true));
        b.option(OptionSpec.of("name", OptionKind.STRING).defaultString("group").group("basic")
                .label("xomnichain.gui.group.name").build());

        if (force)
        {
            b.option(OptionSpec.bool("enabled", true).group("basic")
                    .label("xomnichain.gui.group.enabled")
                    .build());
        }
        else
        {
            b.option(OptionSpec.bool("normal", true).group("basic")
                    .label("xomnichain.gui.group.normal")
                    .build());
            b.option(OptionSpec.bool("blast", true).group("basic")
                    .label("xomnichain.gui.group.blast")
                    .build());
        }

        b.option(OptionSpec.list("tags", ListKind.BLOCK_TAG, ListValue.empty()).group("tags")
                .label("xomnichain.gui.section.tags").comment("xomnichain.gui.section.tags_hint")
                .listModeVisible(false).build());
        b.option(OptionSpec.list("blocks", ListKind.BLOCK, ListValue.empty()).group("blocks")
                .label("xomnichain.gui.section.blocks").comment("xomnichain.gui.section.blocks_hint")
                .listModeVisible(false).build());
        b.option(OptionSpec.stringList("names").group("names")
                .label("xomnichain.gui.section.names").comment("xomnichain.gui.section.names_hint").build());
        return b.build();
    }

    private static OptionSpec boolOpt(String id, String legacy, boolean def, String group)
    {
        return OptionSpec.bool(id, def).group(group).label(label(legacy)).comment(comment(legacy))
                .build();
    }

    private static OptionSpec visibleBool(String id, String legacy, boolean def, String group, String masterId)
    {
        return OptionSpec.bool(id, def).group(group).label(label(legacy)).comment(comment(legacy))
                .visibleWhen(store -> store.get(masterId).asBoolean())
                .build();
    }

    private static OptionSpec intOpt(String id, String legacy, int def, int min, int max, String group)
    {
        return OptionSpec.intRange(id, def, min, max).group(group).label(label(legacy)).comment(comment(legacy)).build();
    }

    private static OptionSpec keybind(String id, String legacy, String chord, String group, Runnable action)
    {
        return OptionSpec.of(id, OptionKind.KEYBIND).defaultKeyBind(chord).group(group)
                .label(label(legacy)).comment(comment(legacy)).build();
    }

    private static OptionSpec listOpt(String id, String legacy, String group)
    {
        return OptionSpec.list(id, ListKind.BLOCK_TAG, ListValue.empty()).group(group)
                .label(label(legacy)).comment(comment(legacy)).build();
    }
}
