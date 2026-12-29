package com.xiuming.xomnichain.client.config;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xiuming.xcore.config.ConfigGroup;
import com.xiuming.xcore.config.ConfigSchema;
import com.xiuming.xcore.config.JsonConfigStore;
import com.xiuming.xcore.config.KeybindSettings;
import com.xiuming.xcore.config.OptionFlag;
import com.xiuming.xcore.config.OptionKind;
import com.xiuming.xcore.config.OptionSpec;
import com.xiuming.xcore.config.StructuredListValue;
import com.xiuming.xomnichain.config.ConfigIO;
import com.xiuming.xomnichain.config.XocConfig;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class XocSelfCheck
{
    private static final Logger LOGGER = LogManager.getLogger("xomnichain.selftest");

    public record Result(List<String> failures, int checks, int options)
    {
        public boolean ok()
        {
            return this.failures.isEmpty();
        }

        public String summary()
        {
            return (this.ok() ? "PASS" : "FAIL") + " checks=" + this.checks + " options=" + this.options
                    + (this.ok() ? "" : " failures=" + this.failures.size());
        }
    }

    private XocSelfCheck()
    {
    }

    public static Result runAndLog()
    {
        Result result = run();

        if (result.ok())
        {
            LOGGER.info("[xoc-selftest] {}", result.summary());
        }
        else
        {
            LOGGER.error("[xoc-selftest] {}", result.summary());

            for (String failure : result.failures())
            {
                LOGGER.error("[xoc-selftest]   {}", failure);
            }
        }

        return result;
    }

    public static Result run()
    {
        return run(XocConfigSchema.create(), XocConfigManager.jsonStore());
    }

    public static Result run(ConfigSchema schema, JsonConfigStore store)
    {
        List<String> failures = new ArrayList<>();
        int checks = 0;
        List<OptionSpec> options = schema.options();

        checks++;

        for (OptionSpec spec : options)
        {
            if (spec.labelKey() == null || spec.labelKey().isEmpty())
            {
                failures.add("option without label key: " + spec.id());
            }

            if (spec.kind() == OptionKind.ACTION && spec.action() == null)
            {
                failures.add("ACTION option without callback: " + spec.id());
            }

            if (spec.kind() == OptionKind.KEYBIND && spec.defaultValue().kind() != OptionKind.KEYBIND)
            {
                failures.add("KEYBIND option without default chord: " + spec.id());
            }
        }

        long tabs = schema.groups().stream().map(ConfigGroup::categoryId)
                .filter(value -> value != null && !value.isEmpty()).distinct().count();

        if (tabs != 9)
        {
            failures.add("expected 9 left category tabs, got " + tabs);
        }

        for (String id : new String[] { "groups", "force_update_groups" })
        {
            boolean force = "force_update_groups".equals(id);
            OptionSpec spec = schema.find(id);

            if (spec == null || spec.kind() != OptionKind.STRUCTURED_LIST || spec.itemSchema() == null)
            {
                failures.add("structured group option missing: " + id);
                continue;
            }

            ConfigSchema item = spec.itemSchema();
            OptionSpec title = item.find(spec.titleFieldId());

            if (title == null || title.kind() != OptionKind.STRING || title.has(OptionFlag.HIDDEN))
            {
                failures.add("structured group title field invalid: " + id);
            }

            String[] fields = force
                    ? new String[] { "name", "enabled", "tags", "blocks", "names" }
                    : new String[] { "name", "normal", "blast", "tags", "blocks", "names" };

            for (String field : fields)
            {
                if (item.find(field) == null)
                {
                    failures.add("structured group field missing: " + id + "." + field);
                }
            }

            for (String field : new String[] { "tags", "blocks" })
            {
                OptionSpec list = item.find(field);

                if (list != null && list.listModeVisible())
                {
                    failures.add("structured group list should hide the mode button: " + id + "." + field);
                }
            }

            List<XocChainGroups.Group> parsed = XocChainGroups.fromStructured(
                    spec.defaultValue().asStructuredList(), force);
            StructuredListValue roundTrip = XocChainGroups.toStructured(parsed, force);

            if (!roundTrip.equals(spec.defaultValue().asStructuredList()))
            {
                failures.add("group structured round trip unstable: " + id);
            }
        }

        checks++;
        try
        {
            String once = ConfigIO.toJson(XocConfig.defaults());
            String twice = ConfigIO.toJson(ConfigIO.fromJson(once));

            if (!once.equals(twice))
            {
                failures.add("ConfigIO round trip is not stable");
            }
        }
        catch (Throwable t)
        {
            failures.add("ConfigIO round trip threw: " + t);
        }

        checks++;
        JsonObject zh = lang("zh_cn");
        JsonObject en = lang("en_us");

        if (zh == null || en == null)
        {
            failures.add("lang resource missing (zh_cn/en_us)");
        }
        else
        {
            checkSchemaLang(zh, en, schema, failures);

            for (String id : new String[] { "groups", "force_update_groups" })
            {
                OptionSpec spec = schema.find(id);

                if (spec != null && spec.itemSchema() != null)
                {
                    checkSchemaLang(zh, en, spec.itemSchema(), failures);
                }
            }

            for (String key : new String[] {
                    "xomnichain.gui.group.basic", "xomnichain.gui.group.normal",
                    "xomnichain.gui.group.blast", "xomnichain.gui.group.enabled",
                    "xomnichain.gui.group.new_hint" })
            {
                checkLang(zh, en, key, failures);
            }
        }

        checks++;
        try
        {
            JsonObject old = JsonParser.parseString("{"
                    + "\"_configVersion\":3,"
                    + "\"openConfigGui\":\"X,D\","
                    + "\"cancelChain\":{\"keys\":\"LEFT_CONTROL,C\"},"
                    + "\"undoWindowTicks\":200,"
                    + "\"forceBreak\":[\"minecraft:bedrock\"],"
                    + "\"groups\":[{\"name\":\"矿物\",\"normal\":true,\"blast\":false,"
                    + "\"tags\":[\"c:ores\"],\"blocks\":[\"#minecraft:stone_ore\"],\"names\":[]}],"
                    + "\"forceUpdate\":[\"#minecraft:sand\",\"minecraft:gravel\"]"
                    + "}").getAsJsonObject();
            JsonObject migrated = JsonParser.parseString(XocConfigMigration.migrate(old)).getAsJsonObject();

            if (!"X+D".equals(migrated.get("open_config_gui").getAsString()))
            {
                failures.add("migration chord failed: " + migrated.get("open_config_gui"));
            }

            if (!"LEFT_CONTROL+C".equals(migrated.get("cancel_chain").getAsString()))
            {
                failures.add("migration legacy key object failed: " + migrated.get("cancel_chain"));
            }

            if (!migrated.has("undo_window_seconds") || migrated.get("undo_window_seconds").getAsInt() != 10)
            {
                failures.add("migration undoWindowTicks failed: " + migrated.get("undo_window_seconds"));
            }

            JsonObject firstGroup = arrayObject(migrated, "groups");

            if (firstGroup == null || !"ores".equals(textOf(firstGroup, "name"))
                    || !listHas(firstGroup, "tags", "c:ores")
                    || listHas(firstGroup, "blocks", "#minecraft:stone_ore")
                    || !listHas(firstGroup, "tags", "minecraft:stone_ore"))
            {
                failures.add("migration structured groups failed: " + migrated.get("groups"));
            }

            JsonObject firstForce = arrayObject(migrated, "force_update_groups");

            if (firstForce == null || !"forceUpdate".equals(textOf(firstForce, "name"))
                    || !firstForce.get("enabled").getAsBoolean()
                    || !listHas(firstForce, "tags", "minecraft:sand")
                    || !listHas(firstForce, "blocks", "minecraft:gravel"))
            {
                failures.add("migration forceUpdate failed: " + migrated.get("force_update_groups"));
            }

            if (migrated.has("forceUpdate") || migrated.has("openConfigGui"))
            {
                failures.add("migration left legacy keys behind");
            }
        }
        catch (Throwable t)
        {
            failures.add("migration sample threw: " + t);
        }

        checks++;
        try
        {
            JsonObject snake = new JsonObject();
            snake.addProperty("groups",
                    "[{\"name\":\"ores\",\"normal\":true,\"blast\":false,"
                            + "\"tags\":[\"c:ores\"],\"blocks\":[],\"names\":[]}]");
            snake.addProperty("force_update_groups",
                    "[{\"name\":\"force\",\"normal\":true,\"blast\":false,"
                            + "\"tags\":[\"#minecraft:sand\"],\"blocks\":[\"minecraft:gravel\"],\"names\":[]}]");
            snake.addProperty("keybind_repair_revision", 1);
            JsonObject upgraded = JsonParser.parseString(XocConfigMigration.upgradeOptions(snake.toString()))
                    .getAsJsonObject();
            JsonObject group = arrayObject(upgraded, "groups");
            JsonObject force = arrayObject(upgraded, "force_update_groups");

            if (!upgraded.get("groups").isJsonArray() || group == null
                    || !(group.get("tags").isJsonObject())
                    || !"ores".equals(textOf(group, "name"))
                    || !listHas(group, "tags", "c:ores"))
            {
                failures.add("1.5.0 groups string upgrade failed: " + upgraded.get("groups"));
            }

            if (!upgraded.get("force_update_groups").isJsonArray() || force == null
                    || !force.get("enabled").getAsBoolean()
                    || !listHas(force, "tags", "minecraft:sand")
                    || !listHas(force, "blocks", "minecraft:gravel"))
            {
                failures.add("1.5.0 force groups upgrade failed: " + upgraded.get("force_update_groups"));
            }
        }
        catch (Throwable t)
        {
            failures.add("1.5.0 upgrade sample threw: " + t);
        }

        checks++;
        {
            List<XocChainGroups.Group> two = new ArrayList<>();
            XocChainGroups.Group first = new XocChainGroups.Group("a");
            XocChainGroups.Group second = new XocChainGroups.Group("b");
            two.add(first);
            two.add(second);

            if (!"xomnichain.gui.group.name_empty".equals(XocChainGroups.validateName(two, first, " ")))
            {
                failures.add("empty group name was accepted");
            }

            if (!"xomnichain.gui.group.name_duplicate".equals(XocChainGroups.validateName(two, first, "b")))
            {
                failures.add("duplicate group name was accepted");
            }

            if (XocChainGroups.validateName(two, first, "a") != null
                    || XocChainGroups.validateName(two, first, "renamed") != null)
            {
                failures.add("valid group name was rejected");
            }
        }

        checks++;

        if (store != null)
        {
            for (String id : new String[] { "groups", "force_update_groups" })
            {
                boolean force = "force_update_groups".equals(id);
                StructuredListValue value = store.get(id).asStructuredList();
                StructuredListValue roundTrip = XocChainGroups.toStructured(
                        XocChainGroups.fromStructured(value, force), force);

                if (!roundTrip.equals(value))
                {
                    failures.add("stored group round trip unstable: " + id);
                }
            }

            if (store.loadFailed())
            {
                failures.add("config file failed to load");
            }

            if (store.get("keybind_repair_revision").asInt() < 1)
            {
                failures.add("legacy keybind repair marker missing");
            }
        }
        else
        {
            failures.add("config manager store is null");
        }

        checks++;
        KeybindSettings bindSettings = XocConfigManager.keybindSettings();

        if (!bindSettings.allowExtraKeys())
        {
            failures.add("X-OmniChain keybinds should allow extra keys (TAB+SHIFT)");
        }

        if (bindSettings.orderSensitive())
        {
            failures.add("X-OmniChain keybinds should not be order sensitive");
        }

        return new Result(failures, checks, options.size());
    }

    private static void checkSchemaLang(JsonObject zh, JsonObject en, ConfigSchema schema, List<String> failures)
    {
        for (ConfigGroup group : schema.groups())
        {

            if (schema.optionsOf(group.id()).isEmpty())
            {
                continue;
            }

            checkLang(zh, en, group.labelKey(), failures);
            checkLang(zh, en, group.categoryLabelKey(), failures);
        }

        for (OptionSpec spec : schema.options())
        {
            checkLang(zh, en, spec.labelKey(), failures);

            for (String comment : spec.comments())
            {
                checkLang(zh, en, comment, failures);
            }

            for (String label : spec.enumLabels())
            {
                checkLang(zh, en, label, failures);
            }

            if (spec.actionLabel() != null && !spec.actionLabel().isEmpty())
            {
                checkLang(zh, en, spec.actionLabel(), failures);
            }

            if (spec.kind() == OptionKind.STRUCTURED_LIST)
            {
                checkLang(zh, en, spec.newItemTitleKey(), failures);
                checkLang(zh, en, spec.newItemHintKey(), failures);
            }
        }
    }

    private static JsonObject arrayObject(JsonObject root, String field)
    {
        JsonElement element = root.get(field);

        if (element == null || !element.isJsonArray())
        {
            return null;
        }

        JsonArray array = element.getAsJsonArray();
        return array.size() == 0 || !array.get(0).isJsonObject() ? null : array.get(0).getAsJsonObject();
    }

    private static String textOf(JsonObject object, String field)
    {
        JsonElement element = object.get(field);
        return element != null && element.isJsonPrimitive() ? element.getAsString() : null;
    }

    private static boolean listHas(JsonObject object, String field, String expected)
    {
        JsonElement element = object.get(field);

        if (element == null || !element.isJsonObject())
        {
            return false;
        }

        JsonElement entries = element.getAsJsonObject().get("entries");

        if (entries == null || !entries.isJsonArray())
        {
            return false;
        }

        for (JsonElement entry : entries.getAsJsonArray())
        {
            if (entry.isJsonPrimitive() && expected.equals(entry.getAsString()))
            {
                return true;
            }
        }

        return false;
    }

    private static void checkLang(JsonObject zh, JsonObject en, String key, List<String> failures)
    {
        if (key == null || key.isEmpty())
        {
            return;
        }

        if (!zh.has(key))
        {
            failures.add("zh_cn missing " + key);
        }

        if (!en.has(key))
        {
            failures.add("en_us missing " + key);
        }
    }

    private static JsonObject lang(String code)
    {
        String path = "/assets/xomnichain/lang/" + code + ".json";

        try (InputStream stream = XocSelfCheck.class.getResourceAsStream(path))
        {
            if (stream == null)
            {
                return null;
            }

            byte[] bytes = stream.readAllBytes();
            JsonElement parsed = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
            return parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }
}
