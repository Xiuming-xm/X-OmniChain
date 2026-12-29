package com.xiuming.xomnichain.chain;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

public final class FluidOps
{

    private static final Set<Block> AQUATIC = Set.of(
            Blocks.SEAGRASS, Blocks.TALL_SEAGRASS,
            Blocks.KELP, Blocks.KELP_PLANT);

    private static final int[][] NEIGHBOURS = {
            {0, 1, 0}, {0, -1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}
    };

    private static final int MAX_SETTLE = 262144;

    public static final int SILENT_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private FluidOps()
    {
    }

    public static boolean sameFluid(Fluid a, Fluid b)
    {
        return source(a).isSame(source(b));
    }

    public static Fluid source(Fluid fluid)
    {
        return fluid instanceof FlowingFluid flowing ? flowing.getSource() : fluid;
    }

    public static boolean clear(ServerLevel level, BlockPos pos, Fluid target)
    {
        BlockState state = level.getBlockState(pos);
        FluidState fluid = state.getFluidState();

        if (fluid.isEmpty() || !sameFluid(fluid.getType(), target))
        {
            return false;
        }

        if (state.getBlock() instanceof LiquidBlock)
        {
            return level.setBlock(pos, Blocks.AIR.defaultBlockState(), SILENT_FLAGS);
        }

        if (state.hasProperty(BlockStateProperties.WATERLOGGED)
                && state.getValue(BlockStateProperties.WATERLOGGED))
        {
            return level.setBlock(pos,
                    state.setValue(BlockStateProperties.WATERLOGGED, false), SILENT_FLAGS);
        }

        if (isAquatic(state))
        {
            return level.setBlock(pos, Blocks.AIR.defaultBlockState(), SILENT_FLAGS);
        }

        return false;
    }

    public static void settle(ServerLevel level, Fluid target, LongSet removed)
    {
        if (removed.isEmpty())
        {
            return;
        }

        LongOpenHashSet visited = new LongOpenHashSet();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        List<BlockPos> flowing = new ArrayList<>();

        outer:
        for (long packed : removed)
        {
            BlockPos origin = BlockPos.of(packed);

            for (int[] offset : NEIGHBOURS)
            {
                BlockPos seed = origin.offset(offset[0], offset[1], offset[2]);

                if (!level.isLoaded(seed) || visited.contains(seed.asLong()))
                {
                    continue;
                }

                queue.clear();
                flowing.clear();
                queue.add(seed);
                boolean supported = false;
                int scanned = 0;

                while (!queue.isEmpty() && scanned < MAX_SETTLE)
                {
                    BlockPos pos = queue.poll();

                    if (!visited.add(pos.asLong()))
                    {
                        continue;
                    }

                    scanned++;
                    FluidState fluid = level.getBlockState(pos).getFluidState();

                    if (fluid.isEmpty() || !sameFluid(fluid.getType(), target))
                    {
                        continue;
                    }

                    if (fluid.isSource())
                    {
                        supported = true;
                    }
                    else
                    {
                        flowing.add(pos.immutable());
                    }

                    for (int[] step : NEIGHBOURS)
                    {
                        BlockPos next = pos.offset(step[0], step[1], step[2]);

                        if (level.isLoaded(next) && !visited.contains(next.asLong()))
                        {
                            queue.add(next);
                        }
                    }
                }

                if (scanned >= MAX_SETTLE)
                {
                    break outer;
                }

                if (!supported)
                {
                    for (BlockPos pos : flowing)
                    {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), SILENT_FLAGS);
                    }
                }
            }
        }
    }

    private static boolean isAquatic(BlockState state)
    {
        return AQUATIC.contains(state.getBlock()) || state.getBlock() instanceof BushBlock;
    }
}
