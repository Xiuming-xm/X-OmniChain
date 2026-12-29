package com.xiuming.xomnichain.compat.curios;

import java.util.List;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public interface CuriosOps
{
    CuriosOps NONE = new CuriosOps()
    {
    };

    default void register(Item item)
    {
    }

    default List<ItemStack> equippedChainTools(LivingEntity entity)
    {
        return List.of();
    }
}
