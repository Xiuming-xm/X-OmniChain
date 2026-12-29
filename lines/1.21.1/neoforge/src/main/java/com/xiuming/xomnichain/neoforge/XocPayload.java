package com.xiuming.xomnichain.neoforge;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.net.XocNet;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record XocPayload(String messageType, byte[] data) implements CustomPacketPayload
{
    public static final CustomPacketPayload.Type<XocPayload> ID =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(XOmniChain.MOD_ID, XocNet.CHANNEL));

    public static final StreamCodec<RegistryFriendlyByteBuf, XocPayload> CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUtf(payload.messageType(), 64);
                buffer.writeByteArray(payload.data());
            },
            buffer -> new XocPayload(buffer.readUtf(64), buffer.readByteArray()));

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type()
    {
        return ID;
    }
}
