package com.xiuming.xomnichain.compat.curios;

import java.util.List;

import com.xiuming.xomnichain.XOmniChain;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import com.xiuming.xomnichain.platform.XocMods;

public final class CuriosBridge
{

    public static final String SLOT = "chain_tool";

    private static CuriosOps ops = CuriosOps.NONE;

    private CuriosBridge()
    {
    }

    public static void install(CuriosOps implementation)
    {
        ops = implementation == null ? CuriosOps.NONE : implementation;
    }

    public static boolean isAvailable()
    {
        return XocMods.isLoaded("curios") && ops != CuriosOps.NONE;
    }

    public static void register(Item item)
    {
        if (!isAvailable())
        {
            return;
        }

        try
        {
            ops.register(item);
        }
        catch (Throwable t)
        {
            XOmniChain.LOGGER.warn("[chain] could not register the chain tool as a curio", t);
        }
    }

    public static List<ItemStack> equippedChainTools(LivingEntity entity)
    {
        if (!isAvailable())
        {
            return List.of();
        }

        try
        {
            return ops.equippedChainTools(entity);
        }
        catch (Throwable t)
        {
            XOmniChain.LOGGER.warn("[chain] could not read the curio slots", t);

            return List.of();
        }
    }
}
