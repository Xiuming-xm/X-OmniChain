package com.xiuming.xomnichain.net;

import java.util.ArrayList;
import java.util.List;

import com.xiuming.xomnichain.client.ClientChainState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

public record BoundSyncPayload(List<BlockPos> positions, List<Integer> priorities, int pendingPriority)
        implements XocMessage
{
    public static final String TYPE_NAME = "bound_sync";

    @Override
    public String type()
    {
        return TYPE_NAME;
    }

    @Override
    public void write(FriendlyByteBuf buffer)
    {
        int size = positions.size();
        buffer.writeVarInt(size);

        for (int i = 0; i < size; i++)
        {
            buffer.writeBlockPos(positions.get(i));
            buffer.writeVarInt(priorities.get(i));
        }

        buffer.writeVarInt(pendingPriority);
    }

    public static BoundSyncPayload read(FriendlyByteBuf buffer)
    {
        int size = buffer.readVarInt();
        List<BlockPos> positions = new ArrayList<>(size);
        List<Integer> priorities = new ArrayList<>(size);

        for (int i = 0; i < size; i++)
        {
            positions.add(buffer.readBlockPos());
            priorities.add(buffer.readVarInt());
        }

        return new BoundSyncPayload(positions, priorities, buffer.readVarInt());
    }

    @Override
    public void handle(boolean clientSide, ServerPlayer player)
    {
        ClientChainState.setBound(positions, priorities, pendingPriority);
    }
}
