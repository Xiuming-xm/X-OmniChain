package com.xiuming.xomnichain.client.config;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xiuming.xcore.config.JsonConfigStore;
import com.xiuming.xcore.config.OptionValue;

public final class XocKeybindRepair
{

    private static final String[][] LEGACY_KEYBINDS = {
            { "cancel_chain", "cancelChain" },
            { "undo_chain", "undoChain" },
            { "bypass_route", "bypassRoute" }
    };

    private XocKeybindRepair()
    {
    }

    public static boolean repair(JsonConfigStore target, Path legacy, boolean fresh)
    {
        if (target.get("keybind_repair_revision").asInt() >= 1)
        {
            return false;
        }

        boolean legacyRead = false;
        boolean repaired = false;

        if (legacy != null)
        {
            try
            {
                String text = new String(Files.readAllBytes(legacy), StandardCharsets.UTF_8);
                JsonElement parsed = new JsonParser().parse(text);

                if (parsed.isJsonObject())
                {
                    JsonObject root = parsed.getAsJsonObject();
                    legacyRead = true;

                    for (String[] pair : LEGACY_KEYBINDS)
                    {
                        if (!target.get(pair[0]).asString().trim().isEmpty())
                        {
                            continue;
                        }

                        String chord = XocConfigMigration.legacyKeybindText(root.get(pair[1]));

                        if (chord != null && !chord.isEmpty())
                        {
                            target.set(pair[0], OptionValue.ofKeyBind(chord));
                            repaired = true;
                        }
                    }
                }
            }
            catch (Throwable ignored)
            {
            }
        }

        if (repaired || legacyRead || legacy == null)
        {
            target.set("keybind_repair_revision", OptionValue.ofInt(1));
            return true;
        }

        return false;
    }
}
