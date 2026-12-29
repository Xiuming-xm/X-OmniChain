package com.xiuming.xomnichain.chain;

import com.xiuming.xomnichain.platform.XocPlatform;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.config.ServerConfigStore;
import com.xiuming.xomnichain.config.XocConfig;
import com.xiuming.xomnichain.net.ChainStatusPayload;
import com.xiuming.xomnichain.net.UndoStatusPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import com.xiuming.xomnichain.net.XocNet;

public final class ChainEngine
{

    private static final int ORIGIN_CHUNK_WAIT_TICKS = 20;

    private static final int SCAN_PREFETCH_IDLE = 16;

    private static final int SCAN_PREFETCH_STALLED = 32;

    private static final java.util.List<ChunkPos> PREFETCH =
            new java.util.ArrayList<>(SCAN_PREFETCH_STALLED);

    private static boolean trace()
    {

        return XOmniChain.TRACE;
    }

    private static final long CONFIRM_WINDOW_TICKS = 6000L;

    private static final int NORMAL_UNDO_LIMIT = 4096;

    private static final int FLUID_UNDO_LIMIT = 16384;

    private static final Map<UUID, ChainJob> JOBS = new HashMap<>();
    private static final Map<UUID, PendingStart> PENDING = new HashMap<>();

    private static final Map<UUID, Integer> COOLDOWN = new HashMap<>();

    private static final Map<UUID, Long> LAST_HINT = new HashMap<>();

    private static final Map<UUID, String> LAST_FINISH = new HashMap<>();

    private static final Map<UUID, Confirm> CONFIRM = new HashMap<>();
    private static final Set<UUID> BREAKING = new HashSet<>();

    private ChainEngine()
    {
    }

    public record PendingStart(BlockPos pos, BlockState state, ChainAction action, BlockHitResult hit,
                               int waited, ItemStack toolSnapshot)
    {
        public PendingStart nextTick()
        {
            return new PendingStart(this.pos, this.state, this.action, this.hit, this.waited + 1,
                    this.toolSnapshot);
        }
    }

    private enum ConfirmResult
    {

        ARMED,

        TOO_SOON,

        CONFIRMED
    }

    private record Confirm(Block block, long armedAt, long expireAt, long lastWarn)
    {
    }

    public static boolean isBreaking(ServerPlayer player)
    {
        return BREAKING.contains(player.getUUID());
    }

    static void markBreaking(ServerPlayer player)
    {
        BREAKING.add(player.getUUID());
    }

    static void unmarkBreaking(ServerPlayer player)
    {
        BREAKING.remove(player.getUUID());
    }

    public static boolean isRunning(ServerPlayer player)
    {
        return JOBS.containsKey(player.getUUID());
    }

    public static boolean isBusy(ServerPlayer player)
    {
        UUID uuid = player.getUUID();

        return JOBS.containsKey(uuid) || PENDING.containsKey(uuid);
    }

    public static boolean isQueued(ServerPlayer player, BlockPos pos)
    {
        ChainJob job = JOBS.get(player.getUUID());

        if (job != null && job.queue.contains(pos))
        {
            return true;
        }

        PendingStart pending = PENDING.get(player.getUUID());

        return pending != null && pending.pos().equals(pos);
    }

    private static final Set<Block> RECOVERED_HINTED =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    public static void hintNoDrops(ServerPlayer player, BlockState state)
    {
        log("blocked a no-drop break: player={} block={} tool={}",
                player.getScoreboardName(), state.getBlock(), player.getMainHandItem().getItem());
        hint(player, "xomnichain.message.break_blocked", state.getBlock().getName());
    }

    public static void hintRecovered(ServerPlayer player, BlockState state, int count)
    {
        if (!RECOVERED_HINTED.add(state.getBlock()))
        {
            return;
        }

        log("recovered drops: player={} block={} count={}",
                player.getScoreboardName(), state.getBlock(), count);
        hint(player, "xomnichain.message.drop_recovered", state.getBlock().getName(), count);
    }

    public static boolean requestStart(ServerPlayer player, BlockPos pos, BlockState state,
                                       ChainAction action, BlockHitResult hit)
    {
        if (isBreaking(player))
        {

            log("skip request while breaking: player={} action={} block={}",
                    player.getScoreboardName(), action, state.getBlock());
            hint(player, "xomnichain.message.skip.busy");

            return false;
        }

        UUID uuid = player.getUUID();

        if (JOBS.containsKey(uuid))
        {
            log("skip busy at request: player={} ignoring {} while {} is running",
                    player.getScoreboardName(), state.getBlock(),
                    JOBS.get(uuid).originState.getBlock());
            hint(player, "xomnichain.message.skip.busy");

            return false;
        }

        PendingStart waiting = PENDING.get(uuid);

        if (waiting != null)
        {
            log("skip pending: player={} already waiting on {} {} (action={}), ignoring {}",
                    player.getScoreboardName(), waiting.pos(), waiting.state().getBlock(),
                    waiting.action(), state.getBlock());

            return false;
        }

        XocConfig originCfg = ServerConfigStore.get(player);

        if (action == ChainAction.BREAK && !player.isCreative() && originCfg.requireCorrectTool
                && !originCfg.bypassToolCheck.matches(state)
                && !XocPlatform.canHarvestBlock(player.serverLevel(), pos, state, player))
        {
            log("skip origin tool: player={} block={} tool={}",
                    player.getScoreboardName(), state.getBlock(),
                    player.getMainHandItem().getItem());
            hint(player, "xomnichain.message.skip.tool");

            return false;
        }

        if (action == ChainAction.BREAK)
        {
            DropCapture.expectOrigin(player, pos);
        }

        DropRouter.holdContainers(player);

        PENDING.put(uuid, new PendingStart(pos.immutable(), state, action, hit, 0,
                toolSnapshot(player)));

        return true;
    }

