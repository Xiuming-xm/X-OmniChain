package com.xiuming.xomnichain.chain;

import com.xiuming.xomnichain.platform.XocPlatform;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.xiuming.xomnichain.config.ServerConfigStore;
import com.xiuming.xomnichain.config.XocConfig;
import com.xiuming.xomnichain.container.BoundContainers;
import com.xiuming.xomnichain.container.BoundFluid;
import com.xiuming.xomnichain.net.ChainStatusPayload;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import com.xiuming.xomnichain.platform.FluidStack;
import com.xiuming.xomnichain.net.XocNet;

public final class FillFluidJob
{

    private static final int[][] NEIGHBOURS = {
            {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, -1, 0}
    };

    private static final long BUDGET_NANOS = 4_000_000L;

    private static final int LOAD_RETRY_TICKS = 200;

    private static final Map<UUID, Task> TASKS = new HashMap<>();

    private static final Map<UUID, Long> RECENT = new HashMap<>();

    private FillFluidJob()
    {
    }

    private static final class Task
    {
        final ServerPlayer player;
        final ServerLevel level;
        final Fluid fluid;
        final BlockPos origin;
        final ArrayDeque<BlockPos> queue = new ArrayDeque<>();

        int total;
        int done;
        int retries;

        int drawn;

        boolean prepared;

        boolean creative;

        Task(ServerPlayer player, ServerLevel level, Fluid fluid, BlockPos origin)
        {
            this.player = player;
            this.level = level;
            this.fluid = fluid;
            this.origin = origin;
        }
    }

    public static boolean isRunning(ServerPlayer player)
    {
        return TASKS.containsKey(player.getUUID());
    }

    public static boolean startedRecently(ServerPlayer player)
    {
        Long at = RECENT.get(player.getUUID());

        if (at == null)
        {
            return false;
        }

        return player.level().getGameTime() - at <= 2L;
    }

    public static boolean start(ServerPlayer player, BlockPos origin, Fluid fluid)
    {
        if (TASKS.containsKey(player.getUUID()) || FillJob.isRunning(player)
                || ChainEngine.isBusy(player))
        {
            return false;
        }

        ServerLevel level = player.level();

        if (!level.isLoaded(origin))
        {
            return false;
        }

        Fluid source = FluidOps.source(fluid);

        if (source.isSame(net.minecraft.world.level.material.Fluids.EMPTY))
        {
            return false;
        }

        if (Boolean.TRUE.equals(level.environmentAttributes().getDimensionValue(
                net.minecraft.world.attribute.EnvironmentAttributes.WATER_EVAPORATES))
                && source.is(FluidTags.WATER))
        {
            player.displayClientMessage(
                    Component.translatable("xomnichain.message.fill_fluid_ultrawarm"), true);

            return false;
        }

        if (!canFill(level, origin, source))
        {
            return false;
        }

        Task task = new Task(player, level, source, origin);

        TASKS.put(player.getUUID(), task);
        RECENT.put(player.getUUID(), level.getGameTime());

        DropRouter.holdContainers(player);

        player.displayClientMessage(
                Component.translatable("xomnichain.message.fill_fluid_wait"), true);
        sendStatus(task);

        return true;
    }

