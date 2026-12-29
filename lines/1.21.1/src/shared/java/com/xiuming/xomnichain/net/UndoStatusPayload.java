package com.xiuming.xomnichain.net;

import com.xiuming.xomnichain.client.ClientUndoState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

public record UndoStatusPayload(boolean available, int seconds) implements XocMessage
{
    public static final String TYPE_NAME = "undo_status";

    @Override
    public String type()
    {
        return TYPE_NAME;
    }

    @Override
    public void write(FriendlyByteBuf buffer)
    {
        buffer.writeBoolean(available);
        buffer.writeVarInt(seconds);
    }

    public static UndoStatusPayload read(FriendlyByteBuf buffer)
    {
        return new UndoStatusPayload(buffer.readBoolean(), buffer.readVarInt());
    }

    @Override
    public void handle(boolean clientSide, ServerPlayer player)
    {
        ClientUndoState.update(available, seconds);
    }
}
