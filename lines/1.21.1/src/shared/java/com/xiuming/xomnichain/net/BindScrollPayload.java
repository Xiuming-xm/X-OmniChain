package com.xiuming.xomnichain.net;

import com.xiuming.xomnichain.container.BoundContainers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

public record BindScrollPayload(int direction) implements XocMessage
{
    public static final String TYPE_NAME = "bind_scroll";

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

    public static BindScrollPayload read(FriendlyByteBuf buffer)
    {
        return new BindScrollPayload(buffer.readVarInt());
    }

    @Override
    public void handle(boolean clientSide, ServerPlayer player)
    {
        if (player == null || direction == 0)
        {
            return;
        }

        BoundContainers.cyclePriority(player, direction > 0 ? 1 : -1);
        BoundContainers.sync(player);
    }
}
