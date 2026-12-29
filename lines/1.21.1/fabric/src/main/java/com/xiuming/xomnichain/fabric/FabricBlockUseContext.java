package com.xiuming.xomnichain.fabric;

import com.xiuming.xomnichain.event.UseContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;

final class FabricBlockUseContext implements UseContext.Block
{
    private final Player entity;
    private final InteractionHand hand;
    private final BlockHitResult hit;
    private boolean canceled;
    private InteractionResult result = InteractionResult.SUCCESS;

    FabricBlockUseContext(Player entity, InteractionHand hand, BlockHitResult hit)
    {
        this.entity = entity;
        this.hand = hand;
        this.hit = hit;
    }

    @Override
    public Player entity()
    {
        return entity;
    }

    @Override
    public InteractionHand hand()
    {
        return hand;
    }

    @Override
    public BlockPos pos()
    {
        return hit.getBlockPos();
    }

    @Override
    public BlockHitResult hitVec()
    {
        return hit;
    }

    @Override
    public boolean isCanceled()
    {
        return canceled;
    }

    @Override
    public InteractionResult cancellationResult()
    {
        return result;
    }

    @Override
    public void setCanceled(boolean value)
    {
        this.canceled = value;
    }

    @Override
    public void setCancellationResult(InteractionResult value)
    {
        this.result = value == null ? InteractionResult.PASS : value;
    }
}
