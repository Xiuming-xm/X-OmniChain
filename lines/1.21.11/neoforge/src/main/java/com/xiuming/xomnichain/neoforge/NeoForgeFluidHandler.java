package com.xiuming.xomnichain.neoforge;

import com.xiuming.xomnichain.platform.FluidHandler;
import com.xiuming.xomnichain.platform.FluidStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

public final class NeoForgeFluidHandler implements FluidHandler
{
    private final IFluidHandler delegate;

    public NeoForgeFluidHandler(IFluidHandler delegate)
    {
        this.delegate = delegate;
    }

    public IFluidHandler delegate()
    {
        return delegate;
    }

    public static net.neoforged.neoforge.fluids.FluidStack toNeo(FluidStack stack)
    {
        if (stack == null || stack.isEmpty())
        {
            return net.neoforged.neoforge.fluids.FluidStack.EMPTY;
        }

        return new net.neoforged.neoforge.fluids.FluidStack(stack.getFluid(), stack.getAmount());
    }

    public static FluidStack fromNeo(net.neoforged.neoforge.fluids.FluidStack stack)
    {
        if (stack == null || stack.isEmpty())
        {
            return new FluidStack(Fluids.EMPTY, 0);
        }

        return new FluidStack(stack.getFluid(), stack.getAmount());
    }

    private static IFluidHandler.FluidAction action(FluidAction action)
    {
        return action == FluidAction.SIMULATE ? IFluidHandler.FluidAction.SIMULATE
                : IFluidHandler.FluidAction.EXECUTE;
    }

    @Override
    public int getTanks()
    {
        return delegate.getTanks();
    }

    @Override
    public FluidStack getFluidInTank(int tank)
    {
        return fromNeo(delegate.getFluidInTank(tank));
    }

    @Override
    public int getTankCapacity(int tank)
    {
        return delegate.getTankCapacity(tank);
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack)
    {
        return delegate.isFluidValid(tank, toNeo(stack));
    }

    @Override
    public int fill(FluidStack resource, FluidAction action)
    {
        return delegate.fill(toNeo(resource), action(action));
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action)
    {
        return fromNeo(delegate.drain(toNeo(resource), action(action)));
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action)
    {
        return fromNeo(delegate.drain(maxDrain, action(action)));
    }
}
