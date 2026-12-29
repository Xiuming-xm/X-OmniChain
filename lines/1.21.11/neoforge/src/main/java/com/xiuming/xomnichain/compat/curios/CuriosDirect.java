package com.xiuming.xomnichain.compat.curios;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.xiuming.xomnichain.XOmniChain;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

final class CuriosDirect
{
    private CuriosDirect()
    {
    }

    static void register(Item item)
    {
        CuriosApi.registerCurio(item, new ChainToolCurio());
    }

    static List<ItemStack> equippedChainTools(LivingEntity entity)
    {
        Optional<ICuriosItemHandler> inventory = CuriosApi.getCuriosInventory(entity);

        if (inventory.isEmpty())
        {
            return List.of();
        }

        Optional<ICurioStacksHandler> handler = inventory.get().getStacksHandler(CuriosBridge.SLOT);

        if (handler.isEmpty())
        {
            XOmniChain.LOGGER.debug("[chain] no '{}' curio slot (datapack not loaded?)", CuriosBridge.SLOT);

            return List.of();
        }

        IDynamicStackHandler stacks = handler.get().getStacks();
        List<ItemStack> out = new ArrayList<>(stacks.getSlots());

        for (int slot = 0; slot < stacks.getSlots(); slot++)
        {
            ItemStack stack = stacks.getStackInSlot(slot);

            if (!stack.isEmpty())
            {

                out.add(stack.copy());
            }
        }

        return out;
    }
}
