package com.xiuming.xomnichain.net;

import com.xiuming.xomnichain.client.config.XocConfigManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

public record ConfigSyncPayload(String optionsJson) implements XocMessage
{
    public static final String TYPE_NAME = "config_sync";

    @Override
    public String type()
    {
        return TYPE_NAME;
    }

    @Override
    public void write(FriendlyByteBuf buffer)
    {
        buffer.writeUtf(optionsJson);
    }

    public static ConfigSyncPayload read(FriendlyByteBuf buffer)
    {
        return new ConfigSyncPayload(buffer.readUtf());
    }

    @Override
    public void handle(boolean clientSide, ServerPlayer player)
    {
        XocConfigManager.adoptFromServer(optionsJson);
    }
}
