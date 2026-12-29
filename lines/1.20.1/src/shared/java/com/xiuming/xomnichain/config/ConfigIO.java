package com.xiuming.xomnichain.config;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import com.xiuming.xomnichain.chain.ChainMode;
import com.xiuming.xomnichain.chain.ShapeKind;
import com.xiuming.xomnichain.chain.ShapeSpec;
import net.minecraft.resources.ResourceLocation;

public final class ConfigIO
{
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final int MAX_GROUPS = 32;
    private static final int MAX_ENTRIES_PER_LIST = 4096;
    private static final int MAX_GROUP_NAME = 64;
    private static final int MAX_ENTRY_LENGTH = 256;

    private ConfigIO()
    {
    }

    public static String toJson(XocConfig cfg)
    {
        JsonObject root = new JsonObject();

        root.addProperty("_build", com.xiuming.xomnichain.XOmniChain.BUILD);
        root.addProperty("mode", cfg.mode.id());
        root.addProperty("miningCooldownTicks", cfg.miningCooldownTicks);
        root.addProperty("normalMaxBlocks", cfg.normalMaxBlocks);
        root.addProperty("blastChunkRadius", cfg.blastChunkRadius);
        root.addProperty("blastWarnThreshold", cfg.blastWarnThreshold);
        root.addProperty("blastConfirmMinTicks", cfg.blastConfirmMinTicks);

        root.addProperty("shapeKind", cfg.shapeKind.id());
        root.addProperty("shapeMaxDistance", cfg.shapeMaxDistance);
        root.addProperty("shapeStopAtGap", cfg.shapeStopAtGap);
        root.addProperty("shapeWidth", cfg.shapeWidth);
        root.addProperty("shapeHeight", cfg.shapeHeight);
        root.addProperty("blocksPerTick", cfg.blocksPerTick);
        root.addProperty("tickBudgetMs", cfg.tickBudgetMs);
        root.addProperty("toolDurabilityReserve", cfg.toolDurabilityReserve);
        root.addProperty("requireCorrectTool", cfg.requireCorrectTool);
        root.addProperty("chainBlockEntities", cfg.chainBlockEntities);
        root.addProperty("normalUsesGroups", cfg.normalUsesGroups);
        root.addProperty("normalDiagonal", cfg.normalDiagonal);
        root.addProperty("wideGrass", cfg.wideGrass);
        root.addProperty("undoWindowTicks", cfg.undoWindowTicks);
        root.addProperty("enableRightClickActions", cfg.enableRightClickActions);
        root.addProperty("enableStrip", cfg.enableStrip);
        root.addProperty("enableScrape", cfg.enableScrape);
        root.addProperty("enableTill", cfg.enableTill);
        root.addProperty("enablePath", cfg.enablePath);
        root.addProperty("enableHarvest", cfg.enableHarvest);
        root.addProperty("enableKnife", cfg.enableKnife);
        root.addProperty("enableShear", cfg.enableShear);
        root.addProperty("enableWrench", cfg.enableWrench);
        root.addProperty("enableApply", cfg.enableApply);

        root.addProperty("fastBreak", true);
        root.addProperty("routeToContainers", cfg.routeToContainers);
        root.addProperty("routeToNetworks", cfg.routeToNetworks);
        root.addProperty("onlyMinerPickup", cfg.onlyMinerPickup);
        root.addProperty("bindWholeStructure", cfg.bindWholeStructure);
        root.addProperty("structureScanLimit", cfg.structureScanLimit);
        root.addProperty("showModeList", cfg.showModeList);
        root.addProperty("hudAnchor", cfg.hudAnchor);
        root.addProperty("hudOffsetX", cfg.hudOffsetX);
        root.addProperty("hudOffsetY", cfg.hudOffsetY);
        root.addProperty("chainInteractAll", cfg.chainInteractAll);
        root.addProperty("leafDropCapture", cfg.leafDropCapture);
        root.addProperty("leafInstantSweep", cfg.leafInstantSweep);
        root.addProperty("previewAlpha", cfg.previewAlpha);
        root.addProperty("previewLimit", cfg.previewLimit);
        root.addProperty("normalStep", cfg.normalStep);
        root.addProperty("incrementalPreview", cfg.incrementalPreview);

        JsonArray groups = new JsonArray();

        for (ChainGroup group : cfg.groups)
        {
            JsonObject g = new JsonObject();
            g.addProperty("id", group.id);
            g.addProperty("normal", group.normal);
            g.addProperty("blast", group.blast);

            JsonArray blocks = new JsonArray();
            group.blocks.forEach(s -> blocks.add(new com.google.gson.JsonPrimitive(s)));
            g.add("blocks", blocks);

            JsonArray tags = new JsonArray();
            group.tags.forEach(s -> tags.add(new com.google.gson.JsonPrimitive(s)));
            g.add("tags", tags);

            groups.add(g);
        }

        root.add("groups", groups);

        JsonObject forceUpdate = new JsonObject();
        JsonArray fuBlocks = new JsonArray();
        cfg.forceUpdate.blocks().forEach(s -> fuBlocks.add(new com.google.gson.JsonPrimitive(s)));
        forceUpdate.add("blocks", fuBlocks);
        JsonArray fuTags = new JsonArray();
        cfg.forceUpdate.tags().forEach(s -> fuTags.add(new com.google.gson.JsonPrimitive(s)));
        forceUpdate.add("tags", fuTags);
        root.add("forceUpdate", forceUpdate);

        JsonObject bypass = new JsonObject();
        JsonArray byBlocks = new JsonArray();
        cfg.bypassToolCheck.blocks().forEach(s -> byBlocks.add(new com.google.gson.JsonPrimitive(s)));
        bypass.add("blocks", byBlocks);
        JsonArray byTags = new JsonArray();
        cfg.bypassToolCheck.tags().forEach(s -> byTags.add(new com.google.gson.JsonPrimitive(s)));
        bypass.add("tags", byTags);
        root.add("bypassToolCheck", bypass);

        JsonObject forceBreak = new JsonObject();
        JsonArray fbBlocks = new JsonArray();
        cfg.forceBreak.blocks().forEach(s -> fbBlocks.add(new com.google.gson.JsonPrimitive(s)));
        forceBreak.add("blocks", fbBlocks);
        JsonArray fbTags = new JsonArray();
        cfg.forceBreak.tags().forEach(s -> fbTags.add(new com.google.gson.JsonPrimitive(s)));
        forceBreak.add("tags", fbTags);
        root.add("forceBreak", forceBreak);
        root.addProperty("oreScanRadius", cfg.oreScanRadius);
        root.addProperty("oreFamily", cfg.oreFamily);

        return GSON.toJson(root);
    }

