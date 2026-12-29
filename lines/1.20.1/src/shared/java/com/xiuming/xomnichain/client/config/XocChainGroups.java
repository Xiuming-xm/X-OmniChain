package com.xiuming.xomnichain.client.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xiuming.xcore.config.ListValue;
import com.xiuming.xcore.config.OptionValue;
import com.xiuming.xcore.config.StructuredListValue;

public final class XocChainGroups
{
    public static final class Group
    {
        public String name;
        public boolean normal = true;
        public boolean blast = true;
        public final List<String> tags = new ArrayList<>();
        public final List<String> blocks = new ArrayList<>();
        public final List<String> names = new ArrayList<>();

        public Group(String name)
        {
            this.name = name == null ? "" : name;
        }
    }

    private static final Set<String> BUILT_IN = Set.of("ores", "logs", "leaves", "stone");

    private XocChainGroups()
    {
    }

    public static List<Group> defaults(boolean dualMode)
    {
        List<Group> groups = new ArrayList<>();

        if (!dualMode)
        {
            return groups;
        }

        Group ores = new Group("ores");
        ores.tags.add("c:ores");
        ores.tags.add("forge:ores");
        ores.blocks.add("minecraft:ancient_debris");
        groups.add(ores);

        Group stone = new Group("stone");
        stone.normal = true;
        stone.blast = false;

        for (String id : new String[] { "minecraft:stone", "minecraft:deepslate", "minecraft:netherrack",
                "minecraft:end_stone", "minecraft:tuff", "minecraft:andesite", "minecraft:diorite",
                "minecraft:granite", "minecraft:calcite", "minecraft:blackstone", "minecraft:basalt" })
        {
            stone.blocks.add(id);
        }

        groups.add(stone);
        return groups;
    }

    public static String defaultJson(boolean dualMode)
    {
        return toJson(defaults(dualMode));
    }

    public static boolean isBuiltIn(String name)
    {
        return BUILT_IN.contains(name);
    }

    public static String validateName(List<Group> groups, Group target, String name)
    {
        if (name == null || name.trim().isEmpty())
        {
            return "xomnichain.gui.group.name_empty";
        }

        for (Group group : groups)
        {
            if (group != target && group.name.equals(name.trim()))
            {
                return "xomnichain.gui.group.name_duplicate";
            }
        }

        return null;
    }

    public static String canonicalName(String name)
    {
        if (name == null)
        {
            return "group";
        }

        return switch (name)
        {
            case "矿物" -> "ores";
            case "木头" -> "logs";
            case "树叶" -> "leaves";
            case "石头" -> "stone";
            default -> name;
        };
    }

    public static List<Group> parse(String json, boolean dualMode)
    {
        if (json == null || json.trim().isEmpty())
        {
            return defaults(dualMode);
        }

        try
        {
            JsonElement root = new JsonParser().parse(json);

            if (!root.isJsonArray())
            {
                return defaults(dualMode);
            }

            return parse(root.getAsJsonArray());
        }
        catch (RuntimeException ignored)
        {
            return defaults(dualMode);
        }
    }

    public static List<Group> parse(JsonArray array)
    {
        List<Group> groups = new ArrayList<>();

        if (array == null)
        {
            return groups;
        }

        for (JsonElement element : array)
        {
            if (!element.isJsonObject())
            {
                continue;
            }

            JsonObject object = element.getAsJsonObject();
            String name = object.has("name") && object.get("name").isJsonPrimitive()
                    ? object.get("name").getAsString() : "group";
            Group group = new Group(canonicalName(name));
            group.normal = !object.has("normal") || object.get("normal").getAsBoolean();
            group.blast = !object.has("blast") || object.get("blast").getAsBoolean();
            readList(object.get("tags"), group.tags, true);
            readList(object.get("blocks"), group.blocks, false);
            readList(object.get("names"), group.names, false);
            groups.add(group);
        }

        return groups;
    }

