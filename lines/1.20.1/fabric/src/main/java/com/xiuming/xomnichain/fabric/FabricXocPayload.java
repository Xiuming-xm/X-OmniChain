package com.xiuming.xomnichain.fabric;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.net.XocNet;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

public final class FabricXocPayload
{
    public static final ResourceLocation ID = new ResourceLocation(XOmniChain.MOD_ID, XocNet.CHANNEL);

    private FabricXocPayload()
    {
    }

    public static FriendlyByteBuf write(String messageType, byte[] data)
    {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeUtf(messageType, 64);
        buf.writeByteArray(data);

        return buf;
    }
}