    public static void abort(ServerPlayer player)
    {
        ChainJob job = JOBS.remove(player.getUUID());

        if (job != null)
        {

            flushOriginDrops(job);

            XocNet.sendToPlayer(player, ChainStatusPayload.idle());
        }

        ChunkForcer.release(player.getServer(), player.getUUID());

        PENDING.remove(player.getUUID());
        BREAKING.remove(player.getUUID());
        LAST_HINT.remove(player.getUUID());
        LAST_FINISH.remove(player.getUUID());

        CONFIRM.remove(player.getUUID());

        COOLDOWN.remove(player.getUUID());
        DropRouter.clear(player);

        DropRouter.releaseWhenIdle(player);
    }

    public static void cancel(ServerPlayer player)
    {
        boolean wasBusy = isBusy(player);

        FillFluidJob.cancel(player);

        ChainJob job = JOBS.get(player.getUUID());

        if (job != null)
        {
            settleUndo(job);
        }

        abort(player);

        if (wasBusy)
        {
            player.displayClientMessage(Component.translatable("xomnichain.message.cancelled"), true);
        }
    }

    public static void undo(ServerPlayer player)
    {
        ChainJob job = JOBS.get(player.getUUID());

        if (job != null)
        {
            settleUndo(job);
            abort(player);
        }

        UndoBuffer.undo(player);
        sendUndoStatus(player);
    }

    private static long chainBudgetMs(XocConfig cfg)
    {
        return Math.max(5L, Math.min(100L, Math.max(1L, cfg.tickBudgetMs)));
    }

    public static void tick(MinecraftServer server)
    {
        tickJobs(server);

        com.xiuming.xomnichain.container.BoundContainers.tickPrune(server);
    }

    private static void tickJobs(MinecraftServer server)
    {
        tickCooldowns();

        DropRouter.retry(server);

        UndoBuffer.tick(server);

        if (!PENDING.isEmpty())
        {
            for (UUID uuid : new ArrayList<>(PENDING.keySet()))
            {
                PendingStart pending = PENDING.remove(uuid);
                ServerPlayer player = server.getPlayerList().getPlayer(uuid);

                if (player == null)
                {
                    continue;
                }

                try
                {
                    start(player, pending);
                }
                catch (RuntimeException | LinkageError e)
                {
                    XOmniChain.LOGGER.error("[chain] start failed, request dropped for {}",
                            player.getScoreboardName(), e);
                }
            }
        }

        if (JOBS.isEmpty())
        {
            return;
        }

        Iterator<Map.Entry<UUID, ChainJob>> iterator = JOBS.entrySet().iterator();

        while (iterator.hasNext())
        {
            ChainJob job = iterator.next().getValue();
            boolean keep;

            try
            {
                keep = tickJob(job);
            }
            catch (RuntimeException | LinkageError e)
            {
                XOmniChain.LOGGER.error("[chain] job aborted by an exception, player={} done={}/{}",
                        job.player.getScoreboardName(), job.done, job.total, e);
                safeFinish(job);
                keep = false;
            }

            if (!keep)
            {
                iterator.remove();
            }
        }
    }

    private static void tickCooldowns()
    {
        if (COOLDOWN.isEmpty())
        {
            return;
        }

        Iterator<Map.Entry<UUID, Integer>> iterator = COOLDOWN.entrySet().iterator();

        while (iterator.hasNext())
        {
            Map.Entry<UUID, Integer> entry = iterator.next();
            int left = entry.getValue() - 1;

            if (left <= 0)
            {
                iterator.remove();
            }
            else
            {
                entry.setValue(left);
            }
        }
    }

    private static void safeFinish(ChainJob job)
    {
        try
        {
            finish(job);
        }
        catch (RuntimeException | LinkageError e)
        {
            XOmniChain.LOGGER.error("[chain] finish failed, dropping job state for {}",
                    job.player.getScoreboardName(), e);
            ChunkForcer.release(job.player.getServer(), job.player.getUUID());
        }
    }

    private static void register(UUID uuid, ChainJob job)
    {

        if (job.trackLeaves && ServerConfigStore.get(job.player).leafDropCapture)
        {
            LeafDrops.open(job.player, job.origin);
        }

        int cap = undoCap(ServerConfigStore.get(job.player), job);

        if (job.action != ChainAction.USE && cap > 0 && UndoBuffer.discard(job.player))
        {
            sendUndoStatus(job.player);
        }

        if (cap <= 0)
        {
            job.undoLog = null;
        }
        else
        {
            job.undoCap = cap;
        }

        JOBS.put(uuid, job);
        sendStatus(job, false);
    }

    private static int undoCap(XocConfig cfg, ChainJob job)
    {
        if (cfg.undoWindowTicks <= 0)
        {
            return 0;
        }

        if (job.mode == ChainMode.BLAST)
        {
            return job.action == ChainAction.CLEAR_FLUID ? FLUID_UNDO_LIMIT : 0;
        }

        if (NORMAL_UNDO_LIMIT <= 0)
        {
            return 0;
        }

        return planned(job) <= NORMAL_UNDO_LIMIT ? NORMAL_UNDO_LIMIT : 0;
    }

    private static int planned(ChainJob job)
    {

        if (!job.queue.isEmpty())
        {
            int queued = job.queue.size();

            return job.blockLimit > 0 ? Math.min(queued, job.blockLimit) : queued;
        }

        return job.blockLimit > 0 ? job.blockLimit : Integer.MAX_VALUE;
    }

