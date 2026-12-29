package com.xiuming.xomnichain.platform;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.material.Fluid;

public final class FluidStack
{
    private Fluid fluid;
    private int amount;
    private CompoundTag tag;

    public FluidStack(Fluid fluid)
    {
        this(fluid, 1);
    }

    public FluidStack(Fluid fluid, int amount)
    {
        this(fluid, amount, null);
    }

    public FluidStack(Fluid fluid, int amount, CompoundTag tag)
    {
        this.fluid = fluid;
        this.amount = amount;
        this.tag = tag;
    }

    public Fluid getFluid()
    {
        return fluid;
    }

    public int getAmount()
    {
        return amount;
    }

    public void setAmount(int amount)
    {
        this.amount = amount;
    }

    public boolean isEmpty()
    {
        return fluid == null || amount <= 0;
    }

    public CompoundTag getTag()
    {
        return tag;
    }

    public void setTag(CompoundTag tag)
    {
        this.tag = tag;
    }

    public CompoundTag getOrCreateTag()
    {
        if (tag == null)
        {
            tag = new CompoundTag();
        }

        return tag;
    }

    public FluidStack copy()
    {
        return new FluidStack(fluid, amount, tag == null ? null : tag.copy());
    }

    public FluidStack copyWithAmount(int newAmount)
    {
        return new FluidStack(fluid, newAmount, tag == null ? null : tag.copy());
    }

    public void shrink(int by)
    {
        amount -= by;
    }

    public void grow(int by)
    {
        amount += by;
    }

    @Override
    public String toString()
    {
        return "FluidStack{" + (fluid == null ? "null" : BuiltInRegistries.FLUID.getKey(fluid)) + " x" + amount + "}";
    }
}
