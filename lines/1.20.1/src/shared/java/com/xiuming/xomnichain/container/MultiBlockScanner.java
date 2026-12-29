package com.xiuming.xomnichain.container;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class MultiBlockScanner
{

    public static final int MAX_SIDE = 32;

    private MultiBlockScanner()
    {
    }

    public static List<BlockPos> scan(Level level, BlockPos origin, int limit)
    {
        BlockState originState = level.getBlockState(origin);

        if (originState.isAir())
        {
            return List.of(origin);
        }

        BlockEntity originEntity = level.getBlockEntity(origin);
        Class<?> entityClass = originEntity == null ? null : originEntity.getClass();

        List<BlockPos> out = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();

        BlockPos start = origin.immutable();
        seen.add(start);
        queue.add(start);

        int cap = Math.max(1, limit);

        while (!queue.isEmpty() && out.size() < cap)
        {
            BlockPos pos = queue.poll();

            if (!level.isLoaded(pos))
            {
                continue;
            }

            out.add(pos);

            for (Direction side : Direction.values())
            {
                BlockPos next = pos.relative(side);

                if (!seen.add(next))
                {
                    continue;
                }

                if (Math.abs(next.getX() - start.getX()) > MAX_SIDE
                        || Math.abs(next.getY() - start.getY()) > MAX_SIDE
                        || Math.abs(next.getZ() - start.getZ()) > MAX_SIDE)
                {
                    continue;
                }

                if (!level.isLoaded(next))
                {
                    continue;
                }

                BlockState nextState = level.getBlockState(next);

                if (nextState.getBlock() != originState.getBlock())
                {
                    continue;
                }

                BlockEntity nextEntity = level.getBlockEntity(next);

                if (entityClass != null && (nextEntity == null || nextEntity.getClass() != entityClass))
                {
                    continue;
                }

                if (!sameStructure(level, originEntity, nextEntity, nextState, next))
                {
                    continue;
                }

                queue.add(next.immutable());
            }
        }

        return out;
    }

    private static boolean sameStructure(Level level, BlockEntity originEntity, BlockEntity nextEntity,
                                         BlockState nextState, BlockPos next)
    {

        if (hasPartProperty(nextState))
        {
            return true;
        }

        if (originEntity == null || nextEntity == null)
        {
            return false;
        }

        Object originController = controller(originEntity);
        Object nextController = controller(nextEntity);

        if (originController != null && originController == nextController)
        {
            return true;
        }

        Object originHandler = BoundContainers.handler(level, originEntity.getBlockPos());
        Object nextHandler = BoundContainers.handler(level, next);

        if (originHandler != null && originHandler == nextHandler)
        {
            return true;
        }

        if (originEntity.getBlockState().getBlock() instanceof net.minecraft.world.level.block.ChestBlock
                && nextState.getBlock() instanceof net.minecraft.world.level.block.ChestBlock)
        {
            return net.minecraft.world.level.block.ChestBlock.getConnectedDirection(
                    originEntity.getBlockState()).getOpposite() == directionOf(originEntity.getBlockPos(), next)
                    || net.minecraft.world.level.block.ChestBlock.getConnectedDirection(nextState)
                            .getOpposite() == directionOf(next, originEntity.getBlockPos());
        }

        return false;
    }

    private static Direction directionOf(BlockPos from, BlockPos to)
    {
        for (Direction side : Direction.values())
        {
            if (from.relative(side).equals(to))
            {
                return side;
            }
        }

        return Direction.UP;
    }

    private static boolean hasPartProperty(BlockState state)
    {
        for (net.minecraft.world.level.block.state.properties.Property<?> property
                : state.getProperties())
        {
            String name = property.getName().toLowerCase(java.util.Locale.ROOT);

            if (name.equals("part") || name.equals("parts") || name.equals("type")
                    || name.equals("segment") || name.equals("piece") || name.equals("master")
                    || name.equals("formed") || name.equals("connection"))
            {
                return true;
            }
        }

        return false;
    }

    private static Object controller(BlockEntity entity)
    {
        if (entity instanceof net.minecraft.world.Container)
        {
            return null;
        }

        Class<?> type = entity.getClass();

        for (String name : CONTROLLER_METHODS)
        {
            try
            {
                java.lang.reflect.Method method = type.getMethod(name);
                Object value = method.invoke(entity);

                if (value != null)
                {
                    return value;
                }
            }
            catch (ReflectiveOperationException | RuntimeException ignored)
            {

            }
        }

        return null;
    }

    private static final String[] CONTROLLER_METHODS = {
            "getControllerBE", "getController", "getMasterBlockEntity", "getMaster",
            "getMainBlockEntity", "getMasterBE", "getControllerBlockEntity"
    };
}
