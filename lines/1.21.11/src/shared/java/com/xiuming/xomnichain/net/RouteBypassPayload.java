package com.xiuming.xomnichain.net;

import com.xiuming.xomnichain.event.KeyState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public record RouteBypassPayload(boolean bypass) implements XocMessage
{
    public static final String TYPE_NAME = "route_bypass";

    @Override
    public String type()
    {
        return TYPE_NAME;
    }

    @Override
    public void write(FriendlyByteBuf buffer)
    {
        buffer.writeBoolean(bypass);
    }

    public static RouteBypassPayload read(FriendlyByteBuf buffer)
    {
        return new RouteBypassPayload(buffer.readBoolean());
    }

    @Override
    public void handle(boolean clientSide, ServerPlayer player)
    {
        if (player != null)
        {
            KeyState.setBypass(player, bypass);
            player.displayClientMessage(Component.translatable(
                    bypass ? "xomnichain.message.route_bypass_on"
                            : "xomnichain.message.route_bypass_off"), true);
        }
    }
}
