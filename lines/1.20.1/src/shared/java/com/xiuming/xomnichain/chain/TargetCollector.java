package com.xiuming.xomnichain.chain;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

import com.xiuming.xomnichain.config.ChainGroup;
import com.xiuming.xomnichain.config.XocConfig;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

public final class TargetCollector
{
    private static final Set<Block> NEVER = Set.of(
            Blocks.BEDROCK, Blocks.BARRIER, Blocks.COMMAND_BLOCK, Blocks.CHAIN_COMMAND_BLOCK,
            Blocks.REPEATING_COMMAND_BLOCK, Blocks.STRUCTURE_BLOCK, Blocks.STRUCTURE_VOID,
            Blocks.JIGSAW, Blocks.END_PORTAL_FRAME, Blocks.END_PORTAL, Blocks.NETHER_PORTAL,
            Blocks.SPAWNER, Blocks.REINFORCED_DEEPSLATE, Blocks.LIGHT, Blocks.VOID_AIR,
            Blocks.WATER, Blocks.LAVA, Blocks.MOVING_PISTON);

    private static final int[][] NEIGHBOURS_6 = {
            {0, 1, 0}, {0, -1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}
    };

    private static final int[][] NEIGHBOURS_26 = buildNeighbours();

    private static int[][] buildNeighbours()
    {
        int[][] out = new int[26][];
        int index = 0;

        for (int dx = -1; dx <= 1; dx++)
        {
            for (int dy = -1; dy <= 1; dy++)
            {
                for (int dz = -1; dz <= 1; dz++)
                {
                    if (dx != 0 || dy != 0 || dz != 0)
                    {
                        out[index++] = new int[]{dx, dy, dz};
                    }
                }
            }
        }

        return out;
    }

    private TargetCollector()
    {
    }

    private static final class States
    {
        private final Level level;
        private long key = Long.MIN_VALUE;
        private LevelChunk chunk;

        private States(Level level)
        {
            this.level = level;
        }

        private BlockState at(BlockPos pos)
        {
            int chunkX = pos.getX() >> 4;
            int chunkZ = pos.getZ() >> 4;
            long next = ChunkPos.asLong(chunkX, chunkZ);

            if (next != this.key)
            {
                this.key = next;
                this.chunk = this.level.hasChunk(chunkX, chunkZ)
                        ? this.level.getChunk(chunkX, chunkZ)
                        : null;
            }

            return this.chunk == null ? null : this.chunk.getBlockState(pos);
        }
    }

    public static boolean isCandidate(BlockState state, XocConfig cfg)
    {
        if (state.isAir() || NEVER.contains(state.getBlock()))
        {
            return false;
        }

        if (state.getBlock() instanceof LiquidBlock)
        {
            return false;
        }

        return cfg.chainBlockEntities || !state.hasBlockEntity();
    }

    public static boolean shapeTarget(Player player, BlockState state, XocConfig cfg)
    {
        if (state.isAir() || NEVER.contains(state.getBlock()))
        {
            return false;
        }

        if (state.getBlock() instanceof LiquidBlock)
        {
            return false;
        }

        if (state.hasBlockEntity() && !cfg.chainBlockEntities)
        {
            return false;
        }

        if (cfg.requireCorrectTool && !player.isCreative())
        {
            if (!player.hasCorrectToolForDrops(state))
            {
                return false;
            }

            if (state.getBlock().getLootTable() == BuiltInLootTables.EMPTY)
            {
                return false;
            }
        }

        return true;
    }

    public static boolean openSpace(BlockState state)
    {
        return state.isAir() || state.getBlock() instanceof LiquidBlock;
    }

    private static List<BlockPos> normal(Level level, BlockPos origin, BlockState originState, XocConfig cfg)
    {
        return normal(level, origin, originState, cfg, cfg.normalMaxBlocks);
    }

    public static List<BlockPos> normal(Level level, BlockPos origin, BlockState originState, XocConfig cfg, int limit)
    {
        return normal(level, origin, originState, cfg, limit, false);
    }

    public static List<BlockPos> normal(Level level, BlockPos origin, BlockState originState, XocConfig cfg,
                                        int limit, boolean sameFamily)
    {
        return normal(level, origin, originState, cfg, limit, sameFamily, false);
    }

