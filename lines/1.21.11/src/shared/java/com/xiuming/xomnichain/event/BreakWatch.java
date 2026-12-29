package com.xiuming.xomnichain.event;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public final class BreakWatch
{
    private static final ThreadLocal<Record> LAST = new ThreadLocal<>();

    public record Record(BlockPos pos, BlockState state, boolean canceled)
    {
    }

    private BreakWatch()
    {
    }

    public static void observe(BlockPos pos, BlockState state, boolean canceled)
    {
        LAST.set(new Record(pos.immutable(), state, canceled));
    }

    public static Record poll()
    {
        Record record = LAST.get();
        LAST.remove();

        return record;
    }
}
