package com.xiuming.xomnichain.net;

import com.xiuming.xomnichain.client.ClientChainState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

public record ChainStatusPayload(int total, int done, boolean finished, int scanDone, int scanTotal,
                                 boolean capped) implements XocMessage
{
    public static final String TYPE_NAME = "chain_status";

    public static ChainStatusPayload idle()
    {
        return new ChainStatusPayload(0, 0, true, 0, 0, false);
    }

    @Override
    public String type()
    {
        return TYPE_NAME;
    }

    @Override
    public void write(FriendlyByteBuf buffer)
    {
        buffer.writeVarInt(total);
        buffer.writeVarInt(done);
        buffer.writeBoolean(finished);
        buffer.writeVarInt(scanDone);
        buffer.writeVarInt(scanTotal);
        buffer.writeBoolean(capped);
    }

    public static ChainStatusPayload read(FriendlyByteBuf buffer)
    {
        return new ChainStatusPayload(buffer.readVarInt(), buffer.readVarInt(), buffer.readBoolean(),
                buffer.readVarInt(), buffer.readVarInt(), buffer.readBoolean());
    }

    @Override
    public void handle(boolean clientSide, ServerPlayer player)
    {
        ClientChainState.update(total, done, finished, scanDone, scanTotal, capped);
    }
}
