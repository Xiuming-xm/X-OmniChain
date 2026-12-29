package com.xiuming.xomnichain.forge;

import com.xiuming.xomnichain.platform.FluidHandler;
import com.xiuming.xomnichain.platform.FluidStack;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.capability.IFluidHandler;

final class ForgeFluidHandler implements FluidHandler
{
    private final IFluidHandler delegate;

    ForgeFluidHandler(IFluidHandler delegate)
    {
        this.delegate = delegate;
    }

    static net.minecraftforge.fluids.FluidStack toForge(FluidStack stack)
    {
        if (stack == null || stack.isEmpty())
        {
            return net.minecraftforge.fluids.FluidStack.EMPTY;
        }

        return new net.minecraftforge.fluids.FluidStack(stack.getFluid(), stack.getAmount());
    }

    static FluidStack fromForge(net.minecraftforge.fluids.FluidStack stack)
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
        return fromForge(delegate.getFluidInTank(tank));
    }

    @Override
    public int getTankCapacity(int tank)
    {
        return delegate.getTankCapacity(tank);
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack)
    {
        return delegate.isFluidValid(tank, toForge(stack));
    }

    @Override
    public int fill(FluidStack resource, FluidAction action)
    {
        return delegate.fill(toForge(resource), action(action));
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action)
    {
        return fromForge(delegate.drain(toForge(resource), action(action)));
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action)
    {
        return fromForge(delegate.drain(maxDrain, action(action)));
    }
}
