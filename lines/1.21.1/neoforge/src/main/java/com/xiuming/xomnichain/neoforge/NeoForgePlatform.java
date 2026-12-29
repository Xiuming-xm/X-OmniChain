package com.xiuming.xomnichain.neoforge;

import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.xiuming.xomnichain.net.XocNet;
import com.xiuming.xomnichain.platform.FluidHandler;
import com.xiuming.xomnichain.platform.ItemHandler;
import com.xiuming.xomnichain.platform.XocPlatform;
import net.minecraft.client.Minecraft;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

public final class NeoForgePlatform implements XocPlatform.Services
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

        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side);

        return handler == null ? null : new NeoForgeItemHandler(handler);
    }

    @Override
    public FluidHandler fluidHandler(Level level, BlockPos pos, Direction side)
    {
        if (level == null)
        {
            return null;
        }

        IFluidHandler handler = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, side);

        return handler == null ? null : new NeoForgeFluidHandler(handler);
    }

    @Override
    public ItemHandler itemHandlerOf(Object object)
    {
        return object instanceof IItemHandler handler ? new NeoForgeItemHandler(handler) : null;
    }

    @Override
    public FluidHandler fluidHandlerOf(Object object)
    {
        return object instanceof IFluidHandler handler ? new NeoForgeFluidHandler(handler) : null;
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
        PacketDistributor.sendToServer(new XocPayload(type, payload));
    }

    @Override
    public void sendToPlayer(ServerPlayer player, String type, byte[] payload)
    {
        PacketDistributor.sendToPlayer(player, new XocPayload(type, payload));
    }

    @Override
    public boolean canSendToServer(String type)
    {
        try
        {
            Minecraft minecraft = Minecraft.getInstance();

            return minecraft.getConnection() != null
                    && NetworkRegistry.hasChannel(minecraft.getConnection(), XocPayload.ID.id());
        }
        catch (Throwable t)
        {
            return false;
        }
    }

    @Override
    public ServerPlayer createFakePlayer(ServerLevel level, UUID id, String name)
    {
        return FakePlayerFactory.get(level, new GameProfile(id, name));
    }

    @Override
    public void playerDestroyItem(ServerPlayer player, ItemStack stack, InteractionHand hand)
    {
        EventHooks.onPlayerDestroyItem(player, stack, hand);
    }

    @Override
    public boolean hasEnergyStorage(ItemStack stack)
    {
        return Capabilities.EnergyStorage.ITEM.getCapability(stack, null) != null;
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
        return stack.getItem() instanceof BucketItem bucket ? bucket.content : null;
    }
}