    private static void readList(JsonElement element, List<String> target, boolean tagOnly)
    {
        if (element == null || element.isJsonNull())
        {
            return;
        }

        List<String> raw = new ArrayList<>();

        if (element.isJsonArray())
        {
            for (JsonElement item : element.getAsJsonArray())
            {
                if (item != null && item.isJsonPrimitive())
                {
                    raw.add(item.getAsString());
                }
            }
        }
        else if (element.isJsonPrimitive())
        {
            for (String part : element.getAsString().split(","))
            {
                raw.add(part);
            }
        }

        LinkedHashSet<String> unique = new LinkedHashSet<>();

        for (String value : raw)
        {
            String trimmed = value == null ? "" : value.trim();

            if (tagOnly && trimmed.startsWith("#"))
            {
                trimmed = trimmed.substring(1);
            }

            if (!trimmed.isEmpty())
            {
                unique.add(trimmed);
            }
        }

        target.addAll(unique);
    }

    public static String toJson(List<Group> groups)
    {
        JsonArray array = new JsonArray();

        for (Group group : groups)
        {
            JsonObject object = new JsonObject();
            object.addProperty("name", group.name);
            object.addProperty("normal", group.normal);
            object.addProperty("blast", group.blast);
            object.add("tags", toArray(group.tags));
            object.add("blocks", toArray(group.blocks));
            object.add("names", toArray(group.names));
            array.add(object);
        }

        return array.toString();
    }

    public static StructuredListValue toStructured(List<Group> groups, boolean force)
    {
        List<StructuredListValue.Item> items = new ArrayList<>();

        if (groups != null)
        {
            for (Group group : groups)
            {
                Map<String, OptionValue> values = new LinkedHashMap<>();
                values.put("name", OptionValue.ofString(group.name == null ? "" : group.name));

                if (force)
                {
                    values.put("enabled", OptionValue.ofBoolean(group.normal));
                }
                else
                {
                    values.put("normal", OptionValue.ofBoolean(group.normal));
                    values.put("blast", OptionValue.ofBoolean(group.blast));
                }

                values.put("tags", OptionValue.ofList(ListValue.of(ListValue.Mode.WHITELIST, normalizedTags(group))));
                values.put("blocks", OptionValue.ofList(ListValue.of(ListValue.Mode.WHITELIST, normalizedBlocks(group))));
                values.put("names", OptionValue.ofStringList(group.names));
                items.add(new StructuredListValue.Item(values));
            }
        }

        return StructuredListValue.of(items);
    }

    public static List<Group> fromStructured(StructuredListValue value, boolean force)
    {
        List<Group> groups = new ArrayList<>();

        if (value == null)
        {
            return groups;
        }

        for (StructuredListValue.Item item : value.items())
        {
            String name = item.get("name") == null ? "" : item.get("name").asString();
            Group group = new Group(name.trim().isEmpty() ? "group" : name);

            if (force)
            {
                group.normal = item.get("enabled") == null || item.get("enabled").asBoolean();
                group.blast = false;
            }
            else
            {
                group.normal = item.get("normal") == null || item.get("normal").asBoolean();
                group.blast = item.get("blast") == null || item.get("blast").asBoolean();
            }

            OptionValue tags = item.get("tags");

            if (tags != null)
            {
                for (String tag : tags.asListValue().entries())
                {
                    addUnique(group.tags, stripHash(tag));
                }
            }

            OptionValue blocks = item.get("blocks");

            if (blocks != null)
            {
                for (String block : blocks.asListValue().entries())
                {
                    String trimmed = block == null ? "" : block.trim();

                    if (trimmed.startsWith("#"))
                    {
                        addUnique(group.tags, trimmed.substring(1));
                    }
                    else if (!trimmed.isEmpty())
                    {
                        addUnique(group.blocks, trimmed);
                    }
                }
            }

            OptionValue names = item.get("names");

            if (names != null)
            {
                for (String nameValue : names.asList())
                {
                    if (nameValue != null && !nameValue.isEmpty())
                    {
                        group.names.add(nameValue);
                    }
                }
            }

            groups.add(group);
        }

        return groups;
    }

