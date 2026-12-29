package com.xiuming.xomnichain.compat.backpack;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public interface BackpackOps
{
    BackpackOps NONE = new BackpackOps()
    {
    };

    default boolean isBackpack(Level level, BlockPos pos)
    {
        return false;
    }

    default BackpackBridge.Access access(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos,
                                         String uuid, ItemStack stored)
    {
        return null;
    }

    default BackpackBridge.Capture capture(ServerLevel level, BlockPos pos)
    {
        return null;
    }
}
