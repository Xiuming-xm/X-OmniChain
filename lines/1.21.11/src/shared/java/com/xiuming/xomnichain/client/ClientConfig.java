package com.xiuming.xomnichain.client;

import com.xiuming.xomnichain.chain.ChainMode;
import com.xiuming.xomnichain.chain.ShapeKind;
import com.xiuming.xomnichain.client.config.XocConfigManager;
import com.xiuming.xomnichain.config.ConfigIO;
import com.xiuming.xomnichain.config.XocConfig;
import com.xiuming.xomnichain.net.ConfigUpdatePayload;
import net.minecraft.client.Minecraft;
import com.xiuming.xomnichain.net.XocNet;

public final class ClientConfig
{
    private static XocConfig config = XocConfig.defaults();

    private static final int[] BLAST_RADII = { 0, 1, 2, 3, 4, 6, 8, 12, 16 };

    private ClientConfig()
    {
    }

    public static XocConfig get()
    {
        return config;
    }

    public static void replace(XocConfig value)
    {
        config = value;
        push();
    }

    public static void setMode(ChainMode mode)
    {
        config.mode = mode;
        push();
    }

    public static void setShapeKind(ShapeKind kind)
    {
        XocConfigManager.setEnumName("shape_kind", kind.id());
        XocConfigManager.applyAndPush();
    }

    public static int adjustNormalLimit(boolean increase)
    {
        int step = config.normalStep == 4 || config.normalStep == 8 ? config.normalStep : 2;
        int current = Math.max(1, config.normalMaxBlocks);
        int next = increase
                ? (int) Math.min(500000L, (long) current * step)
                : Math.max(1, (current + step - 1) / step);
        XocConfigManager.setInt("normal_max_blocks", next);
        XocConfigManager.applyAndPush();

        return next;
    }

    public static int[] blastRadii()
    {
        return BLAST_RADII.clone();
    }

    public static int cycleBlastRadius(boolean forward)
    {
        int index = -1;

        for (int i = 0; i < BLAST_RADII.length; i++)
        {
            if (BLAST_RADII[i] == config.blastChunkRadius)
            {
                index = i;
                break;
            }
        }

        if (index < 0)
        {

            int best = 0;

            for (int i = 1; i < BLAST_RADII.length; i++)
            {
                if (Math.abs(BLAST_RADII[i] - config.blastChunkRadius)
                        < Math.abs(BLAST_RADII[best] - config.blastChunkRadius))
                {
                    best = i;
                }
            }

            index = best;
        }

        index = Math.floorMod(index + (forward ? 1 : -1), BLAST_RADII.length);

        int radius = BLAST_RADII[index];
        XocConfigManager.setInt("blast_chunk_radius", radius);
        XocConfigManager.applyAndPush();

        return radius;
    }

    private static int PUSH_SEQ;

    public static void push()
    {

        if (Minecraft.getInstance().getConnection() == null)
        {
            return;
        }

        XocNet.sendToServer(new ConfigUpdatePayload(ConfigIO.toJson(config),
                XocConfigManager.dumpOptionsJson(), ++PUSH_SEQ));
    }
}
