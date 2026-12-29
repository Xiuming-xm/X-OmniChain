package com.xiuming.xomnichain.compat.backpack;

import java.util.UUID;

import com.xiuming.xomnichain.XOmniChain;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import com.xiuming.xomnichain.platform.XocMods;
import com.xiuming.xomnichain.platform.FluidHandler;
import com.xiuming.xomnichain.platform.ItemHandler;

public final class BackpackBridge
{

    public record Capture(UUID uuid, ItemStack stack)
    {
    }

    public record Access(ItemHandler items, FluidHandler fluid)
    {
    }

    private static boolean warned;
    private static BackpackOps ops = BackpackOps.NONE;

    private BackpackBridge()
    {
    }

    public static void install(BackpackOps implementation)
    {
        ops = implementation == null ? BackpackOps.NONE : implementation;
    }

    public static boolean isAvailable()
    {
        return XocMods.isLoaded("sophisticatedbackpacks") && ops != BackpackOps.NONE;
    }

    public static boolean isBackpack(Level level, BlockPos pos)
    {
        if (!isAvailable() || level == null || pos == null)
        {
            return false;
        }

        try
        {
            return ops.isBackpack(level, pos);
        }
        catch (Throwable t)
        {
            return false;
        }
    }

    public static Access access(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos,
                               String uuid, ItemStack stored)
    {
        if (!isAvailable() || player == null)
        {
            return null;
        }

        try
        {
            return ops.access(player, dimension, pos, uuid, stored);
        }
        catch (Throwable t)
        {
            warn(t);

            return null;
        }
    }

    public static Capture capture(ServerLevel level, BlockPos pos)
    {
        if (!isAvailable() || level == null || pos == null)
        {
            return null;
        }

        try
        {
            return ops.capture(level, pos);
        }
        catch (Throwable t)
        {
            warn(t);

            return null;
        }
    }

    private static void warn(Throwable t)
    {
        if (!warned)
        {
            warned = true;
            XOmniChain.LOGGER.warn("[chain] Sophisticated Backpacks binding failed", t);
        }
    }
}