    public static XocConfig fromJson(String json)
    {
        XocConfig cfg = XocConfig.defaults();

        if (json == null || json.isEmpty())
        {
            return cfg;
        }

        try
        {
            JsonElement parsed = new JsonParser().parse(json);

            if (!parsed.isJsonObject())
            {
                return cfg;
            }

            JsonObject root = parsed.getAsJsonObject();
            cfg.mode = ChainMode.byId(str(root, "mode", "normal"));

            cfg.miningCooldownTicks = clamp(
                    intOf(root, "miningCooldownTicks", intOf(root, "cooldownTicks", 10)), 0, 72000);
            cfg.normalMaxBlocks = clamp(intOf(root, "normalMaxBlocks", 2048), 1, 500000);
            int normalStep = intOf(root, "normalStep", 2);
            cfg.normalStep = normalStep == 4 || normalStep == 8 ? normalStep : 2;
            cfg.blastChunkRadius = clamp(intOf(root, "blastChunkRadius", 1), 0, 16);
            cfg.blastWarnThreshold = clamp(intOf(root, "blastWarnThreshold", 32768), 0, 1_000_000);
            cfg.blastConfirmMinTicks = clamp(intOf(root, "blastConfirmMinTicks", 10), 0, 200);
            cfg.shapeKind = ShapeKind.byId(str(root, "shapeKind", "small_tunnel"));
            cfg.shapeMaxDistance = clamp(intOf(root, "shapeMaxDistance", 40), 1, 256);
            cfg.shapeStopAtGap = bool(root, "shapeStopAtGap", false);
            cfg.shapeWidth = clamp(intOf(root, "shapeWidth", 2), 1, ShapeSpec.MAX_SIDE);
            cfg.shapeHeight = clamp(intOf(root, "shapeHeight", 1), 1, ShapeSpec.MAX_SIDE);
            cfg.blocksPerTick = clamp(intOf(root, "blocksPerTick", 1024), 1, 4096);
            cfg.tickBudgetMs = clamp(intOf(root, "tickBudgetMs", 30), 1, 100);
            cfg.toolDurabilityReserve = clamp(intOf(root, "toolDurabilityReserve", 1), 0, 1024);
            cfg.requireCorrectTool = bool(root, "requireCorrectTool", true);
            cfg.chainBlockEntities = bool(root, "chainBlockEntities", true);
            cfg.normalUsesGroups = bool(root, "normalUsesGroups", true);
            cfg.normalDiagonal = bool(root, "normalDiagonal", true);
            cfg.wideGrass = bool(root, "wideGrass", true);
            cfg.undoWindowTicks = clamp(intOf(root, "undoWindowTicks", 200), 0, 72000);
            cfg.enableRightClickActions = bool(root, "enableRightClickActions", true);
            cfg.enableStrip = bool(root, "enableStrip", true);
            cfg.enableScrape = bool(root, "enableScrape", true);
            cfg.enableTill = bool(root, "enableTill", true);
            cfg.enablePath = bool(root, "enablePath", true);
            cfg.enableHarvest = bool(root, "enableHarvest", true);
            cfg.enableKnife = bool(root, "enableKnife", true);
            cfg.enableShear = bool(root, "enableShear", true);
            cfg.enableWrench = bool(root, "enableWrench", true);
            cfg.enableApply = bool(root, "enableApply", true);

            cfg.fastBreak = true;
            cfg.routeToContainers = bool(root, "routeToContainers", true);
            cfg.routeToNetworks = bool(root, "routeToNetworks", true);
        cfg.onlyMinerPickup = bool(root, "onlyMinerPickup", true);
        cfg.bindWholeStructure = bool(root, "bindWholeStructure", true);
        cfg.structureScanLimit = clamp(intOf(root, "structureScanLimit", 1024), 16, 4096);
        cfg.showModeList = bool(root, "showModeList", true);
        cfg.hudAnchor = str(root, "hudAnchor", "crosshair_right");
        cfg.hudOffsetX = clamp(intOf(root, "hudOffsetX", 12), -800, 800);
        cfg.hudOffsetY = clamp(intOf(root, "hudOffsetY", -24), -800, 800);
            cfg.chainInteractAll = bool(root, "chainInteractAll", false);
            cfg.leafDropCapture = bool(root, "leafDropCapture", true);
            cfg.leafInstantSweep = bool(root, "leafInstantSweep", false);
            cfg.previewAlpha = clamp(intOf(root, "previewAlpha", 72), 0, 255);
            cfg.previewLimit = clamp(intOf(root, "previewLimit", 2048), 0, 65536);
            cfg.incrementalPreview = bool(root, "incrementalPreview", false);

            JsonElement groupsElement = root.get("groups");

            if (groupsElement != null && groupsElement.isJsonArray())
            {
                cfg.groups.clear();

                for (JsonElement element : groupsElement.getAsJsonArray())
                {
                    if (!element.isJsonObject())
                    {
                        continue;
                    }

                    JsonObject g = element.getAsJsonObject();
                    ChainGroup group = new ChainGroup(str(g, "id", "group"));
                    group.normal = bool(g, "normal", true);
                    group.blast = bool(g, "blast", true);

                    JsonElement blocks = g.get("blocks");

                    if (blocks != null && blocks.isJsonArray())
                    {
                        for (JsonElement b : blocks.getAsJsonArray())
                        {

                            if (b.isJsonPrimitive())
                            {
                                group.blocks.add(b.getAsString());
                            }
                        }
                    }

                    JsonElement tags = g.get("tags");

                    if (tags != null && tags.isJsonArray())
                    {
                        for (JsonElement t : tags.getAsJsonArray())
                        {
                            if (t.isJsonPrimitive())
                            {
                                group.tags.add(t.getAsString());
                            }
                        }
                    }

                    if (!group.isEmpty())
                    {
                        cfg.groups.add(group);
                    }
                }
            }

            JsonElement forceUpdate = root.get("forceUpdate");

            if (forceUpdate != null && forceUpdate.isJsonObject())
            {
                JsonObject fu = forceUpdate.getAsJsonObject();
                cfg.forceUpdate.blocks().clear();
                cfg.forceUpdate.tags().clear();
                readEntries(fu.get("blocks"), cfg.forceUpdate.blocks());
                readEntries(fu.get("tags"), cfg.forceUpdate.tags());
                cfg.forceUpdate.invalidate();
            }

            JsonElement bypass = root.get("bypassToolCheck");

            if (bypass != null && bypass.isJsonObject())
            {
                JsonObject by = bypass.getAsJsonObject();
                cfg.bypassToolCheck.blocks().clear();
                cfg.bypassToolCheck.tags().clear();
                readEntries(by.get("blocks"), cfg.bypassToolCheck.blocks());
                readEntries(by.get("tags"), cfg.bypassToolCheck.tags());
                cfg.bypassToolCheck.invalidate();
            }

            JsonElement forceBreak = root.get("forceBreak");

            if (forceBreak != null && forceBreak.isJsonObject())
            {
                JsonObject fb = forceBreak.getAsJsonObject();
                cfg.forceBreak.blocks().clear();
                cfg.forceBreak.tags().clear();
                readEntries(fb.get("blocks"), cfg.forceBreak.blocks());
                readEntries(fb.get("tags"), cfg.forceBreak.tags());
                cfg.forceBreak.invalidate();
            }

            cfg.oreScanRadius = clamp(intOf(root, "oreScanRadius", 0), 0, 8);

            cfg.oreFamily = bool(root, "oreFamily", true);
        }
        catch (Exception e)
        {
            return XocConfig.defaults();
        }

        sanitize(cfg);

        return cfg;
    }

