package com.xiuming.xomnichain.net;

import com.xiuming.xomnichain.event.KeyState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

public record KeyStatePayload(boolean chain, boolean bind) implements XocMessage
{
    public static final String TYPE_NAME = "key_state";

    @Override
    public String type()
    {
        return TYPE_NAME;
    }

    @Override
    public void write(FriendlyByteBuf buffer)
    {
        buffer.writeBoolean(chain);
        buffer.writeBoolean(bind);
    }

    public static KeyStatePayload read(FriendlyByteBuf buffer)
    {
        return new KeyStatePayload(buffer.readBoolean(), buffer.readBoolean());
    }

    @Override
    public void handle(boolean clientSide, ServerPlayer player)
    {
        if (player != null)
        {
            KeyState.set(player, chain, bind);
        }
    }
}
