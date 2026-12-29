package com.xiuming.xomnichain.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

public interface XocMessage
{

    String type();

    void write(FriendlyByteBuf buf);

    void handle(boolean clientSide, ServerPlayer player);
}
