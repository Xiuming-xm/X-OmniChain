package com.xiuming.xomnichain.chain;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class PlantParts
{

    private static final Map<Block, Block> PARTNER = Map.of(
            Blocks.CHORUS_PLANT, Blocks.CHORUS_FLOWER,
            Blocks.CHORUS_FLOWER, Blocks.CHORUS_PLANT);

    private static final Set<Block> GROWS_UP = Set.of(
            Blocks.SUGAR_CANE, Blocks.CACTUS,
            Blocks.BAMBOO, Blocks.BAMBOO_SAPLING,
            Blocks.KELP, Blocks.KELP_PLANT,
            Blocks.CHORUS_PLANT, Blocks.CHORUS_FLOWER);

    private static final Set<Block> GROWS_DOWN = Set.of(
            Blocks.TWISTING_VINES, Blocks.TWISTING_VINES_PLANT,
            Blocks.WEEPING_VINES, Blocks.WEEPING_VINES_PLANT,
            Blocks.CAVE_VINES, Blocks.CAVE_VINES_PLANT);

    private PlantParts()
    {
    }

    public static boolean isGrassLike(BlockState state)
    {
        return state.getBlock() instanceof BushBlock
                && PlantProbe.isPassable(state)
                && !PlantProbe.hasAge(state)
                && !isColumn(state);
    }

    public static boolean isCane(BlockState state)
    {
        return state.is(Blocks.SUGAR_CANE);
    }

    public static boolean isBottom(Level level, BlockPos pos, BlockState state)
    {
        return level.getBlockState(pos.below()).getBlock() != state.getBlock();
    }

    public static boolean isChorus(BlockState state)
    {
        return state.is(Blocks.CHORUS_PLANT) || state.is(Blocks.CHORUS_FLOWER);
    }

    public static void sortChorus(Level level, List<BlockPos> targets)
    {
        if (targets.size() < 2)
        {
            return;
        }

        LongOpenHashSet members = new LongOpenHashSet(targets.size());

        for (BlockPos pos : targets)
        {
            members.add(pos.asLong());
        }

        Long2IntOpenHashMap depth = new Long2IntOpenHashMap(targets.size());
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();

        for (BlockPos pos : targets)
        {

            BlockState below = level.getBlockState(pos.below());

            if (!isChorus(below) && !below.isAir())
            {
                depth.put(pos.asLong(), 0);
                queue.add(pos);
            }
        }

        while (!queue.isEmpty())
        {
            BlockPos pos = queue.poll();
            int next = depth.get(pos.asLong()) + 1;

            for (Direction direction : Direction.values())
            {
                BlockPos neighbour = pos.relative(direction);

                if (members.contains(neighbour.asLong()) && !depth.containsKey(neighbour.asLong()))
                {
                    depth.put(neighbour.asLong(), next);
                    queue.add(neighbour);
                }
            }
        }

        if (depth.isEmpty())
        {
            return;
        }

        targets.sort(Comparator.comparingInt((BlockPos pos) -> depth.getOrDefault(pos.asLong(), 0)).reversed());
    }

    public static boolean samePlant(Block origin, Block other)
    {
        if (origin == other)
        {
            return false;
        }

        Block paired = PARTNER.get(origin);

        if (paired != null && paired == other)
        {
            return true;
        }

        String originId = idOf(origin);
        String otherId = idOf(other);

        if (originId.isEmpty() || otherId.isEmpty())
        {
            return false;
        }

        return BlockFamily.of(other).equals(originId) || BlockFamily.of(origin).equals(otherId);
    }

    public static boolean growsUpward(BlockState state)
    {
        Block block = state.getBlock();

        return GROWS_UP.contains(block)
                || (PlantProbe.isPlant(state) && !GROWS_DOWN.contains(block));
    }

    public static boolean growsDownward(BlockState state)
    {
        return GROWS_DOWN.contains(state.getBlock());
    }

    public static boolean isColumnPart(Block block)
    {
        return GROWS_UP.contains(block) || GROWS_DOWN.contains(block);
    }

    public static boolean isColumn(BlockState state)
    {
        return isColumnPart(state.getBlock());
    }

    private static String idOf(Block block)
    {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);

        return id == null ? "" : id.toString();
    }
}
