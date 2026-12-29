package com.xiuming.xomnichain.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

public final class ClientChainState
{
    private static final float[] NO_EDGES = new float[0];

    private static final int FLOATS_PER_EDGE = 6;

    private static final int SERVER_PREVIEW_LIFETIME = 20;

    private static final int FLOATS_PER_BLOCK = 12 * FLOATS_PER_EDGE;

    private static final float INFLATE = 0.005F;

    private static final int SKIP = Integer.MIN_VALUE;

    private static int total;
    private static int done;
    private static int scanDone;
    private static int scanTotal;

    private static boolean capped;

    private static boolean running;

    private static long scanChangedAt = System.currentTimeMillis();
    private static List<BlockPos> preview = List.of();
    private static float[] previewEdges = NO_EDGES;
    private static long previewExpiry;

    private static int previewTotal;

    private static boolean previewFromServer;
    private static List<BlockPos> bound = List.of();

    private static List<Integer> boundPriorities = List.of();

    private static int bindPriority;

    private ClientChainState()
    {
    }

    public static void update(int total, int done, boolean finished, int scanDone, int scanTotal,
                              boolean capped)
    {

        if (scanDone != ClientChainState.scanDone)
        {
            ClientChainState.scanChangedAt = System.currentTimeMillis();
        }
        else if (!ClientChainState.running)
        {

            ClientChainState.scanChangedAt = System.currentTimeMillis();
        }

        ClientChainState.total = total;
        ClientChainState.done = done;
        ClientChainState.scanDone = scanDone;
        ClientChainState.scanTotal = scanTotal;
        ClientChainState.capped = capped;
        ClientChainState.running = !finished;
    }

    public static long scanStalledMs()
    {
        if (!running || scanTotal <= 0 || scanDone >= scanTotal)
        {
            return 0L;
        }

        return System.currentTimeMillis() - scanChangedAt;
    }

    public static int scanRemaining()
    {
        return Math.max(0, scanTotal - scanDone);
    }

    public static int total()
    {
        return total;
    }

    public static int done()
    {
        return done;
    }

    public static boolean isRunning()
    {
        return running;
    }

    public static int scanDone()
    {
        return scanDone;
    }

    public static int scanTotal()
    {
        return scanTotal;
    }

    public static boolean capped()
    {
        return capped;
    }

    public static void setPreview(List<BlockPos> positions, long expiresAt)
    {
        apply(positions, positions.size(), expiresAt, false);
    }

    public static void setPreview(List<BlockPos> outline, int total, long expiresAt)
    {
        apply(outline, Math.max(total, outline.size()), expiresAt, false);
    }

    public static void setServerPreview(BlockPos origin, List<BlockPos> positions, int total)
    {
        Minecraft minecraft = Minecraft.getInstance();
        long now = minecraft.level == null ? 0L : minecraft.level.getGameTime();
        List<BlockPos> list = new ArrayList<>(positions.size() + 1);

        list.add(origin);

        for (BlockPos pos : positions)
        {
            if (!pos.equals(origin))
            {
                list.add(pos);
            }
        }

        apply(list, Math.max(total, list.size()), now + SERVER_PREVIEW_LIFETIME, true);
    }

    public static void setPreviewTotal(int total, long expiresAt)
    {
        previewTotal = Math.max(0, total);
        previewExpiry = expiresAt;
    }

    public static int previewTotal()
    {
        return previewTotal;
    }

    public static boolean previewFromServer()
    {
        return previewFromServer;
    }

    private static void apply(List<BlockPos> positions, int total, long expiresAt, boolean fromServer)
    {

        preview = List.copyOf(positions);
        previewTotal = total;
        previewFromServer = fromServer;
        previewExpiry = expiresAt;

        if (preview.isEmpty())
        {
            previewEdges = NO_EDGES;
            return;
        }

        int limit = ClientConfig.get().previewLimit;

        previewEdges = limit > 0 && preview.size() > limit
                ? buildEdges(preview.subList(0, limit))
                : buildEdges(preview);
    }

    public static List<BlockPos> preview()
    {
        return preview;
    }

    public static void extendPreview(long expiresAt)
    {
        if (preview.isEmpty())
        {
            return;
        }

        previewExpiry = expiresAt;
    }

    public static float[] previewEdges()
    {
        return previewEdges;
    }

    public static boolean previewValid(long now)
    {
        return now < previewExpiry;
    }

    public static void setBound(List<BlockPos> positions, List<Integer> priorities, int pendingPriority)
    {
        bound = List.copyOf(positions);
        boundPriorities = List.copyOf(priorities);
        bindPriority = pendingPriority;
    }

    public static int bindPriority()
    {
        return bindPriority;
    }

    public static int boundPriorityAt(BlockPos pos)
    {
        int index = bound.indexOf(pos);

        if (index < 0 || index >= boundPriorities.size())
        {
            return Integer.MIN_VALUE;
        }

        return boundPriorities.get(index);
    }

