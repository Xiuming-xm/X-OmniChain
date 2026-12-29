package com.xiuming.xomnichain.client.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xiuming.xcore.XCore;
import com.xiuming.xcore.client.KeyBinds;
import com.xiuming.xcore.config.ConfigStore;
import com.xiuming.xcore.config.JsonConfigStore;
import com.xiuming.xcore.config.KeybindSettings;
import com.xiuming.xcore.config.OptionValue;
import com.xiuming.xcore.client.hud.HudEditorTarget;
import com.xiuming.xcore.client.hud.XCoreHudEditScreen;
import com.xiuming.xcore.gui.GuiTheme;
import com.xiuming.xcore.hud.HudAnchor;
import com.xiuming.xcore.hud.HudPlacement;
import com.xiuming.xcore.keybind.KeyBindSpec;
import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.config.ChainGroup;
import com.xiuming.xomnichain.chain.ShapeKind;
import com.xiuming.xomnichain.client.ClientConfig;
import com.xiuming.xomnichain.client.ClientEvents;
import com.xiuming.xomnichain.client.HudRenderer;
import com.xiuming.xomnichain.config.XocConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class XocConfigManager
{
    private static JsonConfigStore store;
    private static ConfigSchemaInfo schemaInfo;
    private static boolean available;
    private static boolean adopting;
    private static KeyBinds keyBinds;
    private static boolean initialised;
    private static Path configDirectory;

    private static int serverRevision;
    private static int serverGroups;

    private record ConfigSchemaInfo(com.xiuming.xcore.config.ConfigSchema schema)
    {
    }

    private XocConfigManager()
    {
    }

    public static synchronized void init(Path configDir)
    {
        if (initialised)
        {
            return;
        }

        initialised = true;

        try
        {
            configDirectory = configDir;
            com.xiuming.xcore.config.ConfigSchema schema = XocConfigSchema.create();
            Path dir = configDir.resolve("xcore");
            Path file = dir.resolve("xomnichain.json");
            JsonConfigStore created = new JsonConfigStore(schema, file);
            schemaInfo = new ConfigSchemaInfo(schema);
            boolean existed = Files.isRegularFile(file);
            Path legacy = findLegacy(configDir);

            if (existed)
            {
                String raw = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
                int changed = created.loadJson(XocConfigMigration.upgradeOptions(raw));

                if (changed < 0)
                {
                    created.load();
                }
            }
            else if (legacy != null)
            {
                try
                {
                    String migrated = XocConfigMigration.migrateFile(legacy);
                    int changed = created.loadJson(migrated);
                    XOmniChain.LOGGER.info("[chain] migrated legacy config {} -> {} ({} option(s))",
                            legacy, file, changed);
                }
                catch (Throwable error)
                {
                    XOmniChain.LOGGER.warn("[chain] legacy config {} could not be migrated; using defaults",
                            legacy, error);
                    created.load();
                }
            }
            else
            {
                created.load();
            }

            boolean repaired = XocKeybindRepair.repair(created, legacy, !existed);
            created.flush();
            store = created;
            keyBinds = buildKeyBinds(created);
            available = true;

            addListeners(created);
            apply();

            if (repaired)
            {
                XOmniChain.LOGGER.info("[chain] repaired legacy keybinds and marked revision 1");
            }

            XocSelfCheck.runAndLog();
            XOmniChain.LOGGER.info("[chain] config ready file={} groups={}", file, groupSummary());
        }
        catch (Throwable error)
        {
            available = false;
            store = null;
            XOmniChain.LOGGER.error("[chain] config failed to initialise; config screen, hotkeys "
                    + "and mode switching are disabled", error);
        }
    }

    private static void addListeners(JsonConfigStore target)
    {
        target.addListener((id, oldValue, newValue) ->
        {
            if (adopting)
            {
                return;
            }

            apply();
            ClientConfig.push();
        });
    }

    private static Path findLegacy(Path configDir)
    {
        Path first = configDir.resolve("xomnichain-malilib.json");

        if (Files.isRegularFile(first))
        {
            return first;
        }

        Path second = configDir.resolve("xchaindestroy-malilib.json");
        return Files.isRegularFile(second) ? second : null;
    }

    public static boolean isAvailable()
    {
        return available;
    }

    public static ConfigStore store()
    {
        return store;
    }

    public static JsonConfigStore jsonStore()
    {
        return store;
    }

    public static com.xiuming.xcore.config.ConfigSchema schema()
    {
        return schemaInfo == null ? null : schemaInfo.schema();
    }

    public static KeybindSettings keybindSettings()
    {
        return KeybindSettings.defaults()
                .withAllowExtraKeys(true)
                .withOrderSensitive(false);
    }

    private static KeyBinds buildKeyBinds(JsonConfigStore target)
    {
        KeyBinds binds = new KeyBinds();
        binds.setChordProvider(id -> target.get(id).asString());
        final KeybindSettings settings = keybindSettings();
        binds.setSettingsProvider(id -> settings);

        bind(binds, "open_config_gui", "openConfigGui", "X+D", () ->
        {
            if (Minecraft.getInstance().screen == null)
            {
                openGui();
            }
        });
        bind(binds, "chain_key", "chainKey", "TAB", null);
        bind(binds, "bind_key", "bindKey", "LEFT_SHIFT", null);
        bind(binds, "cancel_chain", "cancelChain", "", null);
        bind(binds, "undo_chain", "undoChain", "", null);
        bind(binds, "bypass_route", "bypassRoute", "", null);
        bind(binds, "shape_width_key", "shapeWidthKey", "LEFT_ALT", null);
        bind(binds, "shape_height_key", "shapeHeightKey", "RIGHT_ALT", null);
        return binds;
    }

    private static void bind(KeyBinds binds, String id, String legacy, String chord, Runnable action)
    {
        binds.register(KeyBindSpec.of(id, "xomnichain.config.category",
                "xomnichain.config.name." + legacy, chord), action == null ? () -> { } : action);
    }

    public static void apply()
    {
        if (!available || store == null)
        {
            return;
        }

        XocConfig cfg = ClientConfig.get();
        cfg.miningCooldownTicks = intOf("mining_cooldown_ticks");
        cfg.normalMaxBlocks = intOf("normal_max_blocks");
        cfg.normalStep = normalStepOf(enumName("normal_step"));
        cfg.blastChunkRadius = intOf("blast_chunk_radius");
        cfg.shapeKind = ShapeKind.byId(enumName("shape_kind"));
        cfg.shapeMaxDistance = intOf("shape_max_distance");
        cfg.shapeStopAtGap = boolOf("shape_stop_at_gap");
        cfg.shapeWidth = intOf("shape_width");
        cfg.shapeHeight = intOf("shape_height");
        cfg.blastWarnThreshold = intOf("blast_warn_threshold");
        cfg.blastConfirmMinTicks = intOf("blast_confirm_min_ticks");
        cfg.blocksPerTick = intOf("blocks_per_tick");
        cfg.tickBudgetMs = intOf("tick_budget_ms");
        cfg.toolDurabilityReserve = intOf("tool_durability_reserve");
        cfg.requireCorrectTool = boolOf("require_correct_tool");
        cfg.chainBlockEntities = boolOf("chain_block_entities");
        cfg.normalUsesGroups = boolOf("normal_uses_groups");
        cfg.normalDiagonal = boolOf("normal_diagonal");
        cfg.wideGrass = boolOf("wide_grass");
        cfg.undoWindowTicks = intOf("undo_window_seconds") * 20;
        cfg.enableRightClickActions = boolOf("enable_right_click_actions");
        cfg.enableStrip = boolOf("enable_strip");
        cfg.enableScrape = boolOf("enable_scrape");
        cfg.enableTill = boolOf("enable_till");
        cfg.enablePath = boolOf("enable_path");
        cfg.enableHarvest = boolOf("enable_harvest");
        cfg.enableKnife = boolOf("enable_knife");
        cfg.enableShear = boolOf("enable_shear");
        cfg.enableWrench = boolOf("enable_wrench");
        cfg.enableApply = boolOf("enable_apply");
        cfg.routeToContainers = boolOf("route_to_containers");
        cfg.routeToNetworks = boolOf("route_to_networks");
        cfg.onlyMinerPickup = boolOf("only_miner_pickup");
        cfg.bindWholeStructure = boolOf("bind_whole_structure");
        cfg.structureScanLimit = intOf("structure_scan_limit");
        cfg.showModeList = boolOf("show_mode_list");
        cfg.hudAnchor = enumName("hud_anchor");
        cfg.hudOffsetX = intOf("hud_offset_x");
        cfg.hudOffsetY = intOf("hud_offset_y");
        cfg.chainInteractAll = boolOf("chain_interact_all");
        cfg.leafDropCapture = boolOf("leaf_drop_capture");
        cfg.leafInstantSweep = boolOf("leaf_instant_sweep");
        cfg.previewAlpha = intOf("preview_alpha");
        cfg.previewLimit = intOf("preview_limit");
        cfg.incrementalPreview = boolOf("incremental_preview");
        cfg.oreScanRadius = intOf("ore_scan_radius");
        cfg.oreFamily = boolOf("ore_family");

        cfg.groups.clear();

        for (XocChainGroups.Group def : XocChainGroups.fromStructured(store.get("groups").asStructuredList(), false))
        {
            ChainGroup group = new ChainGroup(def.name);
            group.normal = def.normal;
            group.blast = def.blast;
            addAll(group.tags, def.tags);
            addAll(group.blocks, def.blocks);
            addAll(group.blocks, BlockNameFilter.resolve(def.names));

            if (!group.isEmpty())
            {
                cfg.groups.add(group);
            }
        }

        cfg.forceUpdate.clear();

        for (XocChainGroups.Group def : XocChainGroups.fromStructured(store.get("force_update_groups").asStructuredList(), true))
        {
            if (def.normal)
            {
                addAll(cfg.forceUpdate.tags(), def.tags);
                addAll(cfg.forceUpdate.blocks(), def.blocks);
                addAll(cfg.forceUpdate.blocks(), BlockNameFilter.resolve(def.names));
            }
        }

        cfg.forceUpdate.invalidate();

        cfg.bypassToolCheck.clear();
        fillFilter(cfg.bypassToolCheck, listEntries("bypass_tool_check"));
        cfg.forceBreak.clear();
        fillFilter(cfg.forceBreak, listEntries("force_break"));
        cfg.invalidateCaches();
    }

    private static void fillFilter(com.xiuming.xomnichain.config.BlockFilter filter, List<String> entries)
    {
        for (String entry : entries)
        {
            String trimmed = entry == null ? "" : entry.trim();

            if (trimmed.isEmpty())
            {
                continue;
            }

            if (trimmed.startsWith("#"))
            {
                if (trimmed.length() > 1)
                {
                    filter.tags().add(trimmed.substring(1));
                }
            }
            else
            {
                filter.blocks().add(trimmed);
            }
        }

        filter.invalidate();
    }

    private static List<String> listEntries(String id)
    {
        return store.get(id).asListValue().entries();
    }

    private static void addAll(List<String> target, List<String> source)
    {
        for (String entry : source)
        {
            String trimmed = entry == null ? "" : entry.trim();

            if (!trimmed.isEmpty() && !target.contains(trimmed))
            {
                target.add(trimmed);
            }
        }
    }

    private static boolean boolOf(String id)
    {
        return store.get(id).asBoolean();
    }

    private static int intOf(String id)
    {
        return store.get(id).asInt();
    }

    private static int normalStepOf(String name)
    {
        try
        {
            int step = Integer.parseInt(name);
            return step == 4 || step == 8 ? step : 2;
        }
        catch (NumberFormatException ignored)
        {
            return 2;
        }
    }

    private static String enumName(String id)
    {
        OptionSpecInfo info = specOf(id);
        int index = Math.max(0, Math.min(info.names.size() - 1, store.get(id).asEnumIndex()));
        return info.names.get(index);
    }

    private record OptionSpecInfo(List<String> names)
    {
    }

    private static OptionSpecInfo specOf(String id)
    {
        com.xiuming.xcore.config.OptionSpec spec = schemaInfo.schema().find(id);

        if (spec == null)
        {
            return new OptionSpecInfo(List.of(""));
        }

        return new OptionSpecInfo(spec.enumNames());
    }

    public static void setInt(String id, int value)
    {
        if (!available || store == null)
        {
            return;
        }

        store.set(id, OptionValue.ofInt(value));
        store.flush();
    }

    public static void setEnumName(String id, String name)
    {
        if (!available || store == null)
        {
            return;
        }

        com.xiuming.xcore.config.OptionSpec spec = schemaInfo.schema().find(id);

        if (spec == null)
        {
            return;
        }

        int index = spec.enumNames().indexOf(name);

        if (index >= 0)
        {
            store.set(id, OptionValue.ofEnum(index));
            store.flush();
        }
    }

    public static void setString(String id, String value)
    {
        if (!available || store == null)
        {
            return;
        }

        store.set(id, OptionValue.ofString(value));
        store.flush();
    }

    public static void applyAndPush()
    {
        apply();
        if (store != null)
        {
            store.flush();
        }
        ClientConfig.push();
    }

    public static void pushNow()
    {
        applyAndPush();
    }

    public static String dump()
    {
        return store == null ? "" : store.toJson();
    }

    public static String dumpOptionsJson()
    {
        return dump();
    }

    public static int loadOptionsJson(String json)
    {
        if (store == null || json == null)
        {
            return -1;
        }

        return store.loadJson(XocConfigMigration.upgradeOptions(json));
    }

    public static void adoptFromServer(String optionsJson)
    {
        if (!available || store == null)
        {
            ClientEvents.markSynced();
            return;
        }

        int applied = -1;
        adopting = true;

        try
        {
            JsonElement parsed = JsonParser.parseString(optionsJson);

            if (!parsed.isJsonObject())
            {
                throw new IllegalArgumentException("服务器选项不是 JSON object");
            }

            JsonObject root = parsed.getAsJsonObject();
            String payload = XocConfigMigration.upgradeOptions(root.toString());
            applied = store.loadJson(payload);

            if (applied < 0)
            {
                XOmniChain.LOGGER.warn("[chain] server config had no usable options; keeping local values");
                ClientEvents.markSynced();
                return;
            }

            boolean repaired = XocKeybindRepair.repair(store,
                    configDirectory == null ? null : findLegacy(configDirectory), false);

            if (repaired)
            {
                XOmniChain.LOGGER.info("[chain] repaired legacy keybinds from server archive");
            }

            store.flush();
            apply();
            ClientConfig.push();
            ClientEvents.markSynced();
            XOmniChain.LOGGER.info("[chain] adopted server option archive, groups: {}", groupSummary());
        }
        catch (Throwable error)
        {
            XOmniChain.LOGGER.warn("[chain] server config could not be parsed; keeping local values", error);
            ClientEvents.markSynced();
        }
        finally
        {
            adopting = false;
        }
    }

    public static void tickKeys()
    {
        if (!available || keyBinds == null)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft != null)
        {
            keyBinds.tick(minecraft);
        }
    }

    public static boolean chainHeld()
    {
        return available && Minecraft.getInstance().level != null && keyBinds != null && keyBinds.isDown("chain_key");
    }

    public static boolean hotkeyHeld(String optionId)
    {
        return available && keyBinds != null && keyBinds.isDown(optionId);
    }

    public static boolean bindHeld()
    {
        return available && Minecraft.getInstance().level != null && keyBinds != null && keyBinds.isDown("bind_key");
    }

    public static boolean cancelHeld()
    {
        return available && Minecraft.getInstance().level != null && keyBinds != null && keyBinds.isDown("cancel_chain");
    }

    public static boolean undoHeld()
    {
        return available && Minecraft.getInstance().level != null && keyBinds != null && keyBinds.isDown("undo_chain");
    }

    public static boolean bypassRouteHeld()
    {
        return available && Minecraft.getInstance().level != null && keyBinds != null && keyBinds.isDown("bypass_route");
    }

    public static void acceptRevision(int revision, int groups)
    {
        serverRevision = revision;
        serverGroups = groups;
    }

    public static int serverRevision()
    {
        return serverRevision;
    }

    public static int serverGroups()
    {
        return serverGroups;
    }

    public static String groupSummary()
    {
        StringBuilder out = new StringBuilder();
        List<XocChainGroups.Group> groups = store == null ? List.of()
                : XocChainGroups.fromStructured(store.get("groups").asStructuredList(), false);

        for (XocChainGroups.Group group : groups)
        {
            if (out.length() > 0)
            {
                out.append(' ');
            }

            out.append(group.name).append(group.normal ? "(on," : "(off,")
                    .append(group.blast ? "on)" : "off)");
        }

        return out.length() == 0 ? "-" : out.toString();
    }

    public static void openGui()
    {
        openGuiInternal(null);
    }

    public static void openGui(Screen parent)
    {
        openGuiInternal(parent);
    }

    public interface ScreenFactory
    {
        Screen create(ConfigStore store, Screen parent, String titleKey);
    }

    private static ScreenFactory screenFactory;

    public static void installScreenFactory(ScreenFactory factory)
    {
        screenFactory = factory;
    }

    private static void openGuiInternal(Screen parent)
    {
        if (!available || store == null || screenFactory == null)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Screen back = parent == null ? minecraft.screen : parent;
        Screen screen = screenFactory.create(store, back, "xomnichain.gui.title");

        if (screen == null)
        {
            return;
        }

        if (screen instanceof com.xiuming.xcore.client.ConfigScreenBase base)
        {
            base.setBrandVersion(com.xiuming.xomnichain.XOmniChain.BUILD);
        }

        minecraft.setScreen(screen);
    }

    public static void openHudEditScreen()
    {
        if (!available || store == null)
        {
            return;
        }

        final Minecraft minecraft = Minecraft.getInstance();
        final HudEditorTarget target = new HudEditorTarget()
        {
            @Override
            public int[] measure(Minecraft client)
            {
                return HudRenderer.measurePreview(client);
            }

            @Override
            public void renderPreview(GuiGraphics graphics, Minecraft client, int x, int y)
            {
                HudRenderer.paintPreview(graphics, client, x, y);
            }

            @Override
            public HudPlacement placement()
            {
                final XocConfig config = ClientConfig.get();
                return new HudPlacement(HudAnchor.byId(config.hudAnchor),
                        config.hudOffsetX, config.hudOffsetY);
            }

            @Override
            public void apply(HudPlacement placement)
            {
                XocConfigManager.setEnumName("hud_anchor", placement.anchor().id());
                XocConfigManager.setInt("hud_offset_x", placement.offsetX());
                XocConfigManager.setInt("hud_offset_y", placement.offsetY());
                XocConfigManager.applyAndPush();
            }

            @Override
            public HudPlacement defaultPlacement()
            {
                return new HudPlacement(HudAnchor.CROSSHAIR_RIGHT, 12, -24);
            }
        };
        minecraft.setScreen(new XCoreHudEditScreen(minecraft.screen,
                Component.translatable("xomnichain.gui.hud.edit.title"),
                Component.translatable("xcore.hud.editor.hint"),
                GuiTheme.terminalDark(), target));
    }
}
