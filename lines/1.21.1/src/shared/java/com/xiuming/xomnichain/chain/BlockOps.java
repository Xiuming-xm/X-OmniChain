package com.xiuming.xomnichain.chain;

import com.xiuming.xomnichain.platform.XocPlatform;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.config.XocConfig;
import com.xiuming.xomnichain.event.BreakWatch;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

public final class BlockOps
{

    private static long lastForceLog;

    private static final Set<ResourceLocation> BUILT_IN_FORCE_BREAK = Set.of(
            ResourceLocation.parse("allthemodium:allthemodium_ore"),
            ResourceLocation.parse("allthemodium:allthemodium_slate_ore"),
            ResourceLocation.parse("allthemodium:vibranium_ore"),
            ResourceLocation.parse("allthemodium:other_vibranium_ore"),
            ResourceLocation.parse("allthemodium:unobtainium_ore"));

    private static final Set<Block> vanishedLogged =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    private static boolean builtInHinted;

    private static boolean hardnessHinted;

    private BlockOps()
    {
    }

    public static BreakOutcome breakBlock(ServerPlayer player, BlockPos pos, BlockState state, XocConfig cfg,
                                          Map<BlockState, Boolean> toolCache, boolean wakeLeaves,
                                          List<ItemStack> sink, BlockPos origin)
    {
        if (state.isAir())
        {
            return BreakOutcome.NOT_BREAKABLE;
        }

        ServerLevel level = player.serverLevel();

        if (state.getDestroySpeed(level, pos) < 0.0F && !hardnessExempt(state, cfg))
        {
            return BreakOutcome.UNBREAKABLE;
        }

        if (!cfg.chainBlockEntities && state.hasBlockEntity())
        {
            return BreakOutcome.NOT_BREAKABLE;
        }

        if (!player.isCreative() && cfg.requireCorrectTool && !cfg.bypassToolCheck.matches(state)
                && !canHarvest(player, pos, state, toolCache))
        {
            return BreakOutcome.TOOL;
        }

        boolean broken;
        BreakWatch.Record cancel = null;
        List<ItemStack> drops;

        boolean forced = cfg.forceUpdate.matches(state) || isBuiltInForceUpdate(state);
        boolean fast = cfg.fastBreak && !forced;

        BlockEntity be = state.hasBlockEntity() ? level.getBlockEntity(pos) : null;

        DropCapture.begin(player);

        if (fast)
        {

            FastBreak.begin(pos);
        }

        try
        {

            BreakWatch.poll();

            broken = player.gameMode.destroyBlock(pos);

            if (!broken)
            {
                cancel = BreakWatch.poll();

                boolean forcedByConfig = cfg.forceBreak.matches(state);
                boolean forcedByCompat = !forcedByConfig && isBuiltInForceBreak(state);

                if (cancel != null && cancel.canceled() && (forcedByConfig || forcedByCompat)
                        && !pos.equals(origin) && level.getBlockState(pos).equals(state))
                {
                    broken = ForcedBreak.run(player, pos, state);

                    if (forcedByCompat)
                    {
                        noteBuiltInForceBreak(player, state);
                    }
                }
            }
        }
        finally
        {
            if (fast)
            {
                FastBreak.end();
            }

            drops = DropCapture.end();

            sink.addAll(drops);
        }

        if (broken && forced)
        {

            traceForceUpdate(state);
        }

        if (broken && fast && wakeLeaves)
        {
            wakeLeaves(level, pos);
        }

        if (broken)
        {

            if (!player.isCreative() && drops.isEmpty()
                    && state.getBlock().getLootTable() != BuiltInLootTables.EMPTY)
            {
                List<ItemStack> restored = Block.getDrops(state, level, pos, be, player,
                        player.getMainHandItem());
                restored.removeIf(ItemStack::isEmpty);

                if (!restored.isEmpty())
                {
                    sink.addAll(restored);
                    ChainEngine.hintRecovered(player, state, restored.size());
                }
            }

            return BreakOutcome.OK;
        }

        if (!level.getBlockState(pos).equals(state))
        {
            if (!player.isCreative() && drops.isEmpty())
            {
                List<ItemStack> restored = Block.getDrops(state, level, pos, null, player,
                        player.getMainHandItem());

                if (!restored.isEmpty())
                {
                    sink.addAll(restored);
                }

                logVanishedOnce(state, restored.size());
            }

            return BreakOutcome.VANISHED_RESTORED;
        }

        return cancel != null && cancel.canceled() ? BreakOutcome.EVENT_CANCELLED : BreakOutcome.NOT_REMOVED;
    }