    public static boolean sanitize(XocConfig cfg)
    {
        if (cfg == null)
        {
            return false;
        }

        int[] flag = new int[1];

        if (cfg.mode == null)
        {
            cfg.mode = ChainMode.NORMAL;
            flag[0] = 1;
        }

        if (cfg.shapeKind == null)
        {
            cfg.shapeKind = ShapeKind.SMALL_TUNNEL;
            flag[0] = 1;
        }

        cfg.miningCooldownTicks = clamp(cfg.miningCooldownTicks, 0, 72000, flag);
        cfg.normalMaxBlocks = clamp(cfg.normalMaxBlocks, 1, 500000, flag);
        cfg.blastChunkRadius = clamp(cfg.blastChunkRadius, 0, 16, flag);
        cfg.blastWarnThreshold = clamp(cfg.blastWarnThreshold, 0, 1_000_000, flag);
        cfg.blastConfirmMinTicks = clamp(cfg.blastConfirmMinTicks, 0, 200, flag);
        cfg.shapeMaxDistance = clamp(cfg.shapeMaxDistance, 1, 256, flag);
        cfg.shapeWidth = clamp(cfg.shapeWidth, 1, ShapeSpec.MAX_SIDE, flag);
        cfg.shapeHeight = clamp(cfg.shapeHeight, 1, ShapeSpec.MAX_SIDE, flag);
        cfg.blocksPerTick = clamp(cfg.blocksPerTick, 1, 4096, flag);
        cfg.tickBudgetMs = clamp(cfg.tickBudgetMs, 1, 100, flag);
        cfg.toolDurabilityReserve = clamp(cfg.toolDurabilityReserve, 0, 1024, flag);
        cfg.undoWindowTicks = clamp(cfg.undoWindowTicks, 0, 72000, flag);
        cfg.previewAlpha = clamp(cfg.previewAlpha, 0, 255, flag);
        cfg.previewLimit = clamp(cfg.previewLimit, 0, 65536, flag);

        if (!cfg.fastBreak)
        {
            cfg.fastBreak = true;
            flag[0] = 1;
        }

        List<ChainGroup> kept = new ArrayList<>(Math.min(cfg.groups.size(), MAX_GROUPS));

        for (ChainGroup group : cfg.groups)
        {
            if (group == null || kept.size() >= MAX_GROUPS)
            {
                flag[0] = 1;
                continue;
            }

            String id = group.id == null ? "" : group.id.trim();

            if (id.isEmpty())
            {
                id = "group";
            }

            if (id.length() > MAX_GROUP_NAME)
            {
                id = id.substring(0, MAX_GROUP_NAME);
            }

            if (!id.equals(group.id))
            {
                group.id = id;
                flag[0] = 1;
            }

            if (sanitizeEntries(group.blocks, flag))
            {
                flag[0] = 1;
            }

            if (sanitizeEntries(group.tags, flag))
            {
                flag[0] = 1;
            }

            group.invalidate();

            if (group.isEmpty())
            {

                flag[0] = 1;
                continue;
            }

            kept.add(group);
        }

        if (kept.size() != cfg.groups.size())
        {
            cfg.groups.clear();
            cfg.groups.addAll(kept);
            flag[0] = 1;
        }

        if (sanitizeEntries(cfg.forceUpdate.blocks(), flag))
        {
            flag[0] = 1;
        }

        if (sanitizeEntries(cfg.forceUpdate.tags(), flag))
        {
            flag[0] = 1;
        }

        if (sanitizeEntries(cfg.bypassToolCheck.blocks(), flag))
        {
            flag[0] = 1;
        }

        if (sanitizeEntries(cfg.bypassToolCheck.tags(), flag))
        {
            flag[0] = 1;
        }

        if (sanitizeEntries(cfg.forceBreak.blocks(), flag))
        {
            flag[0] = 1;
        }

        if (sanitizeEntries(cfg.forceBreak.tags(), flag))
        {
            flag[0] = 1;
        }

        cfg.oreScanRadius = Math.max(0, Math.min(8, cfg.oreScanRadius));

        cfg.invalidateCaches();

        return flag[0] != 0;
    }

