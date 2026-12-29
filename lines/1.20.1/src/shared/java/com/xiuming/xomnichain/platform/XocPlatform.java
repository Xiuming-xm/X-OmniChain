package com.xiuming.xomnichain.platform;

import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

public final class XocPlatform
{
    public interface Services
    {
        boolean isModLoaded(String modId);

        ItemHandler itemHandler(Level level, BlockPos pos, Direction side);

        FluidHandler fluidHandler(Level level, BlockPos pos, Direction side);

        ItemHandler itemHandlerOf(Object object);

        FluidHandler fluidHandlerOf(Object object);

        boolean isItemHandlerType(Class<?> type);

        boolean isFluidHandlerType(Class<?> type);

        void sendToServer(String type, byte[] payload);

        void sendToPlayer(ServerPlayer player, String type, byte[] payload);

        boolean canSendToServer(String type);

        ServerPlayer createFakePlayer(ServerLevel level, UUID id, String name);

        void playerDestroyItem(ServerPlayer player, ItemStack stack, InteractionHand hand);

        boolean hasEnergyStorage(ItemStack stack);

        CompoundTag playerPersisted(ServerPlayer player);

        boolean canHarvestBlock(Level level, BlockPos pos, BlockState state, Player player);

        boolean onDestroyedByPlayer(Level level, BlockPos pos, BlockState state, Player player,
                                    boolean willHarvest, FluidState fluid);

        void addTicket(ServerLevel level, TicketType<UUID> type, ChunkPos pos, int distance, UUID owner,
                       boolean forceTicks);

        void removeTicket(ServerLevel level, TicketType<UUID> type, ChunkPos pos, int distance, UUID owner,
                          boolean forceTicks);

        Fluid bucketFluid(ItemStack stack);
    }

    private static Services services;

    private XocPlatform()
    {
    }

    public static void install(Services impl)
    {
        services = impl;
    }

    public static boolean isInstalled()
    {
        return services != null;
    }

    private static Services svc()
    {
        if (services == null)
        {
            throw new IllegalStateException("XocPlatform was not installed");
        }

        return services;
    }

    public static boolean isModLoaded(String modId)
    {
        return services != null && services.isModLoaded(modId);
    }

    public static ItemHandler itemHandler(Level level, BlockPos pos, Direction side)
    {
        return services == null ? null : services.itemHandler(level, pos, side);
    }

    public static FluidHandler fluidHandler(Level level, BlockPos pos, Direction side)
    {
        return services == null ? null : services.fluidHandler(level, pos, side);
    }

    public static ItemHandler itemHandlerOf(Object object)
    {
        return services == null ? null : services.itemHandlerOf(object);
    }

    public static FluidHandler fluidHandlerOf(Object object)
    {
        return services == null ? null : services.fluidHandlerOf(object);
    }

    public static boolean isItemHandlerType(Class<?> type)
    {
        return services != null && services.isItemHandlerType(type);
    }

    public static boolean isFluidHandlerType(Class<?> type)
    {
        return services != null && services.isFluidHandlerType(type);
    }

    public static void sendToServer(String type, byte[] payload)
    {
        svc().sendToServer(type, payload);
    }

    public static void sendToPlayer(ServerPlayer player, String type, byte[] payload)
    {
        svc().sendToPlayer(player, type, payload);
    }

    public static boolean canSendToServer(String type)
    {
        return services != null && services.canSendToServer(type);
    }

    public static ServerPlayer createFakePlayer(ServerLevel level, UUID id, String name)
    {
        return services == null ? null : services.createFakePlayer(level, id, name);
    }

    public static void playerDestroyItem(ServerPlayer player, ItemStack stack, InteractionHand hand)
    {
        if (services != null)
        {
            services.playerDestroyItem(player, stack, hand);
        }
    }

    public static boolean hasEnergyStorage(ItemStack stack)
    {
        return services != null && services.hasEnergyStorage(stack);
    }

    public static CompoundTag playerPersisted(ServerPlayer player)
    {
        return services == null ? new CompoundTag() : services.playerPersisted(player);
    }

    public static boolean canHarvestBlock(Level level, BlockPos pos, BlockState state, Player player)
    {
        if (services != null)
        {
            return services.canHarvestBlock(level, pos, state, player);
        }

        return player.hasCorrectToolForDrops(state);
    }

    public static boolean onDestroyedByPlayer(Level level, BlockPos pos, BlockState state, Player player,
                                              boolean willHarvest, FluidState fluid)
    {
        if (services != null)
        {
            return services.onDestroyedByPlayer(level, pos, state, player, willHarvest, fluid);
        }

        if (level.isClientSide())
        {
            return level.setBlock(pos, fluid.createLegacyBlock(), 11);
        }

        return level.removeBlock(pos, false);
    }

    public static void addTicket(ServerLevel level, TicketType<UUID> type, ChunkPos pos, int distance, UUID owner,
                                 boolean forceTicks)
    {
        if (services != null)
        {
            services.addTicket(level, type, pos, distance, owner, forceTicks);
        }
    }

    public static void removeTicket(ServerLevel level, TicketType<UUID> type, ChunkPos pos, int distance, UUID owner,
                                    boolean forceTicks)
    {
        if (services != null)
        {
            services.removeTicket(level, type, pos, distance, owner, forceTicks);
        }
    }

    public static Fluid bucketFluid(ItemStack stack)
    {
        return services == null ? null : services.bucketFluid(stack);
    }
}
