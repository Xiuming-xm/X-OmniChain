package com.xiuming.xomnichain.compat.backpack;

import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import com.xiuming.xomnichain.neoforge.NeoForgeFluidHandler;
import com.xiuming.xomnichain.neoforge.NeoForgeItemHandler;
import com.xiuming.xomnichain.platform.FluidHandler;
import com.xiuming.xomnichain.platform.ItemHandler;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackBlockEntity;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.BackpackLinkedStorageResolver;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.IBackpackWrapper;

final class BackpackDirect
{
    private BackpackDirect()
    {
    }

    static boolean isBackpack(Level level, BlockPos pos)
    {
        return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof BackpackBlockEntity;
    }

    static BackpackBridge.Capture capture(ServerLevel level, BlockPos pos)
    {
        BlockEntity entity = level.getBlockEntity(pos);

        if (!(entity instanceof BackpackBlockEntity backpack))
        {
            return null;
        }

        IBackpackWrapper wrapper = backpack.getBackpackWrapper();

        if (wrapper == null)
        {
            return null;
        }

        wrapper.getInventoryForInputOutput();

        UUID uuid = wrapper.getContentsUuid().orElse(null);

        if (uuid == null)
        {
            return null;
        }

        wrapper.setContentsUuid(uuid);
        ItemStack stack = wrapper.getBackpack().copy();

        if (stack.isEmpty())
        {
            return null;
        }

        return new BackpackBridge.Capture(uuid, stack);
    }

    static BackpackBridge.Access access(ServerPlayer player,
            ResourceKey<Level> dimension, BlockPos pos, String uuidText, ItemStack stored)
    {
        IBackpackWrapper wrapper = null;
        ServerLevel target = player.level().getServer() == null ? null : player.level().getServer().getLevel(dimension);

        if (target != null && pos != null && target.isLoaded(pos))
        {
            BlockEntity entity = target.getBlockEntity(pos);

            if (entity instanceof BackpackBlockEntity backpack)
            {
                IBackpackWrapper candidate = backpack.getBackpackWrapper();

                if (candidate != null && (uuidText == null || uuidText.isEmpty()
                        || candidate.getContentsUuid()
                                .map(found -> found.toString().equals(uuidText))
                                .orElse(false)))
                {
                    wrapper = candidate;
                }
            }
        }

        if (wrapper == null && stored != null && !stored.isEmpty() && target != null)
        {

            wrapper = BackpackLinkedStorageResolver.resolveOrCreate(target, stored.copy());
        }

        if (wrapper == null)
        {
            return null;
        }

        IItemHandler items = wrapper.getInventoryForInputOutput();
        IFluidHandler fluid = wrapper.getFluidHandler()
                .map(handler -> (IFluidHandler) handler)
                .orElse(null);

        ItemHandler itemsOut = items == null ? null : new NeoForgeItemHandler(items);
        FluidHandler fluidOut = fluid == null ? null : new NeoForgeFluidHandler(fluid);

        return new BackpackBridge.Access(itemsOut, fluidOut);
    }
}
