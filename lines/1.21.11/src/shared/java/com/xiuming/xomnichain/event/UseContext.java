package com.xiuming.xomnichain.event;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

public interface UseContext
{
    Player entity();

    InteractionHand hand();

    boolean isCanceled();

    InteractionResult cancellationResult();

    void setCanceled(boolean canceled);

    void setCancellationResult(InteractionResult result);

    interface Block extends UseContext
    {
        BlockPos pos();

        BlockHitResult hitVec();
    }

    interface Item extends UseContext
    {
        ItemStack item();
    }
}