    private static void start(ServerPlayer player, PendingStart pending)
    {
        UUID uuid = player.getUUID();

        if (JOBS.containsKey(uuid))
        {
            log("skip busy: player={}", player.getScoreboardName());
            hint(player, "xomnichain.message.skip.busy");

            return;
        }

        XocConfig cfg = ServerConfigStore.get(player);

        if (pending.action() == ChainAction.BREAK)
        {
            Integer left = COOLDOWN.get(uuid);

            if (left != null && left > 0)
            {
                log("skip cooldown: player={} wait={} ticks", player.getScoreboardName(), left);

                if (left > 5)
                {
                    player.displayClientMessage(
                            Component.translatable("xomnichain.message.cooldown", left), true);
                }

                return;
            }
        }

        if (cfg.mode == ChainMode.BIND)
        {

            log("skip bind mode: player={} action={} block={}",
                    player.getScoreboardName(), pending.action(), pending.state().getBlock());
            hint(player, "xomnichain.message.skip.mode");

            return;
        }

        if (cfg.mode != ChainMode.NORMAL && pending.action() == ChainAction.USE)
        {
            log("skip mode ignores right click: player={} mode={} block={}",
                    player.getScoreboardName(), cfg.mode, pending.state().getBlock());
            hint(player, "xomnichain.message.skip.mode");

            return;
        }

        ServerLevel level = player.serverLevel();

        if (!level.isLoaded(pending.pos()))
        {
            log("skip unloaded: player={} pos={}", player.getScoreboardName(), pending.pos());
            hint(player, "xomnichain.message.skip.unloaded");

            return;
        }

        BlockState originState = pending.action() == ChainAction.USE
                ? pending.state()
                : level.getBlockState(pending.pos());

        if (originState.isAir())
        {
            originState = pending.state();
        }

        if (originState.isAir())
        {
            log("skip air: player={} pos={}", player.getScoreboardName(), pending.pos());
            hint(player, "xomnichain.message.skip.air");

            return;
        }

        UseKind kind = pending.action() == ChainAction.USE
                ? UseKind.classify(player.getMainHandItem(), originState, level, pending.pos())
                : UseKind.BREAK;

        if (pending.action() == ChainAction.USE && !cfg.chainInteractAll && !cfg.allows(kind))
        {
            log("skip action disabled: player={} action={} block={}",
                    player.getScoreboardName(), kind, originState.getBlock());

            return;
        }

        ChainMode mode = pending.action() == ChainAction.USE ? ChainMode.NORMAL : cfg.mode;

        if (pending.action() == ChainAction.CLEAR_FLUID)
        {
            startFluidClear(player, pending, cfg, level);

            return;
        }

        if (mode == ChainMode.SHAPE)
        {
            startShape(player, pending, cfg, level);

            return;
        }

        if (mode == ChainMode.BLAST)
        {
            startBlast(player, pending, cfg, level);

            return;
        }

        boolean sameFamily = pending.action() == ChainAction.USE;

        boolean plantMode = sameFamily && kind == UseKind.KNIFE;

        int cap = Math.max(1, cfg.normalMaxBlocks);

        int scanLimit = Math.min(Math.max(cap * 8, 16384), 131072);

        List<BlockPos> targets = TargetCollector.normal(level, pending.pos(), originState, cfg,
                scanLimit, sameFamily, plantMode);
        int scanned = targets.size();

        targets = keepReady(level, targets, kind);

        if (plantMode && !PlantParts.growsDownward(originState))
        {
            targets.sort(Comparator.comparingInt((BlockPos pos) -> pos.getY()).reversed());
        }

        boolean cane = PlantParts.isCane(originState);

        if (cane && pending.action() == ChainAction.USE)
        {
            log("skip cane right click: player={} pos={}",
                    player.getScoreboardName(), pending.pos());

            return;
        }

        boolean caneHarvest = cane && !PlantParts.isBottom(level, pending.pos(), originState);

        if (caneHarvest)
        {
            targets.removeIf(pos -> PlantParts.isBottom(level, pos, level.getBlockState(pos)));
        }

        if (pending.action() == ChainAction.USE)
        {
            BlockState now = level.getBlockState(pending.pos());

            if (RightClickOps.isHarvestable(now))
            {
                targets.add(pending.pos());
            }
        }
        else if (PlantParts.isColumn(originState))
        {

            targets.add(pending.pos());
        }

        if (PlantParts.isChorus(originState))
        {
            PlantParts.sortChorus(level, targets);
        }
        else if (PlantParts.growsUpward(originState))
        {
            targets.sort(Comparator.comparingInt((BlockPos pos) -> pos.getY()).reversed());
        }
        else if (PlantParts.growsDownward(originState))
        {
            targets.sort(Comparator.comparingInt((BlockPos pos) -> pos.getY()));
        }

        if (cfg.oreScanRadius > 0)
        {
            scanned += OreSweep.append(player.serverLevel(), pending.pos(), originState,
                    cfg.oreScanRadius, targets, cap);
        }

        if (targets.isEmpty())
        {

            hint(player, "xomnichain.message.skip.no_targets");
        log("skip no targets: player={} action={} block={} scanned={} family={} passable={} plant={}",
                    player.getScoreboardName(), pending.action(), originState.getBlock(), scanned,
                    BlockFamily.of(originState.getBlock()),
                    PlantProbe.isPassable(originState), PlantProbe.isPlant(originState));

            return;
        }

        boolean originInQueue = targets.contains(pending.pos());
        boolean originVanilla = pending.action() == ChainAction.BREAK && !originInQueue;
        int queueBudget = originVanilla ? Math.max(0, cap - 1) : cap;

        if (queueBudget <= 0)
        {
            hint(player, "xomnichain.message.skip.limit_one");
            log("skip limit one: player={} limit={} targets={}",
                    player.getScoreboardName(), cap, targets.size());

            return;
        }

        if (targets.size() > queueBudget)
        {
            targets = new ArrayList<>(targets.subList(0, queueBudget));
        }

        ChainJob job = new ChainJob(player, pending.action(), mode, pending.pos(), originState,
                pending.hit(), targets, null, new BlockMatcher(originState, cfg, mode, sameFamily, plantMode));
        attachToolSnapshot(job, pending);

        job.blockLimit = queueBudget;
        job.originVanilla = originVanilla;

        job.total = targets.size() + (originVanilla ? 1 : 0);

        if (kind == UseKind.PLANT)
        {
            job.seedItem = player.getMainHandItem().getItem();
        }

        register(uuid, job);

        XOmniChain.LOGGER.info("[chain] start: player={} mode={} block={} action={} kind={} scanned={} "
                        + "targets={} limit={} sameFamily={} plantMode={} family={} correctTool={} requireTool={} tool={}",
                player.getScoreboardName(), mode, originState.getBlock(), pending.action(), kind,
                scanned, targets.size(), job.blockLimit, sameFamily, plantMode,
                BlockFamily.of(originState.getBlock()),
                player.hasCorrectToolForDrops(originState), cfg.requireCorrectTool,
                player.getMainHandItem().getItem());
    }

