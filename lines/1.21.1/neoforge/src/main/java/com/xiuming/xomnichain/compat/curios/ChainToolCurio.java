package com.xiuming.xomnichain.compat.curios;

import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;
import com.xiuming.xomnichain.item.ChainToolItem;
import net.minecraft.world.item.ItemStack;

public final class ChainToolCurio implements ICurioItem
{
    @Override
    public boolean canEquip(SlotContext context, ItemStack stack)
    {

        return stack.getItem() instanceof ChainToolItem;
    }
}
