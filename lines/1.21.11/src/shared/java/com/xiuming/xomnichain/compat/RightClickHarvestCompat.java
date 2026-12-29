package com.xiuming.xomnichain.compat;

import com.xiuming.xomnichain.platform.XocMods;

public final class RightClickHarvestCompat
{
    private static final String MOD_ID = "rightclickharvest";

    private static Boolean loaded;

    private RightClickHarvestCompat()
    {
    }

    public static boolean isLoaded()
    {
        Boolean cached = loaded;

        if (cached == null)
        {
            try
            {
                cached = XocMods.isLoaded(MOD_ID);
            }
            catch (Throwable t)
            {

                cached = false;
            }

            loaded = cached;
        }

        return cached;
    }
}
