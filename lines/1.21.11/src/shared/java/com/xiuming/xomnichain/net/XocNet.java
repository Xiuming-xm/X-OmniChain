package com.xiuming.xomnichain.net;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.platform.XocPlatform;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

public final class XocNet
{

    public static final String CHANNEL = "main";

    private static final Map<String, Function<FriendlyByteBuf, XocMessage>> DECODERS =
            new ConcurrentHashMap<>();

    private static volatile boolean registered;

    private XocNet()
    {
    }

    public static void init()
    {
        if (registered)
        {
            return;
        }

        registered = true;
        register(ConfigUpdatePayload.TYPE_NAME, ConfigUpdatePayload::read);
        register(KeyStatePayload.TYPE_NAME, KeyStatePayload::read);
        register(CancelChainPayload.TYPE_NAME, CancelChainPayload::read);
        register(UndoChainPayload.TYPE_NAME, UndoChainPayload::read);
        register(BindScrollPayload.TYPE_NAME, BindScrollPayload::read);
        register(ChainToolScrollPayload.TYPE_NAME, ChainToolScrollPayload::read);
        register(ShapePreviewQueryPayload.TYPE_NAME, ShapePreviewQueryPayload::read);
        register(ShapePreviewResultPayload.TYPE_NAME, ShapePreviewResultPayload::read);
        register(RouteBypassPayload.TYPE_NAME, RouteBypassPayload::read);
        register(UndoStatusPayload.TYPE_NAME, UndoStatusPayload::read);
        register(ChainStatusPayload.TYPE_NAME, ChainStatusPayload::read);
        register(BoundSyncPayload.TYPE_NAME, BoundSyncPayload::read);
        register(ConfigSyncPayload.TYPE_NAME, ConfigSyncPayload::read);
        register(ConfigAckPayload.TYPE_NAME, ConfigAckPayload::read);
    }

    public static void register(String type, Function<FriendlyByteBuf, XocMessage> decoder)
    {
        DECODERS.put(type, decoder);
    }

    public static byte[] encode(XocMessage message)
    {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        try
        {
            message.write(buf);

            return ByteBufUtil.getBytes(buf);
        }
        finally
        {
            buf.release();
        }
    }

    public static void dispatch(String type, byte[] payload, boolean clientSide, ServerPlayer player)
    {
        Function<FriendlyByteBuf, XocMessage> decoder = DECODERS.get(type);

        if (decoder == null)
        {
            XOmniChain.LOGGER.warn("[chain] unknown message type {}", type);

            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(payload));

        try
        {
            XocMessage message = decoder.apply(buf);

            if (message != null)
            {
                message.handle(clientSide, player);
            }
        }
        catch (Throwable t)
        {
            XOmniChain.LOGGER.error("[chain] failed to handle message {}", type, t);
        }
        finally
        {
            buf.release();
        }
    }

    public static void sendToServer(XocMessage message)
    {
        XocPlatform.sendToServer(message.type(), encode(message));
    }

    public static void sendToPlayer(ServerPlayer player, XocMessage message)
    {
        XocPlatform.sendToPlayer(player, message.type(), encode(message));
    }

    public static boolean canSendToServer(XocMessage message)
    {
        return XocPlatform.canSendToServer(message.type());
    }
}
