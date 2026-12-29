package com.xiuming.xomnichain.compat.ae2;

import com.xiuming.xomnichain.platform.FluidStack;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public interface Ae2Ops
{
    Ae2Ops NONE = new Ae2Ops()
    {
    };

    default boolean canBind(ServerLevel level, BlockPos pos)
    {
        return false;
    }

    default boolean looksLikeGridHost(ServerLevel level, BlockPos pos)
    {
        return false;
    }

    default int insert(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos, ItemStack stack)
    {
        return 0;
    }

    default int extract(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos, ItemStack stack,
                        boolean simulate)
    {
        return 0;
    }

    default int insertFluid(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos, FluidStack stack,
                            boolean simulate)
    {
        return 0;
    }

    default int extractFluid(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos, FluidStack stack,
                             boolean simulate)
    {
        return 0;
    }

    default boolean hasFluidKind(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos, FluidStack stack)
    {
        return false;
    }

    default int storedFluid(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos, FluidStack stack)
    {
        return 0;
    }

    default String describeFluidNetwork(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos)
    {
        return null;
    }

    default CompoundTag describe(ServerLevel level, BlockPos pos)
    {
        return null;
    }
}
