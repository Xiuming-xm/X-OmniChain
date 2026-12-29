package com.xiuming.xomnichain.neoforge;

import com.xiuming.xomnichain.event.UseContext;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

final class NeoForgeItemUseContext implements UseContext.Item
{
    private final PlayerInteractEvent.RightClickItem event;

    NeoForgeItemUseContext(PlayerInteractEvent.RightClickItem event)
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
    public ItemStack item()
    {
        return event.getItemStack();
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
