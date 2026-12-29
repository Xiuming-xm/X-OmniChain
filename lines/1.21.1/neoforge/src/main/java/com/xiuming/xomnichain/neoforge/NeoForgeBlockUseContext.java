package com.xiuming.xomnichain.neoforge;

import com.xiuming.xomnichain.event.UseContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

final class NeoForgeBlockUseContext implements UseContext.Block
{
    private final PlayerInteractEvent.RightClickBlock event;

    NeoForgeBlockUseContext(PlayerInteractEvent.RightClickBlock event)
    {
        this.event = event;
    }

    @Override
    public Player entity()
    {
        return event.getEntity();
    }

    @Override
    public InteractionHand hand()
    {
        return event.getHand();
    }

    @Override
    public BlockPos pos()
    {
        return event.getPos();
    }

    @Override
    public BlockHitResult hitVec()
    {
        return event.getHitVec();
    }

    @Override
    public boolean isCanceled()
    {
        return event.isCanceled();
    }

    @Override
    public InteractionResult cancellationResult()
    {
        return event.getCancellationResult();
    }

    @Override
    public void setCanceled(boolean canceled)
    {
        event.setCanceled(canceled);
    }

    @Override
    public void setCancellationResult(InteractionResult result)
    {
        event.setCancellationResult(result);
    }
}
