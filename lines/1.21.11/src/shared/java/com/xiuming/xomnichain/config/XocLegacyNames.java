package com.xiuming.xomnichain.config;

import java.util.LinkedHashMap;
import java.util.Map;

public final class XocLegacyNames
{

    private static final Map<String, String> RENAMES = new LinkedHashMap<>();

    private XocLegacyNames()
    {
    }

    public static Map<String, String> renames()
    {
        return RENAMES;
    }

    public static String current(String legacy)
    {
        return RENAMES.getOrDefault(legacy, legacy);
    }
}
