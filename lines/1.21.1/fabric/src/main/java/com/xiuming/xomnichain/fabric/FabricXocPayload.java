package com.xiuming.xomnichain.fabric;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.net.XocNet;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record FabricXocPayload(String messageType, byte[] data) implements CustomPacketPayload
{
    public static final CustomPacketPayload.Type<FabricXocPayload> ID = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(XOmniChain.MOD_ID, XocNet.CHANNEL));

    public static final StreamCodec<ByteBuf, FabricXocPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(64), FabricXocPayload::messageType,
            ByteBufCodecs.BYTE_ARRAY, FabricXocPayload::data,
            FabricXocPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type()
    {
        return ID;
    }
}
