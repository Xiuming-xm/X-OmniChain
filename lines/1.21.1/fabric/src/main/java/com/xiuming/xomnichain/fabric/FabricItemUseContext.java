package com.xiuming.xomnichain.fabric;

import com.xiuming.xomnichain.event.UseContext;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

final class FabricItemUseContext implements UseContext.Item
{
    private final Player entity;
    private final InteractionHand hand;
    private final ItemStack item;
    private boolean canceled;
    private InteractionResult result = InteractionResult.SUCCESS;

    FabricItemUseContext(Player entity, InteractionHand hand, ItemStack item)
    {
        this.entity = entity;
        this.hand = hand;
        this.item = item;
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
    public ItemStack item()
    {
        return item;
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
