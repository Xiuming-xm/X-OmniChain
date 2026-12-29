package com.xiuming.xomnichain.compat.ae2;

import com.xiuming.xomnichain.XOmniChain;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import com.xiuming.xomnichain.platform.FluidStack;
import com.xiuming.xomnichain.platform.XocMods;

public final class Ae2Bridge
{
    private static Ae2Ops ops = Ae2Ops.NONE;

    private Ae2Bridge()
    {
    }

    public static void install(Ae2Ops implementation)
    {
        ops = implementation == null ? Ae2Ops.NONE : implementation;
    }

    public static boolean isAvailable()
    {
        return XocMods.isLoaded("ae2") && ops != Ae2Ops.NONE;
    }

    public static boolean canBind(ServerLevel level, BlockPos pos)
    {
        if (!isAvailable())
        {
            return false;
        }

        try
        {
            return ops.canBind(level, pos);
        }
        catch (Throwable t)
        {
            XOmniChain.LOGGER.warn("[chain] AE2 bind check failed at {}", pos, t);

            return false;
        }
    }

    public static boolean looksLikeGridHost(ServerLevel level, BlockPos pos)
    {
        if (!isAvailable())
        {
            return false;
        }

        try
        {
            return ops.looksLikeGridHost(level, pos);
        }
        catch (Throwable t)
        {
            return false;
        }
    }

    public static int insert(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos, ItemStack stack)
    {
        if (!isAvailable() || stack.isEmpty())
        {
            return 0;
        }

        try
        {
            return ops.insert(player, dimension, pos, stack);
        }
        catch (Throwable t)
        {
            XOmniChain.LOGGER.warn("[chain] AE2 insert failed at {} for {}", pos, stack, t);

            return 0;
        }
    }

    public static int extract(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos,
                              ItemStack stack, boolean simulate)
    {
        if (!isAvailable() || stack.isEmpty())
        {
            return 0;
        }

        try
        {
            return ops.extract(player, dimension, pos, stack, simulate);
        }
        catch (Throwable t)
        {
            XOmniChain.LOGGER.warn("[chain] AE2 extract failed at {} for {}", pos, stack, t);

            return 0;
        }
    }

    public static int insertFluid(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos,
                                  FluidStack stack, boolean simulate)
    {
        if (!isAvailable() || stack.isEmpty())
        {
            return 0;
        }

        try
        {
            return ops.insertFluid(player, dimension, pos, stack, simulate);
        }
        catch (Throwable t)
        {
            XOmniChain.LOGGER.warn("[chain] AE2 fluid insert failed at {} for {}", pos, stack, t);

            return 0;
        }
    }

    public static int extractFluid(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos,
                                   FluidStack stack, boolean simulate)
    {
        if (!isAvailable() || stack.isEmpty())
        {
            return 0;
        }

        try
        {
            return ops.extractFluid(player, dimension, pos, stack, simulate);
        }
        catch (Throwable t)
        {
            XOmniChain.LOGGER.warn("[chain] AE2 fluid extract failed at {} for {}", pos, stack, t);

            return 0;
        }
    }

    public static boolean hasFluidKind(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos,
                                       FluidStack stack)
    {
        if (!isAvailable() || stack.isEmpty())
        {
            return false;
        }

        try
        {
            return ops.hasFluidKind(player, dimension, pos, stack);
        }
        catch (Throwable t)
        {
            return false;
        }
    }

    public static int storedFluid(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos,
                                  FluidStack stack)
    {
        if (!isAvailable() || stack.isEmpty())
        {
            return 0;
        }

        try
        {
            return ops.storedFluid(player, dimension, pos, stack);
        }
        catch (Throwable t)
        {
            XOmniChain.LOGGER.warn("[chain] AE2 fluid lookup failed at {} for {}", pos, stack, t);

            return 0;
        }
    }

    public static String describeFluidNetwork(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos)
    {
        if (!isAvailable())
        {
            return null;
        }

        try
        {
            return ops.describeFluidNetwork(player, dimension, pos);
        }
        catch (Throwable t)
        {
            return "diagnose failed: " + t.getClass().getSimpleName();
        }
    }

    public static CompoundTag describe(ServerLevel level, BlockPos pos)
    {
        return isAvailable() ? ops.describe(level, pos) : null;
    }
}
