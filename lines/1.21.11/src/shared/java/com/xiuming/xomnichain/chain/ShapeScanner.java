package com.xiuming.xomnichain.chain;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public final class ShapeScanner
{
    private ShapeScanner()
    {
    }

    public static List<BlockPos> collect(Level level, BlockPos origin, Direction direction,
                                         ShapeSpec spec, boolean stopAtGap,
                                         Predicate<BlockState> accept)
    {
        List<BlockPos> out = new ArrayList<>(Math.min(spec.volume(), 4096));
        Direction[] cross = crossSection(direction);

        int firstA = -((spec.width() - 1) / 2);
        int firstB = -((spec.height() - 1) / 2);

        for (int step = 0; step < spec.layers(); step++)
        {
            BlockPos plane = origin.relative(direction, step);
            boolean solid = false;

            for (int a = firstA; a < firstA + spec.width(); a++)
            {
                for (int b = firstB; b < firstB + spec.height(); b++)
                {

                    if (step == 0 && a == 0 && b == 0)
                    {
                        continue;
                    }

                    BlockPos pos = plane.relative(cross[0], a).relative(cross[1], b);

                    if (!level.isLoaded(pos))
                    {
                        continue;
                    }

                    BlockState state = level.getBlockState(pos);

                    if (TargetCollector.openSpace(state))
                    {
                        continue;
                    }

                    solid = true;

                    if (accept.test(state))
                    {
                        out.add(pos);
                    }
                }
            }

            if (!solid && stopAtGap)
            {
                break;
            }
        }

        return out;
    }

    private static Direction[] crossSection(Direction direction)
    {
        if (direction.getAxis() == Direction.Axis.Y)
        {
            return new Direction[]{Direction.EAST, Direction.SOUTH};
        }

        return new Direction[]{direction.getClockWise(), Direction.UP};
    }
}
