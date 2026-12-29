package com.xiuming.xomnichain.client.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xiuming.xcore.config.ConfigSchema;
import com.xiuming.xcore.config.OptionKind;
import com.xiuming.xcore.config.OptionSpec;

public final class XocConfigMigration
{
    private XocConfigMigration()
    {
    }

    public static String migrateFile(Path oldFile) throws IOException
    {
        String text = new String(Files.readAllBytes(oldFile), StandardCharsets.UTF_8);
        JsonElement root = new JsonParser().parse(text);

        if (!root.isJsonObject())
        {
            throw new IllegalArgumentException("旧配置根节点不是 object");
        }

        return migrate(root.getAsJsonObject());
    }

    public static boolean looksOld(JsonObject root)
    {
        if (root == null)
        {
            return false;
        }

        if (root.has("_configVersion") || root.has("undoWindowTicks") || root.has("forceUpdate")
                || root.has("oresBlocks") || root.has("oresTags"))
        {
            return true;
        }

        for (String key : root.entrySet().stream().map(java.util.Map.Entry::getKey).toList())
        {
            for (int i = 0; i < key.length(); i++)
            {
                if (Character.isUpperCase(key.charAt(i)))
                {
                    return true;
                }
            }
        }

        return false;
    }

    public static String migrate(JsonObject oldRoot)
    {
        ConfigSchema schema = XocConfigSchema.create();
        JsonObject out = new JsonObject();
        JsonArray oldGroups = null;
        JsonArray oldForceGroups = null;
        JsonArray oldForceUpdate = null;
        Integer undoWindowTicks = null;
        JsonElement explicitUndoSeconds = null;

        for (String key : new ArrayList<>(oldRoot.entrySet().stream().map(java.util.Map.Entry::getKey).toList()))
        {
            JsonElement value = oldRoot.get(key);

            if (key.startsWith("_") || value == null || value.isJsonNull())
            {
                continue;
            }

            if ("groups".equals(key))
            {
                oldGroups = asArray(value);
                continue;
            }

            if ("forceUpdateGroups".equals(key))
            {
                oldForceGroups = asArray(value);
                continue;
            }

            if ("forceUpdate".equals(key))
            {
                oldForceUpdate = asArray(value);
                continue;
            }

            if ("undoWindowTicks".equals(key))
            {
                if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber())
                {
                    undoWindowTicks = Integer.valueOf(value.getAsInt());
                }
                continue;
            }

            if ("undoWindowSeconds".equals(key))
            {
                explicitUndoSeconds = value;
            }

            String newId = camelToSnake(key);
            OptionSpec spec = schema.find(newId);

            if (spec == null)
            {
                continue;
            }

            JsonElement converted = convert(spec, value);

            if (converted != null)
            {
                out.add(newId, converted);
            }
        }

        if (oldGroups != null)
        {
            out.add("groups", XocChainGroups.toStructuredJson(XocChainGroups.parse(oldGroups), false));
        }
        else
        {
            List<XocChainGroups.Group> legacy = XocChainGroups.fromLegacyOptions(oldRoot);

            if (!legacy.isEmpty())
            {
                out.add("groups", XocChainGroups.toStructuredJson(legacy, false));
            }
        }

        if (oldForceGroups != null && oldForceGroups.size() > 0)
        {
            out.add("force_update_groups", XocChainGroups.toStructuredJson(XocChainGroups.parse(oldForceGroups), true));
        }
        else if (oldForceUpdate != null && oldForceUpdate.size() > 0)
        {
            List<XocChainGroups.Group> migrated = new ArrayList<>();
            XocChainGroups.Group group = new XocChainGroups.Group("forceUpdate");
            group.normal = true;
            group.blast = true;

            for (JsonElement item : oldForceUpdate)
            {
                if (item == null || !item.isJsonPrimitive())
                {
                    continue;
                }

                String id = item.getAsString().trim();

                if (id.startsWith("#"))
                {
                    group.tags.add(id.substring(1));
                }
                else if (!id.isEmpty())
                {
                    group.blocks.add(id);
                }
            }

            migrated.add(group);
            out.add("force_update_groups", XocChainGroups.toStructuredJson(migrated, true));
        }

        if (explicitUndoSeconds == null && undoWindowTicks != null && !out.has("undo_window_seconds"))
        {
            int seconds = Math.max(0, Math.min(60, undoWindowTicks.intValue() / 20));
            out.addProperty("undo_window_seconds", seconds);
        }

