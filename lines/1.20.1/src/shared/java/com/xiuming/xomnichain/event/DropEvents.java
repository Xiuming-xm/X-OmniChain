package com.xiuming.xomnichain.event;

import java.util.List;

import com.xiuming.xomnichain.chain.DropCapture;
import com.xiuming.xomnichain.chain.LeafDrops;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

public final class DropEvents
{
    private DropEvents()
    {
    }

    public static boolean onBlockDrops(ServerLevel level, BlockPos pos, BlockState state,
                                       ServerPlayer breaker, List<ItemEntity> drops)
    {
        if (drops.isEmpty())
        {
            return false;
        }

        if (DropCapture.isActive())
        {
            for (ItemEntity entity : drops)
            {

                DropCapture.addDropOwned(entity.getItem());
            }

            drops.clear();

            return true;
        }

        if (LeafDrops.capture(level, pos, state, breaker, drops))
        {
            drops.clear();

            return true;
        }

        if (breaker == null)
        {
            return false;
        }

        DropCapture.Origin origin = DropCapture.claimOrigin(breaker, pos);

        if (origin == null)
        {
            return false;
        }

        for (ItemEntity entity : drops)
        {
            origin.drops().add(entity.getItem().copy());
        }

        drops.clear();

        return true;
    }

    public static boolean onPopResource(ServerLevel level, BlockPos pos, ItemStack stack)
    {
        if (level == null || pos == null || stack.isEmpty())
        {
            return false;
        }

        if (DropCapture.isActive())
        {
            DropCapture.addDropOwned(stack);

            return true;
        }

        if (LeafDrops.captureStack(level, pos, stack))
        {
            return true;
        }

        DropCapture.Origin origin = DropCapture.claimOriginAt(level, pos);

        if (origin == null)
        {
            return false;
        }

        origin.drops().add(stack.copy());

        return true;
    }

    public static boolean onDirectDrop(ServerLevel level, ItemStack stack)
    {
        if (level == null || stack.isEmpty() || !DropCapture.isActive())
        {
            return false;
        }

        DropCapture.addDropOwned(stack);

        return true;
    }
}