    private static boolean sanitizeEntries(List<String> entries, int[] flag)
    {
        boolean changed = false;
        Set<String> seen = new HashSet<>(Math.max(16, entries.size() * 2));
        List<String> out = new ArrayList<>(Math.min(entries.size(), MAX_ENTRIES_PER_LIST));

        for (String raw : entries)
        {
            if (raw == null)
            {
                changed = true;
                continue;
            }

            String value = raw.trim();

            if (value.isEmpty())
            {
                changed = true;
                continue;
            }

            if (value.length() > MAX_ENTRY_LENGTH)
            {
                value = value.substring(0, MAX_ENTRY_LENGTH);
                changed = true;
            }

            if (ResourceLocation.tryParse(value) == null)
            {
                changed = true;
                continue;
            }

            if (!seen.add(value))
            {
                changed = true;
                continue;
            }

            if (out.size() >= MAX_ENTRIES_PER_LIST)
            {
                changed = true;
                continue;
            }

            out.add(value);
        }

        if (changed)
        {
            entries.clear();
            entries.addAll(out);
        }

        return changed;
    }

    private static void readEntries(JsonElement element, List<String> target)
    {
        if (element == null || !element.isJsonArray())
        {
            return;
        }

        for (JsonElement entry : element.getAsJsonArray())
        {
            if (entry.isJsonPrimitive())
            {
                target.add(entry.getAsString());
            }
        }
    }

