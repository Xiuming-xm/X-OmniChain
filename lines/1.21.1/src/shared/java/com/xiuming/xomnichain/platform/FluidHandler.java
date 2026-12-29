package com.xiuming.xomnichain.platform;

public interface FluidHandler
{
    int getTanks();

    FluidStack getFluidInTank(int tank);

    int getTankCapacity(int tank);

    boolean isFluidValid(int tank, FluidStack stack);

    int fill(FluidStack resource, FluidAction action);

    FluidStack drain(FluidStack resource, FluidAction action);

    FluidStack drain(int maxDrain, FluidAction action);

    enum FluidAction
    {
        SIMULATE,
        EXECUTE
    }
}
