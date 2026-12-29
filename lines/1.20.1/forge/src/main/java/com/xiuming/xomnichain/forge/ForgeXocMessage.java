package com.xiuming.xomnichain.forge;

import net.minecraft.network.FriendlyByteBuf;

final class ForgeXocMessage
{
    private final String type;
    private final byte[] data;

    ForgeXocMessage(String type, byte[] data)
    {
        this.type = type;
        this.data = data;
    }

    String type()
    {
        return type;
    }

    byte[] data()
    {
        return data;
    }

    void encode(FriendlyByteBuf buf)
    {
        buf.writeUtf(type, 64);
        buf.writeByteArray(data);
    }

    static ForgeXocMessage decode(FriendlyByteBuf buf)
    {
        return new ForgeXocMessage(buf.readUtf(64), buf.readByteArray());
    }
}
