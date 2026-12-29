package com.xiuming.xomnichain.container;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.compat.ae2.Ae2Bridge;
import com.xiuming.xomnichain.compat.curios.CuriosBridge;
import com.xiuming.xomnichain.config.ServerConfigStore;
import com.xiuming.xomnichain.item.ChainToolItem;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public final class ChainTools
{
    private ChainTools()
    {
    }

    public static List<ItemStack> equipped(ServerPlayer player)
    {
        List<ItemStack> out = new ArrayList<>();

        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++)
        {
            ItemStack stack = player.getInventory().getItem(slot);

            if (stack.is(XOmniChain.CHAIN_TOOL))
            {
                out.add(stack);
            }
        }

        for (ItemStack stack : CuriosBridge.equippedChainTools(player))
        {
            if (stack.is(XOmniChain.CHAIN_TOOL) && !out.contains(stack))
            {
                out.add(stack);
            }
        }

        return out;
    }

    public static List<ItemStack> boundSorted(ServerPlayer player)
    {
        List<ItemStack> out = new ArrayList<>();

        for (ItemStack stack : equipped(player))
        {
            if (ChainToolItem.isBound(stack))
            {
                out.add(stack);
            }
        }

        out.sort(Comparator.comparingInt(ChainToolItem::priority).reversed());

        return out;
    }

    public static boolean hasBound(ServerPlayer player)
    {
        return !boundSorted(player).isEmpty();
    }

    public static ItemStack insert(ServerPlayer player, ItemStack stack)
    {
        if (!Ae2Bridge.isAvailable() || stack.isEmpty())
        {
            return stack;
        }

        if (!ServerConfigStore.get(player).routeToNetworks)
        {
            return stack;
        }

        ItemStack rest = stack;

        for (ItemStack tool : boundSorted(player))
        {
            if (rest.isEmpty())
            {
                break;
            }

            int accepted = Ae2Bridge.insert(player, ChainToolItem.dimension(tool), ChainToolItem.pos(tool), rest);

            if (accepted > 0)
            {
                if (rest == stack)
                {
                    rest = stack.copy();
                }

                rest.shrink(Math.min(accepted, rest.getCount()));
            }
        }

        return rest;
    }

    public static void adjustPriority(ServerPlayer player, int direction)
    {
        ItemStack held = player.getMainHandItem();

        if (!held.is(XOmniChain.CHAIN_TOOL) || direction == 0)
        {
            return;
        }

        int priority = ChainToolItem.priority(held) + direction;
        ChainToolItem.setPriority(held, priority);

        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        player.displayClientMessage(Component.translatable("xomnichain.message.chain_tool_priority",
                ChainToolItem.priority(held)), true);
    }
}
