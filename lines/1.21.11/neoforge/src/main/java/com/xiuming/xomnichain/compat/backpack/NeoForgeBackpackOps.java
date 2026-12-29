package com.xiuming.xomnichain.compat.backpack;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class NeoForgeBackpackOps implements BackpackOps
{
    @Override
    public boolean isBackpack(Level level, BlockPos pos)
    {
        return BackpackDirect.isBackpack(level, pos);
    }

    @Override
    public BackpackBridge.Access access(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos,
                                        String uuid, ItemStack stored)
    {
        return BackpackDirect.access(player, dimension, pos, uuid, stored);
    }

    @Override
    public BackpackBridge.Capture capture(ServerLevel level, BlockPos pos)
    {
        return BackpackDirect.capture(level, pos);
    }
}
