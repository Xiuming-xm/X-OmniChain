package com.xiuming.xomnichain.event;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.server.level.ServerPlayer;

public final class KeyState
{
    private static final Set<UUID> CHAIN_HELD = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> BIND_HELD = ConcurrentHashMap.newKeySet();

    private static final Set<UUID> BYPASS_ROUTE = ConcurrentHashMap.newKeySet();

    private KeyState()
    {
    }

    public static void set(ServerPlayer player, boolean chain, boolean bind)
    {
        UUID id = player.getUUID();

        if (chain)
        {
            CHAIN_HELD.add(id);
        }
        else
        {
            CHAIN_HELD.remove(id);
        }

        if (bind)
        {
            BIND_HELD.add(id);
        }
        else
        {
            BIND_HELD.remove(id);
        }
    }

    public static boolean isChainHeld(ServerPlayer player)
    {
        return CHAIN_HELD.contains(player.getUUID());
    }

    public static boolean isBindHeld(ServerPlayer player)
    {
        return BIND_HELD.contains(player.getUUID());
    }

    public static boolean isBypassHeld(ServerPlayer player)
    {
        return BYPASS_ROUTE.contains(player.getUUID());
    }

    public static void setBypass(ServerPlayer player, boolean bypass)
    {
        if (bypass)
        {
            BYPASS_ROUTE.add(player.getUUID());
        }
        else
        {
            BYPASS_ROUTE.remove(player.getUUID());
        }
    }

    public static void clear(ServerPlayer player)
    {
        CHAIN_HELD.remove(player.getUUID());
        BIND_HELD.remove(player.getUUID());
        BYPASS_ROUTE.remove(player.getUUID());
    }
}
