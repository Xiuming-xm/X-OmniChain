package com.xiuming.xomnichain.fabric;

import java.util.Iterator;

import com.xiuming.xomnichain.platform.FluidHandler;
import com.xiuming.xomnichain.platform.FluidStack;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.world.level.material.Fluids;

public final class FabricFluidHandler implements FluidHandler
{
    private final Storage<FluidVariant> storage;
    private final SlottedStorage<FluidVariant> slotted;

    @SuppressWarnings("unchecked")
    public FabricFluidHandler(Storage<FluidVariant> storage)
    {
        this.storage = storage;
        this.slotted = storage instanceof SlottedStorage<?> ? (SlottedStorage<FluidVariant>) storage : null;
    }

    @Override
    public int getTanks()
    {
        return slotted == null ? 1 : slotted.getSlotCount();
    }

    private Storage<FluidVariant> target(int tank)
    {
        return slotted == null ? storage : slotted.getSlot(tank);
    }

    private StorageView<FluidVariant> view(int tank)
    {
        if (slotted != null)
        {
            return slotted.getSlot(tank);
        }

        Iterator<StorageView<FluidVariant>> iterator = storage.iterator();

        return iterator.hasNext() ? iterator.next() : null;
    }

    @Override
    public FluidStack getFluidInTank(int tank)
    {
        if (tank < 0 || tank >= getTanks())
        {
            return new FluidStack(Fluids.EMPTY, 0);
        }

        StorageView<FluidVariant> view = view(tank);

        if (view == null || view.isResourceBlank())
        {
            return new FluidStack(Fluids.EMPTY, 0);
        }

        return new FluidStack(view.getResource().getFluid(), (int) Math.min(view.getAmount(), Integer.MAX_VALUE));
    }

    @Override
    public int getTankCapacity(int tank)
    {
        if (tank < 0 || tank >= getTanks())
        {
            return 0;
        }

        StorageView<FluidVariant> view = view(tank);

        return view == null ? 0 : (int) Math.min(view.getCapacity(), Integer.MAX_VALUE);
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack)
    {
        if (tank < 0 || tank >= getTanks())
        {
            return false;
        }

        return target(tank).supportsInsertion();
    }

    @Override
    public int fill(FluidStack resource, FluidAction action)
    {
        if (resource == null || resource.isEmpty())
        {
            return 0;
        }

        try (Transaction transaction = Transaction.openOuter())
        {
            long filled = storage.insert(FluidVariant.of(resource.getFluid()), resource.getAmount(), transaction);

            if (action == FluidAction.EXECUTE)
            {
                transaction.commit();
            }

            return (int) Math.min(filled, Integer.MAX_VALUE);
        }
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action)
    {
        if (resource == null || resource.isEmpty())
        {
            return new FluidStack(Fluids.EMPTY, 0);
        }

        try (Transaction transaction = Transaction.openOuter())
        {
            long drained = storage.extract(FluidVariant.of(resource.getFluid()), resource.getAmount(), transaction);

            if (action == FluidAction.EXECUTE)
            {
                transaction.commit();
            }

            return drained <= 0 ? new FluidStack(Fluids.EMPTY, 0)
                    : new FluidStack(resource.getFluid(), (int) Math.min(drained, Integer.MAX_VALUE));
        }
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action)
    {
        if (maxDrain <= 0)
        {
            return new FluidStack(Fluids.EMPTY, 0);
        }

        try (Transaction transaction = Transaction.openOuter())
        {
            long drained = 0;
            net.minecraft.world.level.material.Fluid fluid = Fluids.EMPTY;

            for (StorageView<FluidVariant> view : storage)
            {
                if (view.isResourceBlank())
                {
                    continue;
                }

                fluid = view.getResource().getFluid();
                drained = view.extract(view.getResource(), maxDrain, transaction);
                break;
            }

            if (action == FluidAction.EXECUTE)
            {
                transaction.commit();
            }

            return drained <= 0 ? new FluidStack(Fluids.EMPTY, 0)
                    : new FluidStack(fluid, (int) Math.min(drained, Integer.MAX_VALUE));
        }
    }
}
