package com.xiuming.xomnichain.net;

import com.xiuming.xomnichain.container.ChainTools;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

public record ChainToolScrollPayload(int direction) implements XocMessage
{
    public static final String TYPE_NAME = "chain_tool_scroll";

    @Override
    public String type()
    {
        return TYPE_NAME;
    }

    @Override
    public void write(FriendlyByteBuf buffer)
    {
        buffer.writeVarInt(direction);
    }

    public static ChainToolScrollPayload read(FriendlyByteBuf buffer)
    {
        return new ChainToolScrollPayload(buffer.readVarInt());
    }

    @Override
    public void handle(boolean clientSide, ServerPlayer player)
    {
        if (player != null)
        {
            ChainTools.adjustPriority(player, direction);
        }
    }
}