    public static List<BlockPos> normal(Level level, BlockPos origin, BlockState originState, XocConfig cfg,
                                        int limit, boolean sameFamily, boolean plantMode)
    {
        int[][] offsets = cfg.normalDiagonal ? NEIGHBOURS_26 : NEIGHBOURS_6;
        BlockMatcher matcher = new BlockMatcher(originState, cfg, ChainMode.NORMAL, sameFamily, plantMode);
        LongOpenHashSet seen = new LongOpenHashSet();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        List<BlockPos> out = new ArrayList<>();

        seen.add(origin.asLong());

        boolean wide = cfg.wideGrass && PlantParts.isGrassLike(originState);
        States states = new States(level);

        for (int[] offset : offsets)
        {
            BlockPos next = origin.offset(offset[0], offset[1], offset[2]);

            if (seen.add(next.asLong()))
            {
                queue.add(next);
            }
        }

        while (!queue.isEmpty() && out.size() < limit)
        {
            BlockPos pos = queue.poll();
            BlockState state = states.at(pos);

            if (state == null)
            {
                continue;
            }

            if (!matcher.test(state))
            {
                continue;
            }

            out.add(pos);

            for (int[] offset : offsets)
            {
                BlockPos next = pos.offset(offset[0], offset[1], offset[2]);

                if (seen.add(next.asLong()))
                {
                    queue.add(next);
                }
            }

            if (wide)
            {
                enqueueAcrossGaps(states, pos, offsets, matcher, seen, queue);
            }
        }

        return out;
    }

    private static void enqueueAcrossGaps(States states, BlockPos pos, int[][] directions,
                                          Predicate<BlockState> matcher, LongOpenHashSet seen,
                                          ArrayDeque<BlockPos> queue)
    {
        for (int[] dir : directions)
        {
            for (int step = 2; step <= 3; step++)
            {
                BlockPos candidate = pos.offset(dir[0] * step, dir[1] * step, dir[2] * step);
                BlockState state = states.at(candidate);

                if (state == null || !matcher.test(state))
                {
                    continue;
                }

                if (!openBetween(states, pos, dir, step))
                {
                    continue;
                }

                if (seen.add(candidate.asLong()))
                {
                    queue.add(candidate);
                }
            }
        }
    }

    private static boolean openBetween(States states, BlockPos from, int[] dir, int step)
    {
        for (int index = 1; index < step; index++)
        {
            BlockState between = states.at(from.offset(dir[0] * index, dir[1] * index, dir[2] * index));

            if (between == null || (!openSpace(between) && !between.canBeReplaced()))
            {
                return false;
            }
        }

        return true;
    }

    public static final class NormalScan
    {
        private final States states;
        private final BlockMatcher matcher;
        private final int[][] offsets;
        private final boolean wide;
        private final int limit;
        private final int outlineLimit;
        private final BiPredicate<BlockPos, BlockState> keep;
        private final LongOpenHashSet seen = new LongOpenHashSet();
        private final ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        private final List<BlockPos> outline = new ArrayList<>();

        private int matched;
        private int kept;
        private boolean done;

        public NormalScan(Level level, BlockPos origin, BlockState originState, XocConfig cfg,
                          int limit, boolean sameFamily, boolean plantMode, int outlineLimit,
                          BiPredicate<BlockPos, BlockState> keep)
        {
            this.states = new States(level);
            this.offsets = cfg.normalDiagonal ? NEIGHBOURS_26 : NEIGHBOURS_6;
            this.matcher = new BlockMatcher(originState, cfg, ChainMode.NORMAL, sameFamily, plantMode);
            this.limit = Math.max(1, limit);
            this.outlineLimit = Math.max(0, outlineLimit);
            this.wide = cfg.wideGrass && PlantParts.isGrassLike(originState);
            this.keep = keep;
            this.seen.add(origin.asLong());

            for (int[] offset : this.offsets)
            {
                BlockPos next = origin.offset(offset[0], offset[1], offset[2]);

                if (this.seen.add(next.asLong()))
                {
                    this.queue.add(next);
                }
            }
        }

        public boolean isDone()
        {
            return this.done;
        }

        public int total()
        {
            return this.kept;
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

            while (!this.queue.isEmpty() && this.matched < this.limit)
            {
                if ((++checked & 255) == 0 && System.nanoTime() > deadlineNanos)
                {
                    return false;
                }

                BlockPos pos = this.queue.poll();
                BlockState state = this.states.at(pos);

                if (state == null || !this.matcher.test(state))
                {
                    continue;
                }

                this.matched++;

                if (this.keep == null || this.keep.test(pos, state))
                {
                    this.kept++;

                    if (this.outlineLimit <= 0 || this.outline.size() < this.outlineLimit)
                    {
                        this.outline.add(pos);
                    }
                }

                for (int[] offset : this.offsets)
                {
                    BlockPos next = pos.offset(offset[0], offset[1], offset[2]);

                    if (this.seen.add(next.asLong()))
                    {
                        this.queue.add(next);
                    }
                }

                if (this.wide)
                {
                    enqueueAcrossGaps(this.states, pos, this.offsets, this.matcher, this.seen, this.queue);
                }
            }

            this.done = true;
            return true;
        }
    }
}
