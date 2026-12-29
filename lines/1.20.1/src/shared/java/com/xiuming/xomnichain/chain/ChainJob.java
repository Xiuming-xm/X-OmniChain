package com.xiuming.xomnichain.chain;

import com.xiuming.xomnichain.platform.XocPlatform;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class ChainJob
{
    public final ServerPlayer player;
    public final ServerLevel level;
    public final ChainAction action;
    public final ChainMode mode;
    public final BlockPos origin;
    public final BlockState originState;
    public final BlockHitResult hit;
    public final ArrayDeque<BlockPos> queue;

    public final long startGameTime;

    public int configRevision;

    public int lastStatusTick = -100;

    public final BlastScanner scanner;

    public final java.util.function.Predicate<BlockState> matcher;

    public final boolean wakeLeaves;

    public final boolean trackLeaves;

    public final int toolSlot;

    public final Item toolItem;

    public ItemStack toolSnapshot = ItemStack.EMPTY;

    public Item seedItem = net.minecraft.world.item.Items.AIR;

    public net.minecraft.world.level.material.Fluid targetFluid =
            net.minecraft.world.level.material.Fluids.EMPTY;

    public List<ItemStack> originDrops;

    public int blockLimit;

    public boolean originVanilla;

    public int displayDone()
    {
        return this.done + (this.originVanilla ? 1 : 0);
    }

    public final Set<Block> noReplant = new HashSet<>();

    public final Map<BlockState, Boolean> toolCache = new IdentityHashMap<>();

    public final Set<BlockState> failed = Collections.newSetFromMap(new IdentityHashMap<>());

    public int errored;

    public int vanishedRestored;

    public int refusedCount(BreakOutcome outcome)
    {
        return this.refusals.getOrDefault(outcome, 0);
    }

    public List<UndoBuffer.Entry> undoLog = new ArrayList<>();

    public int undoCap = 4096;

    private final Map<Integer, List<ItemStack>> tally = new java.util.HashMap<>();

    public int total;
    public int done;
    public int ticksSinceReport;

    public int skipped;

    public int refused;

    public final java.util.EnumMap<BreakOutcome, Integer> refusals =
            new java.util.EnumMap<>(BreakOutcome.class);

    public void refusedBy(BreakOutcome outcome)
    {
        this.refusals.merge(outcome, 1, Integer::sum);
    }

    public BlockState firstRefused;

    public BreakOutcome firstRefusedOutcome;

    public boolean sizeChecked;

    public long breakNanos;

    public int breakAttempts;

    public ChainJob(ServerPlayer player, ChainAction action, ChainMode mode, BlockPos origin,
                    BlockState originState, BlockHitResult hit, List<BlockPos> targets,
                    BlastScanner scanner, java.util.function.Predicate<BlockState> matcher)
    {
        this.player = player;
        this.level = player.serverLevel();
        this.action = action;
        this.mode = mode;
        this.origin = origin;
        this.originState = originState;
        this.hit = hit;
        this.queue = new ArrayDeque<>(targets);
        this.total = targets.size();
        this.startGameTime = player.serverLevel().getGameTime();
        this.scanner = scanner;
        this.matcher = matcher;

        this.originDrops = new ArrayList<>(DropCapture.takeOrigin(player));
        this.wakeLeaves = originState.is(net.minecraft.tags.BlockTags.LOGS)
                || originState.is(net.minecraft.tags.BlockTags.LEAVES);
        this.trackLeaves = action == ChainAction.BREAK
                && originState.is(net.minecraft.tags.BlockTags.LOGS);
        this.toolSlot = player.getInventory().selected;
        this.toolItem = player.getMainHandItem().getItem();
    }

    public boolean isFinished()
    {
        return this.queue.isEmpty() && (this.scanner == null || this.scanner.isDone());
    }

    public void recordUndo(BlockPos pos, BlockState state, net.minecraft.nbt.CompoundTag nbt)
    {
        if (this.undoLog == null)
        {
            return;
        }

        if (this.undoLog.size() >= this.undoCap)
        {
            this.undoLog = null;

            return;
        }

        this.undoLog.add(new UndoBuffer.Entry(pos.immutable(), state, nbt));
    }

    public void tallyDrops(List<ItemStack> drops)
    {
        for (ItemStack stack : drops)
        {
            if (stack.isEmpty())
            {
                continue;
            }

            List<ItemStack> bucket = this.tally.computeIfAbsent(
                    java.util.Objects.hash(stack.getItem(), stack.getTag()), key -> new ArrayList<>(2));

            boolean merged = false;

            for (ItemStack held : bucket)
            {
                if (ItemStack.isSameItemSameTags(held, stack))
                {
                    held.grow(stack.getCount());
                    merged = true;
                    break;
                }
            }

            if (!merged)
            {
                bucket.add(stack.copy());
            }
        }
    }

    public List<ItemStack> tallied()
    {
        List<ItemStack> out = new ArrayList<>(this.tally.size());

        for (List<ItemStack> bucket : this.tally.values())
        {
            out.addAll(bucket);
        }

        return out;
    }

    public boolean toolCanHarvest(ServerPlayer player, BlockPos pos, BlockState state)
    {
        Boolean cached = this.toolCache.get(state);

        if (cached != null)
        {
            return cached;
        }

        boolean result = XocPlatform.canHarvestBlock(player.serverLevel(), pos, state, player);
        this.toolCache.put(state, result);

        return result;
    }
}
