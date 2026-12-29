package com.xiuming.xomnichain.net;

import java.util.ArrayList;
import java.util.List;

import com.xiuming.xomnichain.chain.ChainMode;
import com.xiuming.xomnichain.chain.ShapeScanner;
import com.xiuming.xomnichain.chain.ShapeSpec;
import com.xiuming.xomnichain.chain.TargetCollector;
import com.xiuming.xomnichain.config.ServerConfigStore;
import com.xiuming.xomnichain.config.XocConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public record ShapePreviewQueryPayload(BlockPos pos, Direction face) implements XocMessage
{

    public static final int MAX_POSITIONS = 4096;

    public static final String TYPE_NAME = "shape_preview_query";

    @Override
    public String type()
    {
        return TYPE_NAME;
    }

    @Override
    public void write(FriendlyByteBuf buffer)
    {
        buffer.writeLong(pos.asLong());
        buffer.writeByte(face.get3DDataValue());
    }

    public static ShapePreviewQueryPayload read(FriendlyByteBuf buffer)
    {
        return new ShapePreviewQueryPayload(BlockPos.of(buffer.readLong()),
                Direction.from3DDataValue(buffer.readByte() & 0xFF));
    }

    @Override
    public void handle(boolean clientSide, ServerPlayer player)
    {
        if (player == null)
        {
            return;
        }

        XocConfig cfg = ServerConfigStore.get(player);

        if (cfg.mode != ChainMode.SHAPE)
        {
            return;
        }

        ServerLevel level = player.serverLevel();

        if (!level.isLoaded(pos) || level.getBlockState(pos).isAir())
        {
            return;
        }

        ShapeSpec spec = ShapeSpec.of(cfg);

        List<BlockPos> targets = ShapeScanner.collect(level, pos, face.getOpposite(), spec,
                cfg.shapeStopAtGap, state -> TargetCollector.shapeTarget(player, state, cfg));

        int total = targets.size() + 1;
        List<BlockPos> sent = targets.size() > MAX_POSITIONS
                ? new ArrayList<>(targets.subList(0, MAX_POSITIONS))
                : targets;

        XocNet.sendToPlayer(player, new ShapePreviewResultPayload(pos, total, sent));
    }
}
