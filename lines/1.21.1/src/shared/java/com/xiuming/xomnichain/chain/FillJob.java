package com.xiuming.xomnichain.chain;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.xiuming.xomnichain.config.ServerConfigStore;
import com.xiuming.xomnichain.config.XocConfig;
import com.xiuming.xomnichain.container.BoundFluid;
import com.xiuming.xomnichain.net.ChainStatusPayload;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import com.xiuming.xomnichain.platform.FluidStack;
import com.xiuming.xomnichain.net.XocNet;

public final class FillJob
{
    private static final int[][] NEIGHBOURS = {
            {0, 1, 0}, {0, -1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}
    };

    private static final int MAX_SCAN = 262144;

    private static final long BUDGET_NANOS = 4_000_000L;

    private static final int LOAD_RETRY_TICKS = 200;

    private static final Map<UUID, Task> TASKS = new HashMap<>();

    private FillJob()
    {
    }

    private static final class Task
    {
        final ServerPlayer player;
        final ServerLevel level;
        final Fluid fluid;
        final ArrayDeque<BlockPos> queue;

        final LongOpenHashSet removed = new LongOpenHashSet();

        int total;
        int done;
        int retries;

        boolean prepared;

        Task(ServerPlayer player, ServerLevel level, Fluid fluid, ArrayDeque<BlockPos> queue, int total)
        {
            this.player = player;
            this.level = level;
            this.fluid = fluid;
            this.queue = queue;
            this.total = total;
        }
    }

    public static boolean isRunning(ServerPlayer player)
    {
        return TASKS.containsKey(player.getUUID());
    }

    public static boolean start(ServerPlayer player, BlockPos origin)
    {
        if (TASKS.containsKey(player.getUUID()))
        {
            return false;
        }

        ServerLevel level = player.serverLevel();
        FluidState fluidState = level.getBlockState(origin).getFluidState();

        if (fluidState.isEmpty())
        {
            return false;
        }

        Fluid fluid = FluidOps.source(fluidState.getType());

        Task task = new Task(player, level, fluid, new ArrayDeque<>(), 0);

        task.queue.add(origin);
        task.total = 0;
        TASKS.put(player.getUUID(), task);

        DropRouter.holdContainers(player);

        player.displayClientMessage(Component.translatable("xomnichain.message.fill_wait"), true);
        sendStatus(task);

        return true;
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
            Task task = iterator.next().getValue();
            ServerPlayer player = task.player;

            if (player.hasDisconnected() || player.isDeadOrDying() || player.serverLevel() != task.level)
            {
                iterator.remove();
                end(task, "xomnichain.message.cancelled");
                continue;
            }

            if (!task.prepared)
            {
                if (!BoundFluid.containersLoaded(player))
                {
                    if (++task.retries > LOAD_RETRY_TICKS)
                    {
                        iterator.remove();
                        end(task, "xomnichain.message.container_timeout");
                    }

                    continue;
                }

                int capacity = BoundFluid.capacity(player, task.fluid);

                com.xiuming.xomnichain.XOmniChain.LOGGER.info(
                        "[chain] fill: player={} fluid={} bindings=[{}] capacity={}",
                        player.getScoreboardName(), task.fluid,
                        BoundFluid.describeBindings(player), capacity);

                if (capacity < BoundFluid.BUCKET)
                {
                    iterator.remove();
                    end(task, "xomnichain.message.fill_no_container", fluidName(task.fluid));
                    continue;
                }

                XocConfig cfg = ServerConfigStore.get(player);
                int limit = Math.max(1, Math.min(capacity / BoundFluid.BUCKET, cfg.normalMaxBlocks));
                List<BlockPos> targets = collect(task.level, task.queue.peek(), task.fluid, limit);

                if (targets.isEmpty())
                {
                    iterator.remove();
                    end(task, "xomnichain.message.fill_empty");
                    continue;
                }

                task.queue.clear();
                task.queue.addAll(targets);
                task.total = targets.size();
                task.prepared = true;
                task.retries = 0;

                player.displayClientMessage(Component.translatable("xomnichain.message.fill_start",
                        fluidName(task.fluid), targets.size()), true);
                sendStatus(task);

                continue;
            }

            task.retries = 0;

            XocConfig cfg = ServerConfigStore.get(player);
            int budget = Math.max(1, cfg.blocksPerTick);
            long start = System.nanoTime();
            boolean full = false;

            while (budget-- > 0 && !task.queue.isEmpty() && System.nanoTime() - start < BUDGET_NANOS)
            {
                BlockPos pos = task.queue.peek();
                FluidState fluidState = task.level.getBlockState(pos).getFluidState();

                if (fluidState.isEmpty() || !fluidState.isSource()
                        || !FluidOps.sameFluid(fluidState.getType(), task.fluid))
                {
                    task.queue.poll();
                    task.total--;
                    continue;
                }

                int inserted = BoundFluid.insert(player, new FluidStack(task.fluid, BoundFluid.BUCKET));

                if (inserted < BoundFluid.BUCKET)
                {

                    full = true;
                    break;
                }

                if (!FluidOps.clear(task.level, pos, task.fluid))
                {
                    task.queue.poll();
                    task.total--;
                    continue;
                }

                task.removed.add(pos.asLong());
                task.queue.poll();
                task.done++;
            }

            if (full)
            {
                iterator.remove();
                end(task, "xomnichain.message.fill_full", task.done);
                continue;
            }

            if (task.queue.isEmpty())
            {
                iterator.remove();
                end(task, "xomnichain.message.fill_done", task.done, fluidName(task.fluid));
                continue;
            }

            sendStatus(task);
        }
    }

    public static void cancel(ServerPlayer player)
    {
        Task task = TASKS.remove(player.getUUID());

        if (task != null)
        {
            end(task, "xomnichain.message.cancelled");
        }
    }

    private static void end(Task task, String messageKey, Object... args)
    {

        FluidOps.settle(task.level, task.fluid, task.removed);

        DropRouter.releaseWhenIdle(task.player);
        task.player.displayClientMessage(Component.translatable(messageKey, args), true);

        XocNet.sendToPlayer(task.player,
                new ChainStatusPayload(task.done, task.done, true, task.total, task.total, false));
    }

    private static void sendStatus(Task task)
    {
        XocNet.sendToPlayer(task.player,
                new ChainStatusPayload(task.total, task.done, false, task.total, task.total, false));
    }

    private static List<BlockPos> collect(ServerLevel level, BlockPos origin, Fluid fluid, int limit)
    {
        List<BlockPos> out = new ArrayList<>();
        LongOpenHashSet seen = new LongOpenHashSet();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        int scanned = 0;

        seen.add(origin.asLong());
        queue.add(origin);

        while (!queue.isEmpty() && out.size() < limit && scanned < MAX_SCAN)
        {
            BlockPos pos = queue.poll();
            scanned++;

            FluidState fluidState = level.getBlockState(pos).getFluidState();

            if (!fluidState.isEmpty() && fluidState.isSource()
                    && FluidOps.sameFluid(fluidState.getType(), fluid))
            {
                out.add(pos);
            }
            else
            {
                continue;
            }

            for (int[] offset : NEIGHBOURS)
            {
                BlockPos next = pos.offset(offset[0], offset[1], offset[2]);

                if (!level.isLoaded(next))
                {
                    continue;
                }

                if (seen.add(next.asLong()))
                {
                    queue.add(next);
                }
            }
        }

        return out;
    }

    private static Component fluidName(Fluid fluid)
    {
        return fluid.defaultFluidState().createLegacyBlock().getBlock().getName();
    }
}
