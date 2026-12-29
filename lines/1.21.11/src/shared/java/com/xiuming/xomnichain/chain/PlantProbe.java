package com.xiuming.xomnichain.chain;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

public final class PlantProbe
{
    private PlantProbe()
    {
    }

    public static boolean isPassable(BlockState state)
    {
        return state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }

    public static boolean isFullBlock(BlockState state)
    {
        return state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    public static boolean hasAge(BlockState state)
    {
        for (Property<?> property : state.getProperties())
        {
            if (property.getName().equals("age"))
            {
                return true;
            }
        }

        return false;
    }

    public static boolean isPlant(BlockState state)
    {
        return hasAge(state) && !isFullBlock(state);
    }

    public static boolean isReady(BlockState state)
    {
        boolean ready = true;

        for (Property<?> property : state.getProperties())
        {
            String name = property.getName();

            if (name.equals("lit"))
            {
                ready &= Boolean.TRUE.equals(valueOf(state, property));
            }
            else if (name.equals("age") && property instanceof IntegerProperty age)
            {
                int max = age.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElse(0);

                if (max > 1)
                {
                    ready &= ((Integer) valueOf(state, property)) > 1;
                }
            }
        }

        return ready;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object valueOf(BlockState state, Property<?> property)
    {
        return state.getValue((Property) property);
    }
}
