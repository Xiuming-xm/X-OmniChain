package com.xiuming.xomnichain.platform;

import com.xiuming.xomnichain.platform.XocPlatform;

public final class XocMods
{
    private XocMods()
    {
    }

    public static boolean isLoaded(String modId)
    {
        return XocPlatform.isModLoaded(modId);
    }
}
