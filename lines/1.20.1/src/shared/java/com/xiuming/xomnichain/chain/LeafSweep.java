package com.xiuming.xomnichain.chain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.xiuming.xomnichain.config.ServerConfigStore;
import com.xiuming.xomnichain.config.XocConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class LeafSweep
{

    private static final int SETTLE_TICKS = 12;

    private static final int PAD = 8;

    private static final int MAX_SCAN = 262144;

    private static final int MAX_LEAVES = 512;

    private static final int MAX_PER_TICK = 64;
    private static final long BUDGET_NANOS = 4_000_000L;

    private static final class Task
    {
        private final ServerLevel level;
        private final ResourceKey<Level> dimension;
        private final LeafDrops.Bounds bounds;
        private final long start;
        private List<BlockPos> leaves;
        private int index;

        private Task(ServerLevel level, LeafDrops.Bounds bounds, long start)
        {
            this.level = level;
            this.dimension = level.dimension();
            this.bounds = bounds;
            this.start = start;
        }
    }

    private static final Map<UUID, Task> TASKS = new HashMap<>();

    private LeafSweep()
    {
    }

    public static void schedule(ServerPlayer player, ServerLevel level, LeafDrops.Bounds bounds)
    {
        TASKS.put(player.getUUID(), new Task(level, bounds, now(level) + SETTLE_TICKS));
    }

    public static void tick(MinecraftServer server)
    {
        if (TASKS.isEmpty())
        {
            return;
        }

        Iterator<Map.Entry<UUID, Task>> iterator = TASKS.entrySet().iterator();

        while (iterator.hasNext())
        {
            Map.Entry<UUID, Task> entry = iterator.next();
            Task task = entry.getValue();
            ServerPlayer player = server == null ? null : server.getPlayerList().getPlayer(entry.getKey());

            if (player == null || !player.serverLevel().dimension().equals(task.dimension)
                    || !ServerConfigStore.get(player).leafInstantSweep)
            {
                iterator.remove();

                continue;
            }

            if (now(task.level) < task.start)
            {
                continue;
            }

            if (task.leaves == null)
            {
                task.leaves = plan(task);
            }

            if (task.index >= task.leaves.size())
            {
                iterator.remove();

                continue;
            }

            XocConfig cfg = ServerConfigStore.get(player);
            List<ItemStack> drops = new ArrayList<>();
            Map<BlockState, Boolean> toolCache = new IdentityHashMap<>();
            long deadline = System.nanoTime() + BUDGET_NANOS;
            int broken = 0;

            ChainEngine.markBreaking(player);

            try
            {
                while (broken < MAX_PER_TICK && task.index < task.leaves.size())
                {
                    BlockPos pos = task.leaves.get(task.index++);

                    if ((task.index & 7) == 7 && System.nanoTime() > deadline)
                    {
                        break;
                    }

                    BlockState state = task.level.getBlockState(pos);

                    if (!sweepable(state))
                    {
                        continue;
                    }

                    if (BlockOps.breakBlock(player, pos, state, cfg, toolCache, false, drops, pos).broke())
                    {
                        broken++;
                    }
                }
            }
            finally
            {
                ChainEngine.unmarkBreaking(player);
            }

            if (!drops.isEmpty())
            {
                try
                {
                    DropRouter.route(player, drops, cfg.routeToContainers);
                }
                catch (RuntimeException | LinkageError e)
                {
                    for (ItemStack stack : drops)
                    {
                        DropRouter.dropAtFeet(player, stack);
                    }
                }
            }

            if (task.index >= task.leaves.size())
            {
                iterator.remove();
            }
        }
    }

    public static void drop(UUID owner)
    {
        TASKS.remove(owner);
    }

    private static List<BlockPos> plan(Task task)
    {
        List<BlockPos> out = new ArrayList<>();
        LeafDrops.Bounds box = task.bounds.expand(PAD);
        int scanned = 0;

        for (int y = box.minY(); y <= box.maxY(); y++)
        {
            for (int x = box.minX(); x <= box.maxX(); x++)
            {
                for (int z = box.minZ(); z <= box.maxZ(); z++)
                {
                    if (++scanned > MAX_SCAN || out.size() >= MAX_LEAVES)
                    {
                        return out;
                    }

                    BlockPos pos = new BlockPos(x, y, z);

                    if (sweepable(task.level.getBlockState(pos)))
                    {
                        out.add(pos);
                    }
                }
            }
        }

        return out;
    }

    private static boolean sweepable(BlockState state)
    {
        if (state.isAir() || !state.hasProperty(BlockStateProperties.PERSISTENT)
                || !state.hasProperty(BlockStateProperties.DISTANCE))
        {
            return false;
        }

        if (state.getValue(BlockStateProperties.PERSISTENT)
                || state.getValue(BlockStateProperties.DISTANCE) != 7)
        {
            return false;
        }

        return state.is(BlockTags.LEAVES) || state.getBlock() instanceof LeavesBlock;
    }

    private static long now(ServerLevel level)
    {
        return level.getGameTime();
    }
}