    public static JsonArray toStructuredJson(List<Group> groups, boolean force)
    {
        JsonArray array = new JsonArray();

        if (groups != null)
        {
            for (Group group : groups)
            {
                JsonObject object = new JsonObject();
                object.addProperty("name", group.name == null ? "" : group.name);

                if (force)
                {
                    object.addProperty("enabled", group.normal);
                }
                else
                {
                    object.addProperty("normal", group.normal);
                    object.addProperty("blast", group.blast);
                }

                object.add("tags", listJson(normalizedTags(group)));
                object.add("blocks", listJson(normalizedBlocks(group)));
                object.add("names", toArray(group.names));
                array.add(object);
            }
        }

        return array;
    }

    private static JsonObject listJson(List<String> entries)
    {
        JsonObject object = new JsonObject();
        object.addProperty("mode", "whitelist");
        object.add("entries", toArray(entries));
        return object;
    }

    private static List<String> normalizedTags(Group group)
    {
        LinkedHashSet<String> out = new LinkedHashSet<>();

        for (String tag : group.tags)
        {
            String value = stripHash(tag);

            if (!value.isEmpty())
            {
                out.add(value);
            }
        }

        for (String block : group.blocks)
        {
            String value = block == null ? "" : block.trim();

            if (value.startsWith("#") && value.length() > 1)
            {
                out.add(value.substring(1));
            }
        }

        return new ArrayList<>(out);
    }

    private static List<String> normalizedBlocks(Group group)
    {
        LinkedHashSet<String> out = new LinkedHashSet<>();

        for (String block : group.blocks)
        {
            String value = block == null ? "" : block.trim();

            if (!value.isEmpty() && !value.startsWith("#"))
            {
                out.add(value);
            }
        }

        return new ArrayList<>(out);
    }

    private static String stripHash(String value)
    {
        if (value == null)
        {
            return "";
        }

        String trimmed = value.trim();
        return trimmed.startsWith("#") ? trimmed.substring(1) : trimmed;
    }

    private static void addUnique(List<String> target, String value)
    {
        if (value != null && !value.isEmpty() && !target.contains(value))
        {
            target.add(value);
        }
    }

    private static JsonArray toArray(List<String> values)
    {
        JsonArray array = new JsonArray();

        for (String value : values)
        {
            array.add(new com.google.gson.JsonPrimitive(value));
        }

        return array;
    }

    public static List<Group> fromLegacyOptions(JsonObject oldRoot)
    {
        List<Group> groups = new ArrayList<>();

        if (!hasLegacyGroupKeys(oldRoot))
        {
            return groups;
        }

        addLegacyGroup(groups, oldRoot, "ores", "ores");
        addLegacyGroup(groups, oldRoot, "logs", "logs");
        addLegacyGroup(groups, oldRoot, "leaves", "leaves");
        addLegacyGroup(groups, oldRoot, "stone", "stone");

        if (groups.isEmpty())
        {
            return defaults(true);
        }

        return groups;
    }

    private static boolean hasLegacyGroupKeys(JsonObject root)
    {
        for (String id : new String[] { "ores", "logs", "leaves", "stone" })
        {
            if (root.has(id + "Blocks") || root.has(id + "Tags"))
            {
                return true;
            }
        }

        return false;
    }

    private static void addLegacyGroup(List<Group> groups, JsonObject root, String key, String name)
    {
        Group group = new Group(name);
        readList(root.get(key + "Tags"), group.tags, true);
        readList(root.get(key + "Blocks"), group.blocks, false);

        if (root.has(key + "Normal"))
        {
            group.normal = root.get(key + "Normal").getAsBoolean();
        }

        if (root.has(key + "Blast"))
        {
            group.blast = root.get(key + "Blast").getAsBoolean();
        }

        if (!group.tags.isEmpty() || !group.blocks.isEmpty() || !group.names.isEmpty())
        {
            groups.add(group);
        }
    }
}
