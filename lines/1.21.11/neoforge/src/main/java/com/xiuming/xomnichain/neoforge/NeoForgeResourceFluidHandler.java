package com.xiuming.xomnichain.neoforge;

import com.xiuming.xomnichain.platform.FluidHandler;
import com.xiuming.xomnichain.platform.FluidStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

public final class NeoForgeResourceFluidHandler implements FluidHandler
{
    private final ResourceHandler<FluidResource> delegate;

    public NeoForgeResourceFluidHandler(ResourceHandler<FluidResource> delegate)
    {
        this.delegate = delegate;
    }

    private static FluidStack empty()
    {
        return new FluidStack(Fluids.EMPTY, 0);
    }

    @Override
    public int getTanks()
    {
        return delegate.size();
    }

    @Override
    public FluidStack getFluidInTank(int tank)
    {
        if (tank < 0 || tank >= delegate.size())
        {
            return empty();
        }

        FluidResource resource = delegate.getResource(tank);

        if (resource.isEmpty())
        {
            return empty();
        }

        int amount = delegate.getAmountAsInt(tank);

        return amount <= 0 ? empty() : new FluidStack(resource.getFluid(), amount);
    }

    @Override
    public int getTankCapacity(int tank)
    {
        if (tank < 0 || tank >= delegate.size())
        {
            return 0;
        }

        return delegate.getCapacityAsInt(tank, FluidResource.EMPTY);
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack)
    {
        return stack != null && !stack.isEmpty() && tank >= 0 && tank < delegate.size()
                && delegate.isValid(tank, FluidResource.of(stack.getFluid()));
    }

    @Override
    public int fill(FluidStack resource, FluidAction action)
    {
        if (resource == null || resource.isEmpty())
        {
            return 0;
        }

        try (Transaction transaction = Transaction.openRoot())
        {
            int filled = delegate.insert(FluidResource.of(resource.getFluid()), resource.getAmount(), transaction);

            if (action == FluidAction.EXECUTE)
            {
                transaction.commit();
            }

            return filled;
        }
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action)
    {
        if (resource == null || resource.isEmpty())
        {
            return empty();
        }

        FluidResource wanted = FluidResource.of(resource.getFluid());

        try (Transaction transaction = Transaction.openRoot())
        {
            int drained = delegate.extract(wanted, resource.getAmount(), transaction);

            if (action == FluidAction.EXECUTE)
            {
                transaction.commit();
            }

            return drained <= 0 ? empty() : new FluidStack(resource.getFluid(), drained);
        }
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action)
    {
        if (maxDrain <= 0)
        {
            return empty();
        }

        for (int tank = 0; tank < delegate.size(); tank++)
        {
            FluidResource resource = delegate.getResource(tank);

            if (resource.isEmpty())
            {
                continue;
            }

            try (Transaction transaction = Transaction.openRoot())
            {
                int drained = delegate.extract(tank, resource, maxDrain, transaction);

                if (action == FluidAction.EXECUTE)
                {
                    transaction.commit();
                }

                if (drained > 0)
                {
                    return new FluidStack(resource.getFluid(), drained);
                }
            }
        }

        return empty();
    }
}
