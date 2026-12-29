package com.xiuming.xomnichain.fabric;

import java.util.UUID;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.mixin.BucketContentAccessor;
import com.xiuming.xomnichain.net.XocNet;
import com.xiuming.xomnichain.platform.FluidHandler;
import com.xiuming.xomnichain.platform.ItemHandler;
import com.xiuming.xomnichain.platform.XocPlatform;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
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

public final class FabricPlatform implements XocPlatform.Services
{

    private static final AttachmentType<CompoundTag> PLAYER_DATA = AttachmentRegistry.createPersistent(
            Identifier.fromNamespaceAndPath(XOmniChain.MOD_ID, "player_data"), CompoundTag.CODEC);

    @Override
    public boolean isModLoaded(String modId)
    {
        return FabricLoader.getInstance().isModLoaded(modId);
    }

    @Override
    public ItemHandler itemHandler(Level level, BlockPos pos, Direction side)
    {
        if (level == null)
        {
            return null;
        }

        Storage<ItemVariant> storage = ItemStorage.SIDED.find(level, pos, side);

        return storage == null ? null : new FabricItemHandler(storage);
    }

    @Override
    public FluidHandler fluidHandler(Level level, BlockPos pos, Direction side)
    {
        if (level == null)
        {
            return null;
        }

        Storage<FluidVariant> storage = FluidStorage.SIDED.find(level, pos, side);

        return storage == null ? null : new FabricFluidHandler(storage);
    }

    @Override
    public ItemHandler itemHandlerOf(Object object)
    {

        return null;
    }

    @Override
    public FluidHandler fluidHandlerOf(Object object)
    {
        return null;
    }

    @Override
    public boolean isItemHandlerType(Class<?> type)
    {
        return false;
    }

    @Override
    public boolean isFluidHandlerType(Class<?> type)
    {
        return false;
    }

    @Override
    public void sendToServer(String type, byte[] payload)
    {
        ClientPlayNetworking.send(new FabricXocPayload(type, payload));
    }

    @Override
    public void sendToPlayer(ServerPlayer player, String type, byte[] payload)
    {
        ServerPlayNetworking.send(player, new FabricXocPayload(type, payload));
    }

    @Override
    public boolean canSendToServer(String type)
    {
        try
        {
            return ClientPlayNetworking.canSend(FabricXocPayload.ID);
        }
        catch (Throwable t)
        {
            return false;
        }
    }

    @Override
    public ServerPlayer createFakePlayer(ServerLevel level, UUID id, String name)
    {

        return null;
    }

    @Override
    public void playerDestroyItem(ServerPlayer player, ItemStack stack, InteractionHand hand)
    {

    }

    @Override
    public boolean hasEnergyStorage(ItemStack stack)
    {

        return false;
    }

    @Override
    public CompoundTag playerPersisted(ServerPlayer player)
    {
        return player.getAttachedOrCreate(PLAYER_DATA);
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
        return stack.getItem() instanceof BucketItem bucket
                ? ((BucketContentAccessor) bucket).xoc$content() : null;
    }
}