    private static List<BlockPos> keepReady(ServerLevel level, List<BlockPos> targets, UseKind kind)
    {
        boolean cutting = kind == UseKind.KNIFE;
        boolean planting = kind == UseKind.PLANT;
        boolean harvesting = kind == UseKind.HARVEST;

        if (!cutting && !planting && !harvesting)
        {
            return targets;
        }

        List<BlockPos> kept = new ArrayList<>(targets.size());

        for (BlockPos pos : targets)
        {
            BlockState state = level.getBlockState(pos);
            boolean ready;

            if (cutting)
            {
                ready = PlantProbe.isReady(state);
            }
            else if (planting)
            {
                ready = CropOps.isFreeAbove(level, pos);
            }
            else
            {
                ready = CropOps.isRipe(state);
            }

            if (ready)
            {
                kept.add(pos);
            }
        }

        return kept;
    }

    private static void startBlast(ServerPlayer player, PendingStart pending, XocConfig cfg, ServerLevel level)
    {
        UUID uuid = player.getUUID();

        if (!ChunkForcer.ensureOne(level, new ChunkPos(pending.pos()), uuid))
        {
            if (pending.waited() < ORIGIN_CHUNK_WAIT_TICKS)
            {
                PENDING.put(uuid, pending.nextTick());

                return;
            }

            log("warn: player={} origin chunk still loading after {} ticks",
                    player.getScoreboardName(), pending.waited());
        }

        BlockMatcher matcher = new BlockMatcher(pending.state(), cfg, ChainMode.BLAST);
        BlastScanner scanner = new BlastScanner(level, pending.pos(), cfg, matcher, uuid);

        ChainJob job = new ChainJob(player, pending.action(), ChainMode.BLAST, pending.pos(), pending.state(),
                pending.hit(), List.of(), scanner, matcher);
        job.originVanilla = true;
        attachToolSnapshot(job, pending);
        register(uuid, job);

        log("start: player={} mode=BLAST block={} chunks={} correctTool={} requireTool={} tool={}",
                player.getScoreboardName(), pending.state().getBlock(), scanner.chunkCount(),
                player.hasCorrectToolForDrops(pending.state()), cfg.requireCorrectTool,
                player.getMainHandItem().getItem());
    }

    private static void startShape(ServerPlayer player, PendingStart pending, XocConfig cfg, ServerLevel level)
    {
        Direction direction = directionOf(player, pending);

        ShapeSpec spec = ShapeSpec.of(cfg);

        List<BlockPos> targets = ShapeScanner.collect(level, pending.pos(), direction, spec,
                cfg.shapeStopAtGap,
                state -> TargetCollector.shapeTarget(player, state, cfg));

        if (targets.isEmpty())
        {
            log("skip no targets: player={} mode=SHAPE shape={} dir={} distance={} block={}",
                    player.getScoreboardName(), cfg.shapeKind, direction, cfg.shapeMaxDistance,
                    pending.state().getBlock());

            return;
        }

        java.util.function.Predicate<BlockState> matcher = state ->
                TargetCollector.shapeTarget(player, state, cfg);

        ChainJob job = new ChainJob(player, ChainAction.BREAK, ChainMode.SHAPE, pending.pos(), pending.state(),
                pending.hit(), targets, null, matcher);

        job.blockLimit = 0;
        attachToolSnapshot(job, pending);

        job.originVanilla = true;
        job.total = targets.size() + 1;

        register(player.getUUID(), job);

        log("start: player={} mode=SHAPE shape={} size={} dir={} block={} targets={} tool={}",
                player.getScoreboardName(), cfg.shapeKind, spec.sizeKey(), direction,
                pending.state().getBlock(), targets.size(), player.getMainHandItem().getItem());
    }

    private static Direction directionOf(ServerPlayer player, PendingStart pending)
    {
        if (pending.hit() != null)
        {
            return pending.hit().getDirection().getOpposite();
        }

        Direction face = faceOf(player, pending.pos(), pending.state());

        if (face != null)
        {
            return face.getOpposite();
        }

        Vec3 look = player.getLookAngle();

        return Direction.getNearest(look.x, look.y, look.z);
    }