    public static List<BlockPos> bound()
    {
        return bound;
    }

    private static float[] buildEdges(List<BlockPos> positions)
    {
        LongOpenHashSet set = new LongOpenHashSet(positions.size() * 2);

        for (BlockPos pos : positions)
        {
            set.add(pos.asLong());
        }

        float[] buffer = new float[positions.size() * FLOATS_PER_BLOCK];
        int length = 0;

        for (BlockPos pos : positions)
        {
            int x = pos.getX();
            int y = pos.getY();
            int z = pos.getZ();

            for (int dy = 0; dy <= 1; dy++)
            {
                for (int dz = 0; dz <= 1; dz++)
                {
                    int off = offsetsAlongX(set, x, y + dy, z + dz);

                    if (off == SKIP)
                    {
                        continue;
                    }

                    float sy = shiftA(off);
                    float sz = shiftB(off);

                    length = put(buffer, length,
                            x - INFLATE, y + dy + sy, z + dz + sz,
                            x + 1 + INFLATE, y + dy + sy, z + dz + sz);
                }
            }

            for (int dx = 0; dx <= 1; dx++)
            {
                for (int dz = 0; dz <= 1; dz++)
                {
                    int off = offsetsAlongY(set, x + dx, y, z + dz);

                    if (off == SKIP)
                    {
                        continue;
                    }

                    float sx = shiftA(off);
                    float sz = shiftB(off);

                    length = put(buffer, length,
                            x + dx + sx, y - INFLATE, z + dz + sz,
                            x + dx + sx, y + 1 + INFLATE, z + dz + sz);
                }
            }

            for (int dx = 0; dx <= 1; dx++)
            {
                for (int dy = 0; dy <= 1; dy++)
                {
                    int off = offsetsAlongZ(set, x + dx, y + dy, z);

                    if (off == SKIP)
                    {
                        continue;
                    }

                    float sx = shiftA(off);
                    float sy = shiftB(off);

                    length = put(buffer, length,
                            x + dx + sx, y + dy + sy, z - INFLATE,
                            x + dx + sx, y + dy + sy, z + 1 + INFLATE);
                }
            }
        }

        return Arrays.copyOf(buffer, length);
    }

    private static int offsetsAlongX(LongOpenHashSet set, int x, int y, int z)
    {
        int hits = 0;
        int oa = 0;
        int ob = 0;

        for (int dy = -1; dy <= 0; dy++)
        {
            for (int dz = -1; dz <= 0; dz++)
            {
                if (set.contains(BlockPos.asLong(x, y + dy, z + dz)))
                {
                    if (++hits > 1)
                    {
                        return SKIP;
                    }

                    oa = dy;
                    ob = dz;
                }
            }
        }

        return hits == 0 ? SKIP : encode(oa, ob);
    }

    private static int offsetsAlongY(LongOpenHashSet set, int x, int y, int z)
    {
        int hits = 0;
        int oa = 0;
        int ob = 0;

        for (int dx = -1; dx <= 0; dx++)
        {
            for (int dz = -1; dz <= 0; dz++)
            {
                if (set.contains(BlockPos.asLong(x + dx, y, z + dz)))
                {
                    if (++hits > 1)
                    {
                        return SKIP;
                    }

                    oa = dx;
                    ob = dz;
                }
            }
        }

        return hits == 0 ? SKIP : encode(oa, ob);
    }

    private static int offsetsAlongZ(LongOpenHashSet set, int x, int y, int z)
    {
        int hits = 0;
        int oa = 0;
        int ob = 0;

        for (int dx = -1; dx <= 0; dx++)
        {
            for (int dy = -1; dy <= 0; dy++)
            {
                if (set.contains(BlockPos.asLong(x + dx, y + dy, z)))
                {
                    if (++hits > 1)
                    {
                        return SKIP;
                    }

                    oa = dx;
                    ob = dy;
                }
            }
        }

        return hits == 0 ? SKIP : encode(oa, ob);
    }

    private static int encode(int oa, int ob)
    {
        return (oa + 1) | ((ob + 1) << 4);
    }

    private static float shiftA(int packed)
    {
        return (packed & 0xF) == 0 ? INFLATE : -INFLATE;
    }

    private static float shiftB(int packed)
    {
        return ((packed >> 4) & 0xF) == 0 ? INFLATE : -INFLATE;
    }

    private static int put(float[] buffer, int index, double x1, double y1, double z1,
                           double x2, double y2, double z2)
    {
        buffer[index] = (float) x1;
        buffer[index + 1] = (float) y1;
        buffer[index + 2] = (float) z1;
        buffer[index + 3] = (float) x2;
        buffer[index + 4] = (float) y2;
        buffer[index + 5] = (float) z2;

        return index + FLOATS_PER_EDGE;
    }
}
