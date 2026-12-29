package com.xiuming.xomnichain.net;

import com.xiuming.xomnichain.client.config.XocConfigManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

public record ConfigAckPayload(int revision, int groups, int seq) implements XocMessage
{
    public static final String TYPE_NAME = "config_ack";

    @Override
    public String type()
    {
        return TYPE_NAME;
    }

    @Override
    public void write(FriendlyByteBuf buffer)
    {
        buffer.writeVarInt(revision);
        buffer.writeVarInt(groups);
        buffer.writeVarInt(seq);
    }

    public static ConfigAckPayload read(FriendlyByteBuf buffer)
    {
        return new ConfigAckPayload(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt());
    }

    @Override
    public void handle(boolean clientSide, ServerPlayer player)
    {
        XocConfigManager.acceptRevision(revision, groups);
    }
}