    public static boolean isMustBreak(BlockState state, XocConfig cfg)
    {
        return isBuiltInForceBreak(state) || cfg.forceBreak.matches(state);
    }

    private static boolean isBuiltInForceBreak(BlockState state)
    {
        if (BUILT_IN_FORCE_BREAK.isEmpty())
        {
            return false;
        }

        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());

        return id != null && BUILT_IN_FORCE_BREAK.contains(id);
    }

    private static boolean hardnessExempt(BlockState state, XocConfig cfg)
    {
        boolean exempt = isMustBreak(state, cfg);

        if (exempt && !hardnessHinted)
        {
            hardnessHinted = true;
            XOmniChain.LOGGER.info("[chain] {} reports hardness -1 but the player can mine it - "
                    + "treated as breakable in chains", BuiltInRegistries.BLOCK.getKey(state.getBlock()));
        }

        return exempt;
    }

    private static void noteBuiltInForceBreak(ServerPlayer player, BlockState state)
    {
        if (builtInHinted)
        {
            return;
        }

        builtInHinted = true;
        XOmniChain.LOGGER.info("[chain] built-in forced break for ATM ore {} - "
                + "the mod's anti-automation delete branch was bypassed, loot rolled normally",
                state.getBlock());

    }

    private static void logVanishedOnce(BlockState state, int restored)
    {
        if (!vanishedLogged.add(state.getBlock()))
        {
            return;
        }

        XOmniChain.LOGGER.warn("[chain] {} was removed by another mod without drops - "
                + "loot table re-rolled, {} stack(s) restored",
                state.getBlock(), restored);
    }

    private static boolean isBuiltInForceUpdate(BlockState state)
    {
        return state.is(Blocks.GRASS_BLOCK)
                || state.is(Blocks.MYCELIUM)
                || state.is(Blocks.PODZOL)
                || state.is(Blocks.DIRT_PATH)
                || state.is(Blocks.FARMLAND);
    }

    private static void traceForceUpdate(BlockState state)
    {
        long now = System.nanoTime();

        if (now - lastForceLog < 1_000_000_000L)
        {
            return;
        }

        lastForceLog = now;
        com.xiuming.xomnichain.XOmniChain.LOGGER.info(
                "[chain] force update: {} broken with vanilla flags, neighbours notified",
                state.getBlock());
    }

    private static void wakeLeaves(ServerLevel level, BlockPos pos)
    {
        BlockState source = level.getBlockState(pos);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        for (Direction side : Direction.values())
        {
            cursor.setWithOffset(pos, side);
            BlockState neighbour = level.getBlockState(cursor);

            if (neighbour.is(BlockTags.LEAVES))
            {
                neighbour.updateShape(side.getOpposite(), source, level, cursor, pos);
            }
        }
    }

    private static boolean canHarvest(ServerPlayer player, BlockPos pos, BlockState state,
                                      Map<BlockState, Boolean> cache)
    {
        Boolean cached = cache.get(state);

        if (cached != null)
        {
            return cached;
        }

        boolean result = XocPlatform.canHarvestBlock(player.serverLevel(), pos, state, player);
        cache.put(state, result);

        return result;
    }
}
