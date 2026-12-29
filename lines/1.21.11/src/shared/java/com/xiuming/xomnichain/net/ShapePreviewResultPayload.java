package com.xiuming.xomnichain.net;

import java.util.ArrayList;
import java.util.List;

import com.xiuming.xomnichain.client.ClientChainState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

public record ShapePreviewResultPayload(BlockPos pos, int total, List<BlockPos> positions)
        implements XocMessage
{
    public static final String TYPE_NAME = "shape_preview_result";

    @Override
    public String type()
    {
        return TYPE_NAME;
    }

    @Override
    public void write(FriendlyByteBuf buffer)
    {
        buffer.writeLong(pos.asLong());
        buffer.writeVarInt(total);
        buffer.writeVarInt(positions.size());

        for (BlockPos p : positions)
        {
            buffer.writeLong(p.asLong());
        }
    }

    public static ShapePreviewResultPayload read(FriendlyByteBuf buffer)
    {
        BlockPos pos = BlockPos.of(buffer.readLong());
        int total = buffer.readVarInt();
        int count = buffer.readVarInt();
        List<BlockPos> positions = new ArrayList<>(Math.min(count, 4096));

        for (int i = 0; i < count; i++)
        {
            positions.add(BlockPos.of(buffer.readLong()));
        }

        return new ShapePreviewResultPayload(pos, total, positions);
    }

    @Override
    public void handle(boolean clientSide, ServerPlayer player)
    {
        ClientChainState.setServerPreview(pos, positions, total);
    }
}