    private static int clamp(int value, int min, int max, int[] flag)
    {
        int clamped = clamp(value, min, max);

        if (clamped != value)
        {
            flag[0] = 1;
        }

        return clamped;
    }

    private static int intOf(JsonObject object, String key, int fallback)
    {
        JsonElement element = object.get(key);

        if (element == null || !element.isJsonPrimitive())
        {
            return fallback;
        }

        try
        {
            return element.getAsInt();
        }
        catch (NumberFormatException | UnsupportedOperationException e)
        {

            return fallback;
        }
    }

    private static boolean bool(JsonObject object, String key, boolean fallback)
    {
        JsonElement element = object.get(key);

        if (element == null || !element.isJsonPrimitive())
        {
            return fallback;
        }

        try
        {
            return element.getAsBoolean();
        }
        catch (UnsupportedOperationException e)
        {
            return fallback;
        }
    }

    private static String str(JsonObject object, String key, String fallback)
    {
        JsonElement element = object.get(key);

        if (element == null || !element.isJsonPrimitive())
        {
            return fallback;
        }

        try
        {
            return element.getAsString();
        }
        catch (UnsupportedOperationException e)
        {
            return fallback;
        }
    }

    private static int clamp(int value, int min, int max)
    {
        return Math.max(min, Math.min(max, value));
    }
}