        return out.toString();
    }

    public static String legacyKeybindText(JsonElement value)
    {
        String text = primitiveText(value);

        if (text == null)
        {
            return null;
        }

        text = text.trim();
        return text.isEmpty() ? null : text.replace(',', '+');
    }

    public static String upgradeOptions(String json)
    {
        if (json == null)
        {
            return null;
        }

        try
        {
            JsonElement parsed = new JsonParser().parse(json);

            if (!parsed.isJsonObject())
            {
                return json;
            }

            JsonObject root = parsed.getAsJsonObject();

            if (looksOld(root))
            {
                return migrate(root);
            }

            upgradeGroups(root, "groups", false);
            upgradeGroups(root, "force_update_groups", true);
            return root.toString();
        }
        catch (Throwable ignored)
        {
            return json;
        }
    }

    private static void upgradeGroups(JsonObject root, String key, boolean force)
    {
        JsonElement raw = root.get(key);

        if (raw == null || raw.isJsonNull())
        {
            return;
        }

        JsonElement arrayElement = raw;

        if (raw.isJsonPrimitive())
        {
            try
            {
                arrayElement = new JsonParser().parse(raw.getAsString());
            }
            catch (Throwable ignored)
            {
                return;
            }
        }

        if (arrayElement == null || !arrayElement.isJsonArray())
        {
            return;
        }

        JsonArray array = arrayElement.getAsJsonArray();

        if (!isLegacyGroupArray(array))
        {
            return;
        }

        root.add(key, XocChainGroups.toStructuredJson(XocChainGroups.parse(array), force));
    }

    private static boolean isLegacyGroupArray(JsonArray array)
    {
        for (JsonElement element : array)
        {
            if (!element.isJsonObject())
            {
                continue;
            }

            JsonObject object = element.getAsJsonObject();
            JsonElement tags = object.get("tags");
            JsonElement blocks = object.get("blocks");

            if ((tags != null && !tags.isJsonObject()) || (blocks != null && !blocks.isJsonObject()))
            {
                return true;
            }

            if (!object.has("tags") && object.has("normal"))
            {
                return true;
            }
        }

        return false;
    }

    private static JsonElement convert(OptionSpec spec, JsonElement value)
    {
        if (spec.kind() == OptionKind.KEYBIND)
        {
            String text = legacyKeybindText(value);
            return text == null ? null : new com.google.gson.JsonPrimitive(text);
        }

        if (spec.kind() == OptionKind.ENUM)
        {
            String text = primitiveText(value);

            if (text == null)
            {
                return null;
            }

            String id = text.trim().toLowerCase(Locale.ROOT);

            if (spec.enumNames().contains(id))
            {
                return new com.google.gson.JsonPrimitive(id);
            }

            for (String name : spec.enumNames())
            {
                if (name.replace("_", "").equals(id.replace("_", "")))
                {
                    return new com.google.gson.JsonPrimitive(name);
                }
            }

            return null;
        }

        if (spec.kind() == OptionKind.LIST || spec.kind() == OptionKind.STRING_LIST)
        {
            JsonArray array = asArray(value);
            return array == null ? null : array;
        }

        return value;
    }

    private static String primitiveText(JsonElement value)
    {
        if (value == null || value.isJsonNull())
        {
            return null;
        }

        if (value.isJsonPrimitive())
        {
            return value.getAsString();
        }

        if (value.isJsonObject())
        {
            JsonObject object = value.getAsJsonObject();

            for (String key : new String[] { "value", "id", "name", "keys" })
            {
                if (object.has(key) && object.get(key).isJsonPrimitive())
                {
                    return object.get(key).getAsString();
                }
            }
        }

        return null;
    }

    private static JsonArray asArray(JsonElement value)
    {
        if (value == null || value.isJsonNull())
        {
            return null;
        }

        if (value.isJsonArray())
        {
            return value.getAsJsonArray();
        }

        if (value.isJsonPrimitive())
        {
            String text = value.getAsString().trim();

            if (text.startsWith("["))
            {
                try
                {
                    JsonElement parsed = new JsonParser().parse(text);

                    if (parsed.isJsonArray())
                    {
                        return parsed.getAsJsonArray();
                    }
                }
                catch (RuntimeException ignored)
                {

                }
            }

            JsonArray array = new JsonArray();

            for (String part : text.split(","))
            {
                String trimmed = part.trim();

                if (!trimmed.isEmpty())
                {
                    array.add(new com.google.gson.JsonPrimitive(trimmed));
                }
            }

            return array;
        }

        return null;
    }

    public static String camelToSnake(String name)
    {
        StringBuilder out = new StringBuilder();

        for (int i = 0; i < name.length(); i++)
        {
            char c = name.charAt(i);

            if (Character.isUpperCase(c))
            {
                if (out.length() > 0)
                {
                    out.append('_');
                }

                out.append(Character.toLowerCase(c));
            }
            else
            {
                out.append(c);
            }
        }

        return out.toString();
    }
}
