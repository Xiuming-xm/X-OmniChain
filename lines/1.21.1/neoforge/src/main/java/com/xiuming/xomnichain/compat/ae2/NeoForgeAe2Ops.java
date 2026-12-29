package com.xiuming.xomnichain.compat.ae2;

import com.xiuming.xomnichain.platform.FluidStack;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class NeoForgeAe2Ops implements Ae2Ops
{
    private static net.neoforged.neoforge.fluids.FluidStack toNeo(FluidStack stack)
    {
        if (stack == null || stack.isEmpty())
        {
            return net.neoforged.neoforge.fluids.FluidStack.EMPTY;
        }

        return new net.neoforged.neoforge.fluids.FluidStack(stack.getFluid(), stack.getAmount());
    }

    @Override
    public boolean canBind(ServerLevel level, BlockPos pos)
    {
        return Ae2Direct.canBind(level, pos);
    }

    @Override
    public boolean looksLikeGridHost(ServerLevel level, BlockPos pos)
    {
        return Ae2Direct.looksLikeGridHost(level, pos);
    }

    @Override
    public int insert(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos, ItemStack stack)
    {
        return Ae2Direct.insert(player, dimension, pos, stack);
    }

    @Override
    public int extract(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos, ItemStack stack,
                        boolean simulate)
    {
        return Ae2Direct.extract(player, dimension, pos, stack, simulate);
    }

    @Override
    public int insertFluid(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos, FluidStack stack,
                           boolean simulate)
    {
        return Ae2Direct.insertFluid(player, dimension, pos, toNeo(stack), simulate);
    }

    @Override
    public int extractFluid(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos, FluidStack stack,
                            boolean simulate)
    {
        return Ae2Direct.extractFluid(player, dimension, pos, toNeo(stack), simulate);
    }

    @Override
    public boolean hasFluidKind(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos, FluidStack stack)
    {
        return Ae2Direct.hasFluidKind(player, dimension, pos, toNeo(stack));
    }

    @Override
    public int storedFluid(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos, FluidStack stack)
    {
        return Ae2Direct.storedFluid(player, dimension, pos, toNeo(stack));
    }

    @Override
    public String describeFluidNetwork(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos)
    {
        return Ae2Direct.describeFluidNetwork(player, dimension, pos);
    }

    @Override
    public CompoundTag describe(ServerLevel level, BlockPos pos)
    {
        return Ae2Direct.describe(level, pos);
    }
}
