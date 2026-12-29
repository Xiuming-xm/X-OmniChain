package com.xiuming.xomnichain.net;

import com.xiuming.xomnichain.chain.ChainEngine;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

public record UndoChainPayload() implements XocMessage
{
    public static final String TYPE_NAME = "undo_chain";

    @Override
    public String type()
    {
        return TYPE_NAME;
    }

    @Override
    public void write(FriendlyByteBuf buffer)
    {
    }

    public static UndoChainPayload read(FriendlyByteBuf buffer)
    {
        return new UndoChainPayload();
    }

    @Override
    public void handle(boolean clientSide, ServerPlayer player)
    {
        if (player != null)
        {
            ChainEngine.undo(player);
        }
    }
}
