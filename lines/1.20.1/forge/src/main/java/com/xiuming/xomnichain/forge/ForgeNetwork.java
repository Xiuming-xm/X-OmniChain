package com.xiuming.xomnichain.forge;

import java.util.function.Supplier;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.net.XocNet;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

final class ForgeNetwork
{
    private static final String PROTOCOL = "1";

    static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(XOmniChain.MOD_ID, XocNet.CHANNEL),
            () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private ForgeNetwork()
    {
    }

    static void register()
    {
        CHANNEL.registerMessage(0, ForgeXocMessage.class, ForgeXocMessage::encode, ForgeXocMessage::decode,
                ForgeNetwork::handle);
    }

    static void sendToServer(String type, byte[] payload)
    {
        CHANNEL.sendToServer(new ForgeXocMessage(type, payload));
    }

    static void sendToPlayer(ServerPlayer player, String type, byte[] payload)
    {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new ForgeXocMessage(type, payload));
    }

    private static void handle(ForgeXocMessage msg, Supplier<NetworkEvent.Context> ctxSupplier)
    {
        NetworkEvent.Context ctx = ctxSupplier.get();

        if (ctx.getDirection() == NetworkDirection.PLAY_TO_SERVER)
        {
            ServerPlayer player = ctx.getSender();
            ctx.enqueueWork(() -> XocNet.dispatch(msg.type(), msg.data(), false, player));
        }
        else
        {
            ctx.enqueueWork(() -> XocNet.dispatch(msg.type(), msg.data(), true, null));
        }

        ctx.setPacketHandled(true);
    }
}
