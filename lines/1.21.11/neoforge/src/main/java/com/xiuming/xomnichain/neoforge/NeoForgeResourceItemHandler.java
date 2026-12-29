package com.xiuming.xomnichain.neoforge;

import com.xiuming.xomnichain.platform.ItemHandler;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

public final class NeoForgeResourceItemHandler implements ItemHandler
{
    private final ResourceHandler<ItemResource> delegate;

    public NeoForgeResourceItemHandler(ResourceHandler<ItemResource> delegate)
    {
        this.delegate = delegate;
    }

    @Override
    public int getSlots()
    {
        return delegate.size();
    }

    @Override
    public ItemStack getStackInSlot(int slot)
    {
        if (slot < 0 || slot >= delegate.size())
        {
            return ItemStack.EMPTY;
        }

        ItemResource resource = delegate.getResource(slot);

        if (resource.isEmpty())
        {
            return ItemStack.EMPTY;
        }

        int amount = delegate.getAmountAsInt(slot);

        return amount <= 0 ? ItemStack.EMPTY : resource.toStack(amount);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate)
    {
        if (stack.isEmpty() || slot < 0 || slot >= delegate.size())
        {
            return stack;
        }

        try (Transaction transaction = Transaction.openRoot())
        {
            int inserted = delegate.insert(slot, ItemResource.of(stack), stack.getCount(), transaction);

            if (!simulate)
            {
                transaction.commit();
            }

            return stack.copyWithCount(stack.getCount() - inserted);
        }
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate)
    {
        if (amount <= 0 || slot < 0 || slot >= delegate.size())
        {
            return ItemStack.EMPTY;
        }

        ItemResource resource = delegate.getResource(slot);

        if (resource.isEmpty())
        {
            return ItemStack.EMPTY;
        }

        try (Transaction transaction = Transaction.openRoot())
        {
            int extracted = delegate.extract(slot, resource, amount, transaction);

            if (!simulate)
            {
                transaction.commit();
            }

            return extracted <= 0 ? ItemStack.EMPTY : resource.toStack(extracted);
        }
    }

    @Override
    public int getSlotLimit(int slot)
    {
        if (slot < 0 || slot >= delegate.size())
        {
            return 0;
        }

        return delegate.getCapacityAsInt(slot, ItemResource.EMPTY);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack)
    {
        return !stack.isEmpty() && slot >= 0 && slot < delegate.size()
                && delegate.isValid(slot, ItemResource.of(stack));
    }
}
