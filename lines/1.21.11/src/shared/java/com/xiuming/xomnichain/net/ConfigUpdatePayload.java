package com.xiuming.xomnichain.net;

import com.xiuming.xomnichain.config.ConfigIO;
import com.xiuming.xomnichain.config.ServerConfigStore;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

public record ConfigUpdatePayload(String json, String optionsJson, int seq) implements XocMessage
{
    public static final String TYPE_NAME = "config_update";

    @Override
    public String type()
    {
        return TYPE_NAME;
    }

    @Override
    public void write(FriendlyByteBuf buffer)
    {
        buffer.writeUtf(json);
        buffer.writeUtf(optionsJson);
        buffer.writeVarInt(seq);
    }

    public static ConfigUpdatePayload read(FriendlyByteBuf buffer)
    {
        return new ConfigUpdatePayload(buffer.readUtf(), buffer.readUtf(), buffer.readVarInt());
    }

    @Override
    public void handle(boolean clientSide, ServerPlayer player)
    {
        if (player == null)
        {
            return;
        }

        int revision = ServerConfigStore.put(player, ConfigIO.fromJson(json), seq);

        if (revision < 0)
        {

            revision = ServerConfigStore.revision(player);
        }
        else
        {
            ServerConfigStore.putArchive(player, optionsJson);
        }

        XocNet.sendToPlayer(player,
                new ConfigAckPayload(revision, ServerConfigStore.get(player).groups.size(), seq));
    }
}
