package com.xiuming.xomnichain.forge;

import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.xiuming.xomnichain.platform.FluidHandler;
import com.xiuming.xomnichain.platform.ItemHandler;
import com.xiuming.xomnichain.platform.XocPlatform;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.items.IItemHandler;

final class ForgePlatform implements XocPlatform.Services
{
    @Override
    public boolean isModLoaded(String modId)
    {
        return ModList.get().isLoaded(modId);
    }

    @Override
    public ItemHandler itemHandler(Level level, BlockPos pos, Direction side)
    {
        if (level == null)
        {
            return null;
        }

        BlockEntity be = level.getBlockEntity(pos);

        if (be == null)
        {
            return null;
        }

        IItemHandler handler = be.getCapability(ForgeCapabilities.ITEM_HANDLER, side).orElse(null);

        return handler == null ? null : new ForgeItemHandler(handler);
    }

    @Override
    public FluidHandler fluidHandler(Level level, BlockPos pos, Direction side)
    {
        if (level == null)
        {
            return null;
        }

        BlockEntity be = level.getBlockEntity(pos);

        if (be == null)
        {
            return null;
        }

        IFluidHandler handler = be.getCapability(ForgeCapabilities.FLUID_HANDLER, side).orElse(null);

        return handler == null ? null : new ForgeFluidHandler(handler);
    }

    @Override
    public ItemHandler itemHandlerOf(Object object)
    {
        if (object instanceof IItemHandler handler)
        {
            return new ForgeItemHandler(handler);
        }

        if (object instanceof ICapabilityProvider provider)
        {
            IItemHandler handler = provider.getCapability(ForgeCapabilities.ITEM_HANDLER, null).orElse(null);

            return handler == null ? null : new ForgeItemHandler(handler);
        }

        return null;
    }

    @Override
    public FluidHandler fluidHandlerOf(Object object)
    {
        if (object instanceof IFluidHandler handler)
        {
            return new ForgeFluidHandler(handler);
        }

        if (object instanceof ICapabilityProvider provider)
        {
            IFluidHandler handler = provider.getCapability(ForgeCapabilities.FLUID_HANDLER, null).orElse(null);

            return handler == null ? null : new ForgeFluidHandler(handler);
        }

        return null;
    }

    @Override
    public boolean isItemHandlerType(Class<?> type)
    {
        return IItemHandler.class.isAssignableFrom(type);
    }

    @Override
    public boolean isFluidHandlerType(Class<?> type)
    {
        return IFluidHandler.class.isAssignableFrom(type);
    }

    @Override
    public void sendToServer(String type, byte[] payload)
    {
        ForgeNetwork.sendToServer(type, payload);
    }

    @Override
    public void sendToPlayer(ServerPlayer player, String type, byte[] payload)
    {
        ForgeNetwork.sendToPlayer(player, type, payload);
    }

    @Override
    public boolean canSendToServer(String type)
    {
        return ForgeClientNet.canSend();
    }

    @Override
    public ServerPlayer createFakePlayer(ServerLevel level, UUID id, String name)
    {
        return FakePlayerFactory.get(level, new GameProfile(id, name));
    }

    @Override
    public void playerDestroyItem(ServerPlayer player, ItemStack stack, InteractionHand hand)
    {
        ForgeEventFactory.onPlayerDestroyItem(player, stack, hand);
    }

    @Override
    public boolean hasEnergyStorage(ItemStack stack)
    {
        return stack.getCapability(ForgeCapabilities.ENERGY).isPresent();
    }

    @Override
    public CompoundTag playerPersisted(ServerPlayer player)
    {
        return player.getPersistentData();
    }

    @Override
    public boolean canHarvestBlock(Level level, BlockPos pos, BlockState state, Player player)
    {
        return state.canHarvestBlock(level, pos, player);
    }

    @Override
    public boolean onDestroyedByPlayer(Level level, BlockPos pos, BlockState state, Player player,
                                       boolean willHarvest, FluidState fluid)
    {
        return state.onDestroyedByPlayer(level, pos, player, willHarvest, fluid);
    }

    @Override
    public void addTicket(ServerLevel level, TicketType<UUID> type, ChunkPos pos, int distance, UUID owner,
                          boolean forceTicks)
    {
        level.getChunkSource().addRegionTicket(type, pos, distance, owner, forceTicks);
    }

    @Override
    public void removeTicket(ServerLevel level, TicketType<UUID> type, ChunkPos pos, int distance, UUID owner,
                             boolean forceTicks)
    {
        level.getChunkSource().removeRegionTicket(type, pos, distance, owner, forceTicks);
    }

    @Override
    public Fluid bucketFluid(ItemStack stack)
    {
        return stack.getItem() instanceof BucketItem bucket ? bucket.getFluid() : null;
    }
}
