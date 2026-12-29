package com.xiuming.xomnichain.neoforge;

import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.xiuming.xomnichain.net.XocNet;
import com.xiuming.xomnichain.platform.FluidHandler;
import com.xiuming.xomnichain.platform.FluidStack;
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
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;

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

        ResourceHandler<ItemResource> handler = Capabilities.Item.BLOCK.getCapability(level, pos,
                level.getBlockState(pos), level.getBlockEntity(pos), side);

        return handler == null ? null : new NeoForgeResourceItemHandler(handler);
    }

    @Override
    public FluidHandler fluidHandler(Level level, BlockPos pos, Direction side)
    {
        if (level == null)
        {
            return null;
        }

        ResourceHandler<FluidResource> handler = Capabilities.Fluid.BLOCK.getCapability(level, pos,
                level.getBlockState(pos), level.getBlockEntity(pos), side);

        return handler == null ? null : new NeoForgeResourceFluidHandler(handler);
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
        return IItemHandler.class.isAssignableFrom(type) || ResourceHandler.asClass().isAssignableFrom(type);
    }

    @Override
    public boolean isFluidHandlerType(Class<?> type)
    {
        return IFluidHandler.class.isAssignableFrom(type) || ResourceHandler.asClass().isAssignableFrom(type);
    }

    @Override
    public void sendToServer(String type, byte[] payload)
    {
        ClientPacketDistributor.sendToServer(new XocPayload(type, payload));
    }

    @Override
    public void sendToPlayer(ServerPlayer player, String type, byte[] payload)
    {
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, new XocPayload(type, payload));
    }

    @Override
    public boolean canSendToServer(String type)
    {
        try
        {
            Minecraft minecraft = Minecraft.getInstance();

            return minecraft.getConnection() != null
                    && minecraft.getConnection().getConnection().isConnected();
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

        try
        {
            return Capabilities.Energy.ITEM.getCapability(stack, ItemAccess.forStack(stack)) != null;
        }
        catch (Throwable t)
        {
            return false;
        }
    }

    @Override
    public CompoundTag playerPersisted(ServerPlayer player)
    {
        return player.getPersistentData();
    }

    @Override
    public boolean canHarvestBlock(Level level, BlockPos pos, BlockState state, Player player)
    {

        return player.hasCorrectToolForDrops(state);
    }

    @Override
    public boolean onDestroyedByPlayer(Level level, BlockPos pos, BlockState state, Player player,
                                       boolean willHarvest, FluidState fluid)
    {

        if (level.isClientSide())
        {
            return level.setBlock(pos, fluid.createLegacyBlock(), 11);
        }

        return level.removeBlock(pos, false);
    }

    private static final TicketType LOADING_TICKET =
            new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING);

    private static final TicketType TICKING_TICKET =
            new TicketType(TicketType.NO_TIMEOUT,
                    TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE);

    @Override
    public void addTicket(ServerLevel level, boolean forceTicks, ChunkPos pos, int distance)
    {

        level.getChunkSource().addTicketWithRadius(forceTicks ? TICKING_TICKET : LOADING_TICKET, pos, distance);
    }

    @Override
    public void removeTicket(ServerLevel level, boolean forceTicks, ChunkPos pos, int distance)
    {
        level.getChunkSource().removeTicketWithRadius(forceTicks ? TICKING_TICKET : LOADING_TICKET, pos, distance);
    }

    @Override
    public Fluid bucketFluid(ItemStack stack)
    {
        return stack.getItem() instanceof BucketItem bucket ? bucket.getContent() : null;
    }
}