    public static void tick(MinecraftServer server)
    {

        if (!RECENT.isEmpty())
        {
            long now = server.overworld().getGameTime();
            RECENT.entrySet().removeIf(entry -> now - entry.getValue() > 40L);
        }

        if (TASKS.isEmpty())
        {
            return;
        }

        Iterator<Map.Entry<UUID, Task>> iterator = TASKS.entrySet().iterator();

        while (iterator.hasNext())
        {
            Task task = iterator.next().getValue();
            ServerPlayer player = task.player;

            if (player.hasDisconnected())
            {

                iterator.remove();
                refund(task);
                continue;
            }

            if (player.isDeadOrDying() || player.level() != task.level)
            {
                iterator.remove();
                stop(task, "xomnichain.message.cancelled");
                continue;
            }

            if (!task.prepared)
            {
                boolean creative = player.isCreative();

                if (!creative && !BoundFluid.containersLoaded(player))
                {
                    if (++task.retries > LOAD_RETRY_TICKS)
                    {
                        iterator.remove();
                        stop(task, "xomnichain.message.fill_fluid_container_timeout");
                    }

                    continue;
                }

                if (!creative && BoundFluid.sources(player).isEmpty())
                {
                    iterator.remove();

                    if (!BoundContainers.all(player).isEmpty() || !BoundFluid.networks(player).isEmpty())
                    {
                        stop(task, "xomnichain.message.fill_fluid_wrong_dimension",
                                fluidName(task.fluid));
                    }
                    else
                    {
                        stop(task, "xomnichain.message.fill_fluid_no_container", fluidName(task.fluid));
                    }

                    continue;
                }

                int cellLimit = Math.max(1, ServerConfigStore.get(player).normalMaxBlocks);
                List<BlockPos> cavity = collect(task.level, task.origin, task.fluid, cellLimit + 1);

                if (cavity.size() > cellLimit)
                {
                    iterator.remove();
                    stop(task, "xomnichain.message.fill_fluid_too_big", cellLimit);
                    continue;
                }

                if (cavity.isEmpty())
                {
                    iterator.remove();
                    stop(task, "xomnichain.message.fill_fluid_empty");
                    continue;
                }

                cavity.sort(Comparator.comparingInt(BlockPos::getY));

                if (!creative)
                {
                    int need = cavity.size() * BoundFluid.BUCKET;
                    int have = BoundFluid.stored(player, task.fluid);

                    if (have < need)
                    {
                        iterator.remove();

                        boolean network = !BoundFluid.networks(player).isEmpty();

                        if (network && have <= 0)
                        {

                            if (BoundFluid.networkHoldsKind(player, task.fluid))
                            {
                                stop(task, "xomnichain.message.fill_fluid_network_locked",
                                        fluidName(task.fluid));
                            }
                            else
                            {
                                stop(task, "xomnichain.message.fill_fluid_network_empty",
                                        fluidName(task.fluid));
                            }
                        }
                        else
                        {
                            stop(task, "xomnichain.message.fill_fluid_not_enough",
                                    fluidName(task.fluid), need, have);
                        }

                        continue;
                    }

                    int drawn = BoundFluid.extract(player, new FluidStack(task.fluid, need));

                    if (drawn < need)
                    {

                        iterator.remove();
                        stop(task, "xomnichain.message.fill_fluid_not_enough",
                                fluidName(task.fluid), need, drawn);
                        continue;
                    }

                    task.drawn = drawn;
                }
                else
                {

                    task.drawn = 0;
                }

                task.creative = creative;
                task.queue.clear();
                task.queue.addAll(cavity);
                task.total = cavity.size();
                task.prepared = true;
                task.retries = 0;

                player.displayClientMessage(Component.translatable("xomnichain.message.fill_fluid_start",
                        fluidName(task.fluid), cavity.size()), true);
                sendStatus(task);

                continue;
            }

            task.retries = 0;

            XocConfig cfg = ServerConfigStore.get(player);
            int budget = Math.max(1, cfg.blocksPerTick);
            long start = System.nanoTime();
            BlockState filled = task.fluid.defaultFluidState().createLegacyBlock();

            while (budget-- > 0 && !task.queue.isEmpty() && System.nanoTime() - start < BUDGET_NANOS)
            {
                BlockPos pos = task.queue.poll();
                BlockState state = task.level.getBlockState(pos);
                FluidState fluidState = state.getFluidState();

                if (!fluidState.isEmpty() && FluidOps.sameFluid(fluidState.getType(), task.fluid))
                {

                    task.done++;
                    continue;
                }

                if (!isOpen(state, task.fluid))
                {

                    task.done++;
                    continue;
                }

                task.level.setBlock(pos, filled, Block.UPDATE_CLIENTS);
                task.done++;

                if (!task.creative && task.drawn > 0)
                {
                    task.drawn -= BoundFluid.BUCKET;
                }
            }

            if (task.queue.isEmpty())
            {
                iterator.remove();
                end(task);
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
            stop(task, "xomnichain.message.cancelled");
        }
    }

    private static boolean isOpen(BlockState state, Fluid fluid)
    {
        if (!state.getFluidState().isEmpty())
        {
            return false;
        }

        return state.canBeReplaced(fluid);
    }

    public static Fluid bucketFluid(ItemStack stack)
    {
        if (!(stack.getItem() instanceof BucketItem))
        {
            return null;
        }

        Fluid fluid = XocPlatform.bucketFluid(stack);

        return fluid == null || fluid.isSame(Fluids.EMPTY) ? null : fluid;
    }

    public static boolean canFill(Level level, BlockPos origin, Fluid fluid)
    {
        return isOpen(level.getBlockState(origin), fluid);
    }

    public static BlockPos pourOrigin(Level level, BlockPos clicked, Direction face, Fluid fluid)
    {
        if (face != null)
        {
            BlockPos neighbour = clicked.relative(face);

            if (level.getBlockState(neighbour).canBeReplaced(fluid))
            {
                return neighbour;
            }
        }

        return clicked;
    }

    public static List<BlockPos> collect(Level level, BlockPos origin, Fluid fluid, int limit)
    {
        List<BlockPos> out = new ArrayList<>();
        LongOpenHashSet seen = new LongOpenHashSet();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();

        seen.add(origin.asLong());
        queue.add(origin);

        while (!queue.isEmpty() && out.size() < limit)
        {
            BlockPos pos = queue.poll();
            BlockState state = level.getBlockState(pos);
            FluidState fluidState = state.getFluidState();

            boolean full = !fluidState.isEmpty() && FluidOps.sameFluid(fluidState.getType(), fluid);

            if (!full && !isOpen(state, fluid))
            {

                continue;
            }

            if (!full)
            {
                out.add(pos);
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

            if (seen.size() > limit * 2)
            {
                break;
            }
        }

        return out;
    }

    public static final class CavityScan
    {
        private final Level level;
        private final Fluid fluid;
        private final ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        private final LongOpenHashSet seen = new LongOpenHashSet();
        private final List<BlockPos> outline = new ArrayList<>();
        private final int limit;
        private final int outlineLimit;

        private int total;
        private boolean done;

        public CavityScan(Level level, BlockPos origin, Fluid fluid, int limit, int outlineLimit)
        {
            this.level = level;
            this.fluid = fluid;
            this.limit = Math.max(1, limit);
            this.outlineLimit = Math.max(0, outlineLimit);
            this.seen.add(origin.asLong());
            this.queue.add(origin);
        }

        public boolean isDone()
        {
            return this.done;
        }

        public int total()
        {
            return this.total;
        }

        public List<BlockPos> outline()
        {
            return this.outline;
        }

        public boolean step(long deadlineNanos)
        {
            if (this.done)
            {
                return true;
            }

            int checked = 0;

            while (!this.queue.isEmpty() && this.total < this.limit)
            {
                if ((++checked & 255) == 0 && System.nanoTime() > deadlineNanos)
                {
                    return false;
                }

                BlockPos pos = this.queue.poll();
                BlockState state = this.level.getBlockState(pos);
                FluidState fluidState = state.getFluidState();
                boolean full = !fluidState.isEmpty() && FluidOps.sameFluid(fluidState.getType(), this.fluid);

                if (!full && !isOpen(state, this.fluid))
                {
                    continue;
                }

                if (!full)
                {
                    this.total++;

                    if (this.outlineLimit <= 0 || this.outline.size() < this.outlineLimit)
                    {
                        this.outline.add(pos);
                    }
                }

                for (int[] offset : NEIGHBOURS)
                {
                    BlockPos next = pos.offset(offset[0], offset[1], offset[2]);

                    if (!this.level.isLoaded(next))
                    {
                        continue;
                    }

                    if (this.seen.add(next.asLong()))
                    {
                        this.queue.add(next);
                    }
                }

                if (this.seen.size() > this.limit * 2)
                {
                    break;
                }
            }

            this.done = true;
            return true;
        }
    }

    private static void end(Task task)
    {
        refund(task);
        DropRouter.releaseWhenIdle(task.player);
        task.player.displayClientMessage(Component.translatable("xomnichain.message.fill_fluid_done",
                task.done, fluidName(task.fluid)), true);

        XocNet.sendToPlayer(task.player,
                new ChainStatusPayload(task.done, task.done, true, task.total, task.total, false));
    }

    private static void stop(Task task, String messageKey, Object... args)
    {
        refund(task);
        DropRouter.releaseWhenIdle(task.player);
        task.player.displayClientMessage(Component.translatable(messageKey, args), true);

        XocNet.sendToPlayer(task.player,
                new ChainStatusPayload(task.done, task.done, true, task.total, task.total, false));
    }

    private static void refund(Task task)
    {
        if (task.drawn <= 0)
        {
            return;
        }

        int amount = task.drawn;
        task.drawn = 0;

        if (amount > 0)
        {
            BoundFluid.insert(task.player, new FluidStack(task.fluid, amount));
        }
    }

    private static void sendStatus(Task task)
    {
        XocNet.sendToPlayer(task.player,
                new ChainStatusPayload(task.total, task.done, false, task.total, task.total, false));
    }

    private static Component fluidName(Fluid fluid)
    {
        return fluid.defaultFluidState().createLegacyBlock().getBlock().getName();
    }
}
