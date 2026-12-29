package com.xiuming.xomnichain.fabric;

import java.util.Iterator;

import com.xiuming.xomnichain.platform.ItemHandler;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.world.item.ItemStack;

public final class FabricItemHandler implements ItemHandler
{
    private final Storage<ItemVariant> storage;
    private final SlottedStorage<ItemVariant> slotted;

    @SuppressWarnings("unchecked")
    public FabricItemHandler(Storage<ItemVariant> storage)
    {
        this.storage = storage;
        this.slotted = storage instanceof SlottedStorage<?> ? (SlottedStorage<ItemVariant>) storage : null;
    }

    @Override
    public int getSlots()
    {
        return slotted == null ? 1 : slotted.getSlotCount();
    }

    private Storage<ItemVariant> target(int slot)
    {
        return slotted == null ? storage : slotted.getSlot(slot);
    }

    private StorageView<ItemVariant> view(int slot)
    {
        if (slotted != null)
        {
            return slotted.getSlot(slot);
        }

        Iterator<StorageView<ItemVariant>> iterator = storage.iterator();

        return iterator.hasNext() ? iterator.next() : null;
    }

    @Override
    public ItemStack getStackInSlot(int slot)
    {
        if (slot < 0 || slot >= getSlots())
        {
            return ItemStack.EMPTY;
        }

        StorageView<ItemVariant> view = view(slot);

        if (view == null || view.isResourceBlank())
        {
            return ItemStack.EMPTY;
        }

        return view.getResource().toStack((int) Math.min(view.getAmount(), Integer.MAX_VALUE));
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate)
    {
        if (stack.isEmpty() || slot < 0 || slot >= getSlots())
        {
            return stack;
        }

        try (Transaction transaction = Transaction.openOuter())
        {
            long inserted = target(slot).insert(ItemVariant.of(stack), stack.getCount(), transaction);

            if (!simulate)
            {
                transaction.commit();
            }

            return stack.copyWithCount(stack.getCount() - (int) inserted);
        }
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate)
    {
        if (amount <= 0 || slot < 0 || slot >= getSlots())
        {
            return ItemStack.EMPTY;
        }

        StorageView<ItemVariant> view = view(slot);

        if (view == null || view.isResourceBlank())
        {
            return ItemStack.EMPTY;
        }

        ItemVariant resource = view.getResource();

        try (Transaction transaction = Transaction.openOuter())
        {
            long extracted;

            if (view instanceof SingleSlotStorage<ItemVariant> single)
            {
                extracted = single.extract(resource, amount, transaction);
            }
            else
            {
                extracted = target(slot).extract(resource, amount, transaction);
            }

            if (!simulate)
            {
                transaction.commit();
            }

            return resource.toStack((int) extracted);
        }
    }

    @Override
    public int getSlotLimit(int slot)
    {
        if (slot < 0 || slot >= getSlots())
        {
            return 0;
        }

        StorageView<ItemVariant> view = view(slot);

        if (view == null)
        {
            return 0;
        }

        return (int) Math.min(view.getCapacity(), Integer.MAX_VALUE);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack)
    {
        if (stack.isEmpty() || slot < 0 || slot >= getSlots())
        {
            return false;
        }

        return target(slot).supportsInsertion();
    }
}
