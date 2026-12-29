package com.xiuming.xomnichain.net;

import com.xiuming.xomnichain.chain.ChainEngine;
import com.xiuming.xomnichain.chain.FillJob;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

public record CancelChainPayload() implements XocMessage
{
    public static final String TYPE_NAME = "cancel_chain";

    @Override
    public String type()
    {
        return TYPE_NAME;
    }

    @Override
    public void write(FriendlyByteBuf buffer)
    {
    }

    public static CancelChainPayload read(FriendlyByteBuf buffer)
    {
        return new CancelChainPayload();
    }

    @Override
    public void handle(boolean clientSide, ServerPlayer player)
    {
        if (player != null)
        {
            ChainEngine.cancel(player);
            FillJob.cancel(player);
        }
    }
}