    private static Direction faceOf(ServerPlayer player, BlockPos pos, BlockState state)
    {
        VoxelShape shape = state.getShape(player.serverLevel(), pos);

        if (shape.isEmpty())
        {
            return null;
        }

        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1.0F)
                .scale(eye.distanceTo(Vec3.atCenterOf(pos)) + 2.0D));

        BlockHitResult hit = shape.clip(eye, end, pos);

        return hit == null ? null : hit.getDirection();
    }

    private static void startFluidClear(ServerPlayer player, PendingStart pending, XocConfig cfg,
                                        ServerLevel level)
    {
        UUID uuid = player.getUUID();
        Fluid fluid = level.getFluidState(pending.pos()).getType();

        if (fluid == Fluids.EMPTY && pending.state().getBlock() instanceof LiquidBlock)
        {
            fluid = pending.state().getFluidState().getType();
        }

        if (fluid == Fluids.EMPTY)
        {
            log("skip fluid: player={} no fluid at {}", player.getScoreboardName(), pending.pos());

            return;
        }

        if (fluid instanceof FlowingFluid flowing)
        {
            fluid = flowing.getSource();
        }

        final Fluid target = fluid;

        if (!ChunkForcer.ensureOne(level, new ChunkPos(pending.pos()), uuid))
        {
            if (pending.waited() < ORIGIN_CHUNK_WAIT_TICKS)
            {
                PENDING.put(uuid, pending.nextTick());

                return;
            }

            log("warn: player={} origin chunk still loading after {} ticks",
                    player.getScoreboardName(), pending.waited());
        }

        java.util.function.Predicate<BlockState> matcher = state -> {
            net.minecraft.world.level.material.FluidState held = state.getFluidState();

            return !held.isEmpty() && FluidOps.sameFluid(held.getType(), target);
        };

        BlastScanner scanner = new BlastScanner(level, pending.pos(), cfg, matcher, uuid);

        ChainJob job = new ChainJob(player, ChainAction.CLEAR_FLUID, ChainMode.BLAST, pending.pos(),
                pending.state(), pending.hit(), List.of(), scanner, matcher);
        job.targetFluid = target;
        attachToolSnapshot(job, pending);

        register(uuid, job);

        player.displayClientMessage(Component.translatable("xomnichain.message.fluid_clear",
                fluidName(fluid)), true);

        log("start: player={} mode=FLUID_CLEAR fluid={} chunks={}",
                player.getScoreboardName(), fluid, scanner.chunkCount());
    }

    private static Component fluidName(Fluid fluid)
    {
        return fluid.defaultFluidState().createLegacyBlock().getBlock().getName();
    }

    private static String refusalText(ChainJob job)
    {
        if (job.refusals.isEmpty())
        {
            return "-";
        }

        StringBuilder out = new StringBuilder();

        for (var entry : job.refusals.entrySet())
        {
            if (out.length() > 0)
            {
                out.append(',');
            }

            out.append(entry.getKey()).append('=').append(entry.getValue());
        }

        return out.toString();
    }

    private static void reportThroughput(ChainJob job)
    {
        if (job.done < 64)
        {
            return;
        }

        long ticks = Math.max(1L, job.level.getGameTime() - job.startGameTime);
        double seconds = ticks / 20.0D;
        int displayed = job.displayDone();
        double rate = displayed / seconds;

        job.player.displayClientMessage(Component.translatable("xomnichain.message.chain_done",
                displayed,
                String.format(java.util.Locale.ROOT, "%.1f", seconds),
                String.format(java.util.Locale.ROOT, "%.0f", rate)), true);
    }

    private static void hint(ServerPlayer player, String langKey, Object... args)
    {
        long now = System.nanoTime();
        Long last = LAST_HINT.get(player.getUUID());

        if (last != null && now - last < 1_500_000_000L)
        {
            return;
        }

        LAST_HINT.put(player.getUUID(), now);
        player.displayClientMessage(Component.translatable(langKey, args), true);
    }

    public static List<String> diagnose(ServerPlayer player, BlockPos pos)
    {
        List<String> out = new java.util.ArrayList<>();
        XocConfig cfg = ServerConfigStore.get(player);
        ServerLevel level = player.serverLevel();

        if (!level.isLoaded(pos))
        {
            out.add("pos=" + pos.toShortString() + " 区块未加载 / chunk not loaded");
            return out;
        }

        BlockState live = level.getBlockState(pos);
        PendingStart pending = PENDING.get(player.getUUID());
        ChainJob job = JOBS.get(player.getUUID());

        out.add("pos=" + pos.toShortString()
                + " block=" + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(live.getBlock())
                + " state=" + live);
        out.add("mode=" + cfg.mode + " requireTool=" + cfg.requireCorrectTool
                + " canHarvestBlock=" + XocPlatform.canHarvestBlock(level, pos, live, player)
                + " hasCorrectToolForDrops=" + player.hasCorrectToolForDrops(live));
        out.add("job=" + (job == null ? "-" : job.mode + ":" + job.done + "/" + job.total
                + " limit=" + job.blockLimit + " originVanilla=" + job.originVanilla
                + " display=" + job.displayDone())
                + " pending=" + (pending == null ? "-"
                        : pending.pos().toShortString() + " " + pending.state())
                + " breaking=" + isBreaking(player)
                + " cooldown=" + COOLDOWN.getOrDefault(player.getUUID(), 0)
                + " chainKey=" + com.xiuming.xomnichain.event.KeyState.isChainHeld(player));

        if (pending != null)
        {
            out.add("pending.state == live.state ? " + pending.state().equals(live)
                    + "  pending=" + pending.state() + "  live=" + live);
        }

        List<BlockPos> targets = TargetCollector.normal(level, pos, live, cfg, 512);
        out.add("floodFill(limit 512)=" + targets.size());

        BlockMatcher matcher = new BlockMatcher(live, cfg, ChainMode.NORMAL, false, false);
        int shown = 0;

        for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values())
        {
            BlockState near = level.getBlockState(pos.relative(side));

            if (!matcher.test(near) && shown < 5)
            {
                shown++;
                out.add("  neighbour " + side + " "
                        + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(near.getBlock())
                        + " refused");
            }
        }

        out.add("lastFinish=" + LAST_FINISH.getOrDefault(player.getUUID(), "-"));
        return out;
    }

    private static void log(String format, Object... args)
    {
        if (trace())
        {
            XOmniChain.LOGGER.info("[chain] " + format, args);
        }
    }

    private static boolean tickJob(ChainJob job)
    {
        ServerPlayer player = job.player;

        if (player.hasDisconnected() || player.isDeadOrDying() || player.serverLevel() != job.level)
        {
            finish(job);

            return false;
        }

        if (!lockTool(job))
        {
            log("stop: tool changed, player={} done={}/{}",
                    player.getScoreboardName(), job.done, job.total);
            finish(job);

            return false;
        }

        XocConfig cfg = ServerConfigStore.get(player);
        List<ItemStack> drops = new ArrayList<>();

        if (!job.originDrops.isEmpty())
        {
            drops.addAll(job.originDrops);
            job.originDrops.clear();
        }

        boolean aborted = false;

        long deadline = System.nanoTime() + chainBudgetMs(cfg) * 1_000_000L;

        BREAKING.add(player.getUUID());

        try
        {
            boolean sweeping = job.scanner != null && !job.scanner.isDone();

            if (sweeping)
            {
                job.scanner.scan(deadline, job.queue);

                ChunkPos wanted = job.scanner.waitingChunk();

                if (wanted != null)
                {
                    ChunkForcer.ensureOne(job.level, wanted, player.getUUID());
                }

                PREFETCH.clear();

                job.scanner.pendingChunks(
                        job.scanner.waitedTicks() > 0 ? SCAN_PREFETCH_STALLED : SCAN_PREFETCH_IDLE,
                        PREFETCH);

                for (int i = 0; i < PREFETCH.size(); i++)
                {
                    ChunkForcer.ensureOne(job.level, PREFETCH.get(i), player.getUUID());
                }

                if (job.originVanilla)
                {
                    job.queue.remove(job.origin);
                }
            }

            if (!job.sizeChecked && job.scanner != null && !job.scanner.isDone())
            {
                return reportAndContinue(job);
            }

            if (!job.sizeChecked)
            {
                job.sizeChecked = true;

                if (job.originVanilla)
                {
                    job.queue.remove(job.origin);
                }

                job.total = (job.scanner != null ? job.scanner.matched() : job.queue.size())
                        + (job.originVanilla ? 1 : 0);

                boolean confirmable = job.mode == ChainMode.BLAST || job.action == ChainAction.CLEAR_FLUID;

                if (confirmable && cfg.blastWarnThreshold > 0 && job.total > cfg.blastWarnThreshold)
                {
                    ConfirmResult result = takeConfirmation(player, job.originState.getBlock(), cfg);

                    if (result != ConfirmResult.CONFIRMED)
                    {

                        boolean restored = restoreOrigin(job);

                        if (takeWarn(player))
                        {
                            warnConfirm(player, job, cfg, result, restored);
                        }

                        log("skip needs confirm: player={} block={} targets={} result={} restored={}",
                                player.getScoreboardName(), job.originState.getBlock(),
                                job.total, result, restored);
                        aborted = true;
                    }
                }

                if (!aborted && job.scanner != null && job.scanner.spilled())
                {
                    job.queue.clear();
                    job.scanner.beginStreaming();
                    log("streaming sweep: player={} total={} block={}",
                            player.getScoreboardName(), job.total,
                            job.originState.getBlock());
                }
            }

            if (!aborted)
            {
                aborted = drain(job, cfg, drops, deadline);
            }
        }
        finally
        {
            BREAKING.remove(player.getUUID());
        }

        if (!drops.isEmpty())
        {

            job.tallyDrops(drops);

            try
            {
                DropRouter.route(player, drops, cfg.routeToContainers);
            }
            catch (RuntimeException | LinkageError e)
            {
                XOmniChain.LOGGER.warn("[chain] drop routing failed, items left in the world", e);
                dropEach(player, drops);
            }
        }

        if (aborted || job.isFinished())
        {
            finish(job);

            return false;
        }

        return reportAndContinue(job);
    }

    private static boolean lockTool(ChainJob job)
    {
        ServerPlayer player = job.player;

        if (job.toolItem == Items.AIR)
        {
            return true;
        }

        if (player.getInventory().selected != job.toolSlot)
        {
            player.getInventory().selected = job.toolSlot;
            player.connection.send(new ClientboundSetCarriedItemPacket(job.toolSlot));
        }

        if (player.getMainHandItem().getItem() == job.toolItem)
        {
            return true;
        }

        return !RightClickOps.swapIn(player, job.toolItem).isEmpty();
    }

    private static boolean reportAndContinue(ChainJob job)
    {
        job.ticksSinceReport++;

        boolean sweeping = job.scanner != null && !job.scanner.isDone() && !job.scanner.isStreaming();

        if (job.ticksSinceReport >= (sweeping ? 1 : 5))
        {
            job.ticksSinceReport = 0;
            sendStatus(job, false);
        }

        return true;
    }

    private static void sendStatus(ChainJob job, boolean finished)
    {

        if (!finished && job.player.tickCount - job.lastStatusTick < 4)
        {
            return;
        }

        job.lastStatusTick = job.player.tickCount;

        boolean streaming = job.scanner != null && job.scanner.isStreaming();
        int displayTotal = job.total;

        if (!job.sizeChecked && job.scanner != null)
        {
            displayTotal = job.scanner.matched() + (job.originVanilla ? 1 : 0);
        }

        int scanned = streaming || job.scanner == null ? 0 : job.scanner.chunksDone();
        int scanTotal = streaming || job.scanner == null ? 0 : job.scanner.chunkCount();
        boolean capped = job.scanner != null && job.scanner.isTruncated();

        XocNet.sendToPlayer(job.player,
                new ChainStatusPayload(displayTotal, job.displayDone(), finished, scanned, scanTotal, capped));
    }

    private static boolean drain(ChainJob job, XocConfig cfg, List<ItemStack> drops, long deadline)
    {
        ServerPlayer player = job.player;

        if (job.configRevision != cfg.revision)
        {
            job.configRevision = cfg.revision;
            int before = job.queue.size();

            job.queue.removeIf(pos ->
            {
                BlockState state = job.level.getBlockState(pos);
                return !job.matcher.test(state);
            });

            int removed = before - job.queue.size();

            if (removed > 0)
            {
                job.total = Math.max(job.done, job.total - removed);
                log("config v{}: dropped {} queued block(s), player={} remaining={}",
                        cfg.revision, removed, player.getScoreboardName(), job.queue.size());
            }
        }

        int target = Math.max(1, cfg.blocksPerTick);

        int attemptCap = target * 8;

        long start = System.nanoTime();
        int attempted = 0;
        int succeeded = 0;
        boolean aborted = false;
        boolean planting = job.action == ChainAction.USE && job.seedItem != Items.AIR;

        LevelChunk chunk = null;
        long chunkKey = Long.MIN_VALUE;

        while (succeeded < target && attempted < attemptCap)
        {

            if (job.blockLimit > 0 && job.done >= job.blockLimit)
            {
                log("stop: block limit reached, player={} limit={}",
                        player.getScoreboardName(), job.blockLimit);
                aborted = true;
                break;
            }

            BlockPos pos = job.queue.poll();

            if (pos == null)
            {
                break;
            }

            if ((attempted & 7) == 7 && System.nanoTime() > deadline)
            {
                job.queue.addFirst(pos);
                break;
            }

            attempted++;

            int chunkX = pos.getX() >> 4;
            int chunkZ = pos.getZ() >> 4;
            long key = ChunkPos.asLong(chunkX, chunkZ);

            if (key != chunkKey)
            {

                chunkKey = key;
                chunk = job.level.hasChunk(chunkX, chunkZ) ? job.level.getChunk(chunkX, chunkZ) : null;
            }

            if (chunk == null)
            {
                job.skipped++;
                dropFromTotal(job);
                continue;
            }

            BlockState state = chunk.getBlockState(pos);

            if (job.failed.contains(state))
            {
                job.skipped++;
                dropFromTotal(job);
                continue;
            }

            if (!valid(job, pos, state))
            {
                job.skipped++;
                dropFromTotal(job);
                continue;
            }

            if (job.noReplant.contains(state.getBlock()))
            {
                job.skipped++;
                dropFromTotal(job);
                continue;
            }

            if (planting && !CropOps.isFreeAbove(job.level, pos))
            {
                job.skipped++;
                dropFromTotal(job);
                continue;
            }

            if (!toolHasBudget(player, cfg))
            {
                log("stop: tool below reserve, player={} done={}/{}",
                        player.getScoreboardName(), job.done, job.total);

                ItemStack tool = player.getMainHandItem();

                player.displayClientMessage(Component.translatable("xomnichain.message.tool_low",
                        Math.max(0, tool.getMaxDamage() - tool.getDamageValue())), true);
                aborted = true;
                break;
            }

            if (planting && !RightClickOps.hasSeed(player, job.seedItem))
            {
                player.displayClientMessage(Component.translatable("xomnichain.message.no_seed"), true);
                log("stop: out of seeds, player={} done={}/{}",
                        player.getScoreboardName(), job.done, job.total);
                aborted = true;
                break;
            }

            boolean done;

            net.minecraft.nbt.CompoundTag undoNbt = null;

            if (job.undoLog != null && job.action == ChainAction.BREAK && state.hasBlockEntity())
            {
                BlockEntity entity = job.level.getBlockEntity(pos);

                if (entity != null)
                {
                    try
                    {
                        undoNbt = entity.saveWithFullMetadata(job.level.registryAccess());
                    }
                    catch (RuntimeException | LinkageError ignored)
                    {

                        undoNbt = null;
                    }
                }
            }

            BreakOutcome outcome = null;

            try
            {
                if (job.action == ChainAction.CLEAR_FLUID)
                {
                    done = FluidOps.clear(job.level, pos, job.targetFluid);
                }
                else if (job.action == ChainAction.USE)
                {
                    done = RightClickOps.useOn(player, pos, job.hit, drops, job.toolItem, job.noReplant);
                }
                else
                {
                    outcome = BlockOps.breakBlock(player, pos, state, cfg, job.toolCache, job.wakeLeaves,
                            drops, job.origin);

                    if (!outcome.broke())
                    {
                        job.refusedBy(outcome);
                    }
                    else if (outcome == BreakOutcome.VANISHED_RESTORED)
                    {
                        job.vanishedRestored++;
                    }

                    done = outcome.broke();
                }
            }
            catch (RuntimeException | LinkageError e)
            {
                job.errored++;

                if (job.failed.add(state))
                {
                    logBroken(player, pos, state, e);
                }

                continue;
            }

            if (done)
            {
                job.done++;
                succeeded++;

                if (job.trackLeaves)
                {
                    LeafDrops.extend(job.player, pos);
                }

                if (job.action != ChainAction.USE)
                {
                    job.recordUndo(pos, state, undoNbt);
                }
            }
            else
            {
                job.refused++;

                if (job.firstRefused == null)
                {
                    job.firstRefused = state;
                    job.firstRefusedOutcome = outcome;
                }

                dropFromTotal(job);
            }
        }

        job.breakNanos += System.nanoTime() - start;
        job.breakAttempts += attempted;

        return aborted;
    }

    private static void logBroken(ServerPlayer player, BlockPos pos, BlockState state, Throwable e)
    {
        XOmniChain.LOGGER.warn("[chain] skipped {} at {} for {}: {} - further blocks of this "
                        + "type are skipped for this chain",
                state.getBlock(), pos, player.getScoreboardName(),
                e.toString());
        XOmniChain.LOGGER.warn("[chain] caused by", e);
    }

    private static void dropFromTotal(ChainJob job)
    {
        if (job.total > job.displayDone())
        {
            job.total--;
        }
    }

    private static boolean valid(ChainJob job, BlockPos pos, BlockState state)
    {

        return job.matcher.test(state);
    }

    private static boolean toolHasBudget(ServerPlayer player, XocConfig cfg)
    {
        ItemStack tool = player.getMainHandItem();

        if (!tool.isDamageableItem())
        {
            return true;
        }

        int remaining = tool.getMaxDamage() - tool.getDamageValue();

        return remaining > cfg.toolDurabilityReserve;
    }

    private static ConfirmResult takeConfirmation(ServerPlayer player, Block block, XocConfig cfg)
    {
        long now = player.serverLevel().getGameTime();
        Confirm confirm = CONFIRM.get(player.getUUID());

        if (confirm == null || confirm.block() != block || now > confirm.expireAt())
        {
            CONFIRM.put(player.getUUID(), new Confirm(block, now, now + CONFIRM_WINDOW_TICKS, 0L));

            return ConfirmResult.ARMED;
        }

        if (now - confirm.armedAt() < Math.max(0, cfg.blastConfirmMinTicks))
        {
            CONFIRM.put(player.getUUID(), new Confirm(block, now, now + CONFIRM_WINDOW_TICKS,
                    confirm.lastWarn()));

            return ConfirmResult.TOO_SOON;
        }

        CONFIRM.remove(player.getUUID());

        return ConfirmResult.CONFIRMED;
    }

    private static boolean takeWarn(ServerPlayer player)
    {
        long now = player.serverLevel().getGameTime();
        Confirm confirm = CONFIRM.get(player.getUUID());

        if (confirm == null || now - confirm.lastWarn() < 20L)
        {
            return false;
        }

        CONFIRM.put(player.getUUID(), new Confirm(confirm.block(), confirm.armedAt(),
                confirm.expireAt(), now));

        return true;
    }

    private static void warnConfirm(ServerPlayer player, ChainJob job, XocConfig cfg,
                                    ConfirmResult result, boolean restored)
    {
        String key = result == ConfirmResult.TOO_SOON
                ? "xomnichain.message.confirm_too_fast"
                : "xomnichain.message.blast_confirm";

        if (job.action == ChainAction.CLEAR_FLUID)
        {
            player.displayClientMessage(Component.translatable("xomnichain.message.fluid_confirm",
                    fluidName(player.serverLevel().getFluidState(job.origin).getType()),
                    job.total, cfg.blastWarnThreshold), false);

            return;
        }

        player.displayClientMessage(Component.translatable(key, job.total,
                job.originState.getBlock().getName(), cfg.blastWarnThreshold), false);

        if (!restored)
        {

            player.displayClientMessage(Component.translatable("xomnichain.message.confirm_not_restored"), false);
        }
    }

    private static boolean restoreOrigin(ChainJob job)
    {
        if (job.mode != ChainMode.BLAST || job.action != ChainAction.BREAK)
        {
            return false;
        }

        if (job.originState.hasBlockEntity())
        {
            return false;
        }

        job.level.setBlock(job.origin, job.originState, Block.UPDATE_ALL);
        job.originDrops.clear();

        return true;
    }

    private static void flushOriginDrops(ChainJob job)
    {
        if (job.originDrops.isEmpty())
        {
            return;
        }

        List<ItemStack> stacks = new ArrayList<>(job.originDrops);
        job.originDrops.clear();

        try
        {
            DropRouter.route(job.player, stacks, ServerConfigStore.get(job.player).routeToContainers);
        }
        catch (RuntimeException | LinkageError e)
        {
            dropEach(job.player, stacks);
        }
    }

    private static void dropEach(ServerPlayer player, List<ItemStack> stacks)
    {
        for (ItemStack stack : stacks)
        {
            try
            {
                DropRouter.dropAtFeet(player, stack);
            }
            catch (RuntimeException | LinkageError ignored)
            {

            }
        }
    }

    private static ItemStack toolSnapshot(ServerPlayer player)
    {
        ItemStack held = player.getMainHandItem();

        if (held.isEmpty() || player.isCreative())
        {
            return ItemStack.EMPTY;
        }

        boolean damageable = held.isDamageableItem();
        boolean powered = XocPlatform.hasEnergyStorage(held);

        return damageable || powered ? held.copy() : ItemStack.EMPTY;
    }

    private static void attachToolSnapshot(ChainJob job, PendingStart pending)
    {
        ItemStack click = pending.toolSnapshot();

        if (!click.isEmpty() && click.getItem() == job.toolItem
                && job.player.getMainHandItem().getItem() == job.toolItem)
        {
            job.toolSnapshot = click.copy();
        }
        else
        {
            job.toolSnapshot = toolSnapshot(job.player);
        }
    }

    private static void settleUndo(ChainJob job)
    {
        if (job.action == ChainAction.USE || job.undoLog == null || job.undoLog.isEmpty())
        {
            return;
        }

        UndoBuffer.push(job.player, job.level, job.undoLog, job.tallied(),
                ServerConfigStore.get(job.player).undoWindowTicks,
                job.toolSnapshot, job.toolSlot);
        sendUndoStatus(job.player);
    }

    static void sendUndoStatus(ServerPlayer player)
    {
        XocNet.sendToPlayer(player,
                new UndoStatusPayload(UndoBuffer.available(player), UndoBuffer.secondsLeft(player)));
    }

    private static void finish(ChainJob job)
    {
        XocConfig cfg = ServerConfigStore.get(job.player);

        flushOriginDrops(job);

        settleUndo(job);

        if (job.action == ChainAction.BREAK && job.done > 0)
        {
            int ticks = Math.max(0, cfg.miningCooldownTicks);

            if (ticks > 0)
            {
                COOLDOWN.put(job.player.getUUID(), ticks);
            }
            else
            {
                COOLDOWN.remove(job.player.getUUID());
            }
        }

        reportThroughput(job);

        LAST_FINISH.put(job.player.getUUID(), "done=" + job.displayDone() + " refused=" + job.refused
                + " refusals=" + refusalText(job) + " skipped=" + job.skipped
                + " errored=" + job.errored + " total=" + job.total);

        if (job.scanner != null && job.scanner.unloadedChunks() > 0)
        {
            int missed = job.scanner.unloadedChunks();

            log("unloaded chunks: player={} count={}", job.player.getScoreboardName(), missed);
            job.player.displayClientMessage(
                    Component.translatable("xomnichain.message.chunks_missing", missed), false);
        }

        XocNet.sendToPlayer(job.player, ChainStatusPayload.idle());
        ChunkForcer.release(job.player.getServer(), job.player.getUUID());

        if (job.trackLeaves && cfg.leafInstantSweep && job.mode != ChainMode.BLAST)
        {
            LeafDrops.Bounds leafBox = LeafDrops.bounds(job.player);

            if (leafBox != null)
            {
                LeafSweep.schedule(job.player, job.level, leafBox);
            }
        }

        DropRouter.releaseWhenIdle(job.player);

        log("finish: player={} mode={} done={} displayed={} refused={} refusals={} skipped={} errored={} "
                        + "total={} left={} cost={}us/block spent={}ms firstRefused={}",
                job.player.getScoreboardName(), job.mode, job.done, job.displayDone(),
                job.refused, refusalText(job),
                job.skipped, job.errored, job.total, job.queue.size(),
                job.breakAttempts == 0 ? 0 : job.breakNanos / job.breakAttempts / 1000L,
                job.breakNanos / 1_000_000L,
                job.firstRefused == null ? "-" : job.firstRefused);
    }
}
