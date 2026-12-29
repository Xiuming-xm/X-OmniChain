package com.xiuming.xomnichain.client.config;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xiuming.xcore.client.KeyChordCapture;
import com.xiuming.xcore.config.ConfigSchema;
import com.xiuming.xcore.config.JsonConfigStore;
import com.xiuming.xcore.config.StructuredListValue;
import com.xiuming.xomnichain.chain.ChainMode;
import com.xiuming.xomnichain.config.ConfigIO;
import com.xiuming.xomnichain.config.XocConfig;

public final class HeadlessConfigSelfCheck
{
    private HeadlessConfigSelfCheck()
    {
    }

    public static void main(String[] args) throws Exception
    {
        Path dir = Files.createTempDirectory("xoc-headless-");
        Path xcore = dir.resolve("xcore");
        Files.createDirectories(xcore);

        JsonObject oldGroup = new JsonObject();
        oldGroup.addProperty("name", "矿物");
        oldGroup.addProperty("normal", true);
        oldGroup.addProperty("blast", true);
        oldGroup.add("tags", array("c:ores"));
        oldGroup.add("blocks", array("#minecraft:stone_ore"));
        oldGroup.add("names", new JsonArray());

        JsonObject oldForce = new JsonObject();
        oldForce.addProperty("name", "force");
        oldForce.addProperty("normal", true);
        oldForce.addProperty("blast", false);
        oldForce.add("tags", array("#minecraft:sand"));
        oldForce.add("blocks", array("minecraft:gravel"));
        oldForce.add("names", new JsonArray());

        JsonArray groups = new JsonArray();
        groups.add(oldGroup);
        JsonArray forces = new JsonArray();
        forces.add(oldForce);

        JsonObject config = new JsonObject();
        config.addProperty("groups", groups.toString());
        config.addProperty("force_update_groups", forces.toString());
        config.addProperty("cancel_chain", "");
        config.addProperty("undo_chain", "");
        config.addProperty("bypass_route", "");
        Files.writeString(xcore.resolve("xomnichain.json"), config.toString(), StandardCharsets.UTF_8);

        JsonObject legacy = new JsonObject();
        legacy.add("cancelChain", keys("LEFT_CONTROL,C"));
        legacy.add("undoChain", keys("LEFT_CONTROL,Z"));
        legacy.add("bypassRoute", keys("LEFT_CONTROL,LEFT_SHIFT,B"));
        Files.writeString(dir.resolve("xomnichain-malilib.json"), legacy.toString(), StandardCharsets.UTF_8);

        ConfigSchema schema = XocConfigSchema.create();
        JsonConfigStore store = new JsonConfigStore(schema, xcore.resolve("xomnichain.json"));
        int loaded = store.loadJson(XocConfigMigration.upgradeOptions(config.toString()));
        check(loaded >= 0, "loadJson failed");
        boolean repaired = XocKeybindRepair.repair(store, dir.resolve("xomnichain-malilib.json"), false);
        check(repaired, "keybind repair did not run");
        store.flush();

        check("LEFT_CONTROL+C".equals(store.get("cancel_chain").asString()), "cancel_chain not repaired");
        check("LEFT_CONTROL+Z".equals(store.get("undo_chain").asString()), "undo_chain not repaired");
        check("LEFT_CONTROL+LEFT_SHIFT+B".equals(store.get("bypass_route").asString()), "bypass_route did not preserve a 3-key chord");
        check(store.get("keybind_repair_revision").asInt() == 1, "repair marker missing");

        JsonConfigStore noLegacy = new JsonConfigStore(schema, xcore.resolve("no-legacy.json"));
        noLegacy.loadJson(XocConfigMigration.upgradeOptions(config.toString()));
        check(noLegacy.get("keybind_repair_revision").asInt() == 0, "fresh marker should start at 0");
        check(XocKeybindRepair.repair(noLegacy, null, false),
                "existing config without legacy file did not set repair marker");
        check(noLegacy.get("keybind_repair_revision").asInt() == 1,
                "existing config without legacy file left repair marker at 0");

        StructuredListValue storedGroups = store.get("groups").asStructuredList();
        check(storedGroups.size() == 1, "groups size=" + storedGroups.size());
        StructuredListValue.Item group = storedGroups.get(0);
        check("ores".equals(group.get("name").asString()), "group name=" + group.get("name").asString());
        check(listHas(group, "tags", "c:ores"), "group tags missing c:ores");
        check(listHas(group, "tags", "minecraft:stone_ore"), "legacy # block not moved to tags");
        check(!listHas(group, "blocks", "#minecraft:stone_ore"), "legacy # block still in blocks");

        StructuredListValue storedForces = store.get("force_update_groups").asStructuredList();
        check(storedForces.size() == 1, "force groups size=" + storedForces.size());
        StructuredListValue.Item force = storedForces.get(0);
        check("force".equals(force.get("name").asString()), "force name=" + force.get("name").asString());
        check(force.get("enabled").asBoolean(), "force enabled not set");
        check(listHas(force, "tags", "minecraft:sand"), "force tag not normalized");
        check(listHas(force, "blocks", "minecraft:gravel"), "force block missing");

        JsonObject saved = JsonParser.parseString(Files.readString(xcore.resolve("xomnichain.json")))
                .getAsJsonObject();
        check(saved.get("groups").isJsonArray(), "saved groups is not a structured array");
        check(saved.get("force_update_groups").isJsonArray(), "saved force groups is not a structured array");
        check("LEFT_CONTROL+Z".equals(saved.get("undo_chain").getAsString()), "undo_chain not persisted");

        final KeyChordCapture capture = new KeyChordCapture();
        check(!capture.hasCandidate(), "capture should start empty");
        check(capture.press(341), "capture ctrl press");
        check(capture.press(340), "capture shift press");
        check(capture.press(342), "capture alt press");
        check(capture.press(32), "capture space press");
        check(capture.press(90), "capture z press");
        check(!capture.press(90), "capture accepted a duplicate press");
        check(capture.candidate().length == 5, "capture candidate length=" + capture.candidate().length);
        check(Arrays.equals(capture.candidate(), new int[] { 341, 340, 342, 32, 90 }),
                "capture candidate order=" + Arrays.toString(capture.candidate()));

        check(!capture.press(341), "capture accepted an existing ctrl");
        check(capture.candidate().length == 5, "capture candidate changed after a repeated press");
        capture.clear();
        check(capture.candidate().length == 0 && !capture.hasCandidate(), "capture clear failed");

        check(capture.press(341), "capture replay ctrl press");
        check(capture.press(90), "capture replay z press");
        check(capture.press(340), "capture replay shift press");
        check(Arrays.equals(capture.candidate(), new int[] { 341, 90, 340 }),
                "capture replay candidate=" + Arrays.toString(capture.candidate()));
        check(!capture.press(0) && !capture.press(-1), "capture accepted an unknown key code");
        capture.clear();

        check(capture.press(341), "capture mouse ctrl press");
        check(capture.press(-100), "capture mouse press");
        check(Arrays.equals(capture.candidate(), new int[] { 341, -100 }),
                "capture mouse candidate=" + Arrays.toString(capture.candidate()));
        capture.clear();
        check(!capture.hasCandidate(), "capture mouse clear failed");

        XocConfig malformed = ConfigIO.fromJson("{\"blocksPerTick\":\"fast\",\"normalMaxBlocks\":0,"
                + "\"blastChunkRadius\":99,\"oreFamily\":null,\"mode\":\"bogus\",\"normalStep\":7,"
                + "\"shapeKind\":\"bogus\",\"groups\":5,\"forceUpdate\":{\"blocks\":[1,null,\"minecraft:stone\"]}}");
        check(malformed.blocksPerTick == 1024,
                "malformed blocksPerTick should fall back to default, got " + malformed.blocksPerTick);
        check(malformed.normalMaxBlocks == 1,
                "normalMaxBlocks=0 should clamp to 1, got " + malformed.normalMaxBlocks);
        check(malformed.blastChunkRadius == 16,
                "blastChunkRadius=99 should clamp to 16, got " + malformed.blastChunkRadius);
        check(malformed.oreFamily, "oreFamily=null should fall back to true");
        check(malformed.mode == ChainMode.NORMAL, "bogus mode should fall back to NORMAL");
        check(malformed.normalStep == 2, "normalStep=7 should fall back to 2");
        check(malformed.forceUpdate.blocks().contains("minecraft:stone"),
                "one bad list entry should not lose the good one: " + malformed.forceUpdate.blocks());

        XocConfig validOreOff = ConfigIO.fromJson("{\"oreFamily\":false,\"normalMaxBlocks\":4096,\"groups\":[]}");
        check(!validOreOff.oreFamily, "valid oreFamily=false was not read");
        check(validOreOff.normalMaxBlocks == 4096, "valid normalMaxBlocks changed");
        String validOnce = ConfigIO.toJson(validOreOff);
        check(validOnce.equals(ConfigIO.toJson(ConfigIO.fromJson(validOnce))),
                "valid config round trip is not stable");

        XocConfig builtin = XocConfig.defaults();
        check(builtin.blastChunkRadius == 1,
                "runtime default blast radius must match schema default 1, got " + builtin.blastChunkRadius);
        check(ConfigIO.fromJson("{}").blastChunkRadius == 1,
                "empty json blast radius default=" + ConfigIO.fromJson("{}").blastChunkRadius);
        check(ConfigIO.fromJson("{\"blastChunkRadius\":5}").blastChunkRadius == 5,
                "hand edited radius 5 should be kept");

        XocConfig crafted = XocConfig.defaults();
        crafted.blocksPerTick = 999_999;
        crafted.normalMaxBlocks = -5;
        check(ConfigIO.sanitize(crafted), "sanitize did not report out-of-range values");
        check(crafted.blocksPerTick == 4096 && crafted.normalMaxBlocks == 1, "sanitize clamps wrong");

        XocSelfCheck.Result result = XocSelfCheck.run(schema, store);

        if (!result.ok())
        {
            throw new AssertionError("XocSelfCheck failed: " + result.summary() + " " + result.failures());
        }

        System.out.println("HEADLESS_CONFIG_SELFCHECK PASS " + result.summary() + " dir=" + dir);
    }

    private static JsonObject keys(String chord)
    {
        JsonObject object = new JsonObject();
        object.addProperty("keys", chord);
        return object;
    }

    private static JsonArray array(String value)
    {
        JsonArray array = new JsonArray();
        array.add(value);
        return array;
    }

    private static boolean listHas(StructuredListValue.Item item, String field, String expected)
    {
        return item.get(field) != null && item.get(field).asListValue().entries().contains(expected);
    }

    private static void check(boolean value, String message)
    {
        if (!value)
        {
            throw new AssertionError(message);
        }
    }
}
