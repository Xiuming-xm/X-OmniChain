package com.xiuming.xomnichain.compat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

import com.xiuming.xomnichain.XOmniChain;
import net.minecraft.resources.ResourceLocation;

public final class FtbTeamsCompat
{

    private static final String[][] PAYLOADS = {
            {"ftbteams:sync_teams", "dev.ftb.mods.ftbteams.net.SyncTeamsMessage"},
            {"ftbteams:sync_message_history", "dev.ftb.mods.ftbteams.net.SyncMessageHistoryMessage"},
            {"ftbteams:toggle_chat_response", "dev.ftb.mods.ftbteams.net.ToggleChatResponseMessage"},
    };

    private FtbTeamsCompat()
    {
    }

    @SuppressWarnings("unchecked")
    public static void repairServerCodecs()
    {
        try
        {
            Class<?> aggregator = loadClass("dev.architectury.impl.NetworkAggregator");
            if (aggregator == null)
            {
                return;
            }
            Field field = aggregator.getField("S2C_CODECS");
            Map<ResourceLocation, Object> codecs = (Map<ResourceLocation, Object>) field.get(null);
            XOmniChain.LOGGER.info("[xoc] architectury S2C_CODECS size = {}", codecs.size());

            int repaired = 0;
            for (String[] entry : PAYLOADS)
            {
                ResourceLocation id = ResourceLocation.tryParse(entry[0]);
                if (id == null)
                {
                    continue;
                }
                if (codecs.get(id) != null)
                {
                    XOmniChain.LOGGER.info("[xoc] s2c codec ok: {}", id);
                    continue;
                }
                Object codec = readCodec(entry[1]);
                if (codec == null)
                {
                    XOmniChain.LOGGER.warn("[xoc] s2c codec MISSING and not rebuildable: {}", id);
                    continue;
                }
                codecs.put(id, codec);
                repaired++;
                XOmniChain.LOGGER.warn("[xoc] s2c codec was MISSING, re-injected: {}", id);
            }
            if (repaired > 0)
            {
                XOmniChain.LOGGER.warn("[xoc] repaired {} FTB Teams S2C codec(s); team sync should work now", repaired);
            }
        }
        catch (Throwable t)
        {
            XOmniChain.LOGGER.warn("[xoc] FTB Teams codec probe skipped: {}", t.toString());
        }
    }

    public static boolean teamsClientReady()
    {
        try
        {
            Class<?> impl = loadClass("dev.ftb.mods.ftbteams.data.ClientTeamManagerImpl");
            if (impl == null)
            {
                return true;
            }
            Method getter = impl.getMethod("getInstance");
            return getter.invoke(null) != null;
        }
        catch (Throwable t)
        {
            return true;
        }
    }

    private static Object readCodec(String className)
    {
        try
        {
            Class<?> type = loadClass(className);
            if (type == null)
            {
                return null;
            }
            return type.getField("STREAM_CODEC").get(null);
        }
        catch (Throwable t)
        {
            return null;
        }
    }

    private static Class<?> loadClass(String name)
    {
        ClassLoader[] candidates = {
                FtbTeamsCompat.class.getClassLoader(),
                Thread.currentThread().getContextClassLoader(),
                ClassLoader.getSystemClassLoader(),
        };
        for (ClassLoader loader : candidates)
        {
            if (loader == null)
            {
                continue;
            }
            try
            {
                return Class.forName(name, false, loader);
            }
            catch (Throwable ignored)
            {

            }
        }
        return null;
    }
}
