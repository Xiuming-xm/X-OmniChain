package com.xiuming.xomnichain.compat.curios;

import java.util.List;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class NeoForgeCuriosOps implements CuriosOps
{
    @Override
    public void register(Item item)
    {
        CuriosDirect.register(item);
    }

    @Override
    public List<ItemStack> equippedChainTools(LivingEntity entity)
    {
        return CuriosDirect.equippedChainTools(entity);
    }
}
