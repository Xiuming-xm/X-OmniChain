package com.xiuming.xomnichain.chain;

public final class FastBreak
{

    public static final int FLAGS = 2 | 16;

    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    private static final ThreadLocal<net.minecraft.core.BlockPos> TARGET = new ThreadLocal<>();

    private FastBreak()
    {
    }

    public static void begin(net.minecraft.core.BlockPos pos)
    {
        DEPTH.get()[0]++;
        TARGET.set(pos);
    }

    public static void end()
    {
        int[] depth = DEPTH.get();

        depth[0] = Math.max(0, depth[0] - 1);

        if (depth[0] == 0)
        {
            TARGET.remove();
        }
    }

    public static boolean isActive()
    {
        return DEPTH.get()[0] > 0;
    }

    public static boolean matches(net.minecraft.core.BlockPos pos)
    {
        return pos != null && DEPTH.get()[0] > 0 && pos.equals(TARGET.get());
    }
}
