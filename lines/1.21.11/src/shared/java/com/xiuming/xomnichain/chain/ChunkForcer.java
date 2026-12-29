package com.xiuming.xomnichain.chain;

import com.xiuming.xomnichain.platform.XocPlatform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

public final class ChunkForcer
{

    private static final int CONTAINER_DISTANCE = 1;

    private static final int SCAN_DISTANCE = 0;

    private static final boolean FORCE_TICKS = true;

    private static final boolean SCAN_FORCE_TICKS = false;

    private static final Map<UUID, Map<ResourceKey<Level>, LongOpenHashSet>> HELD = new HashMap<>();

    private static final Map<UUID, Map<ResourceKey<Level>, LongOpenHashSet>> CONTAINERS = new HashMap<>();

    private ChunkForcer()
    {
    }

    public static void holdContainer(ServerLevel level, BlockPos pos, UUID owner)
    {
        ChunkPos chunk = new ChunkPos(pos);
        LongOpenHashSet held = CONTAINERS.computeIfAbsent(owner, key -> new HashMap<>())
                .computeIfAbsent(level.dimension(), key -> new LongOpenHashSet());
        long packed = chunk.toLong();

        if (held.add(packed) || !level.isLoaded(pos))
        {
            XocPlatform.addTicket(level, FORCE_TICKS, chunk, CONTAINER_DISTANCE);
        }
    }

    public static void releaseContainer(ServerLevel level, BlockPos pos, UUID owner)
    {
        Map<ResourceKey<Level>, LongOpenHashSet> byLevel = CONTAINERS.get(owner);

        if (byLevel == null)
        {
            return;
        }

        LongOpenHashSet held = byLevel.get(level.dimension());

        if (held == null)
        {
            return;
        }

        ChunkPos chunk = new ChunkPos(pos);

        if (held.remove(chunk.toLong()))
        {
            XocPlatform.removeTicket(level, FORCE_TICKS, chunk, CONTAINER_DISTANCE);
        }
    }

    public static void releaseContainers(MinecraftServer server, UUID owner)
    {
        releaseBuckets(server, owner, CONTAINERS.remove(owner), CONTAINER_DISTANCE, FORCE_TICKS);
    }

    public static int ensure(ServerLevel level, ChunkPos center, int radius, UUID owner)
    {
        LongOpenHashSet held = HELD.computeIfAbsent(owner, key -> new HashMap<>())
                .computeIfAbsent(level.dimension(), key -> new LongOpenHashSet());
        int missing = 0;

        for (int dx = -radius; dx <= radius; dx++)
        {
            for (int dz = -radius; dz <= radius; dz++)
            {
                ChunkPos pos = new ChunkPos(center.x + dx, center.z + dz);

                if (level.getChunkSource().getChunkNow(pos.x, pos.z) != null)
                {
                    continue;
                }

                if (held.add(pos.toLong()))
                {
                    XocPlatform.addTicket(level, SCAN_FORCE_TICKS, pos, SCAN_DISTANCE);
                }

                missing++;
            }
        }

        return missing;
    }

    public static boolean ensureOne(ServerLevel level, ChunkPos chunk, UUID owner)
    {
        LongOpenHashSet held = HELD.computeIfAbsent(owner, key -> new HashMap<>())
                .computeIfAbsent(level.dimension(), key -> new LongOpenHashSet());

        if (held.add(chunk.toLong()))
        {
            XocPlatform.addTicket(level, SCAN_FORCE_TICKS, chunk, SCAN_DISTANCE);
        }

        return level.getChunkSource().getChunkNow(chunk.x, chunk.z) != null;
    }

    public static void releaseScanChunk(ServerLevel level, ChunkPos chunk, UUID owner)
    {
        Map<ResourceKey<Level>, LongOpenHashSet> byLevel = HELD.get(owner);

        if (byLevel == null)
        {
            return;
        }

        LongOpenHashSet held = byLevel.get(level.dimension());

        if (held != null && held.remove(chunk.toLong()))
        {
            XocPlatform.removeTicket(level, SCAN_FORCE_TICKS, chunk, SCAN_DISTANCE);
        }
    }

    public static void release(MinecraftServer server, UUID owner)
    {
        releaseBuckets(server, owner, HELD.remove(owner), SCAN_DISTANCE, SCAN_FORCE_TICKS);
    }

    private static void releaseBuckets(MinecraftServer server, UUID owner,
                                       Map<ResourceKey<Level>, LongOpenHashSet> held,
                                       int distance, boolean forceTicks)
    {
        if (held == null || held.isEmpty())
        {
            return;
        }

        for (Map.Entry<ResourceKey<Level>, LongOpenHashSet> entry : held.entrySet())
        {
            ServerLevel level = server == null ? null : server.getLevel(entry.getKey());

            if (level == null || entry.getValue().isEmpty())
            {
                continue;
            }

            List<Long> chunks = new ArrayList<>(entry.getValue().size());

            for (long packed : entry.getValue())
            {
                chunks.add(packed);
            }

            for (long packed : chunks)
            {
                XocPlatform.removeTicket(level, forceTicks,
                        new ChunkPos(ChunkPos.getX(packed), ChunkPos.getZ(packed)), distance);
            }
        }
    }
}
