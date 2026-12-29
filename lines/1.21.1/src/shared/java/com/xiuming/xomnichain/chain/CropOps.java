package com.xiuming.xomnichain.chain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.xiuming.xomnichain.XOmniChain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

public final class CropOps
{

    private static long lastSeedReport;

    private CropOps()
    {
    }

    public static boolean isCrop(BlockState state)
    {
        Block block = state.getBlock();

        if (block instanceof CropBlock || block instanceof NetherWartBlock
                || block instanceof CocoaBlock)
        {
            return true;
        }

        return seedBlocks().containsKey(block)
                && !(block instanceof StemBlock)
                && !(block instanceof SaplingBlock)
                && !(block instanceof SweetBerryBushBlock)
                && ageProperty(state) != null;
    }

    private static volatile Map<Block, Item> SEED_BLOCKS;

    private static Map<Block, Item> seedBlocks()
    {
        Map<Block, Item> map = SEED_BLOCKS;

        if (map != null)
        {
            return map;
        }

        map = new HashMap<>();

        for (Item item : BuiltInRegistries.ITEM)
        {
            if (item instanceof ItemNameBlockItem seeds)
            {
                map.putIfAbsent(seeds.getBlock(), item);
            }
        }

        SEED_BLOCKS = map;

        return map;
    }

    private static IntegerProperty ageProperty(BlockState state)
    {
        for (Property<?> property : state.getProperties())
        {
            if (property instanceof IntegerProperty age
                    && (property.getName().equals("age") || property.getName().equals("growth")))
            {
                return age;
            }
        }

        return null;
    }

    public static boolean isRipe(BlockState state)
    {
        Block block = state.getBlock();

        if (block instanceof CropBlock crop)
        {
            return crop.isMaxAge(state);
        }

        if (block instanceof NetherWartBlock)
        {
            return state.getValue(NetherWartBlock.AGE) >= 3;
        }

        if (block instanceof CocoaBlock)
        {
            return state.getValue(CocoaBlock.AGE) >= 2;
        }

        IntegerProperty age = ageProperty(state);

        if (age != null && isCrop(state))
        {
            return state.getValue(age) >= java.util.Collections.max(age.getPossibleValues());
        }

        return false;
    }

    public static boolean isSoil(BlockState state)
    {
        Block block = state.getBlock();

        if (block instanceof FarmBlock
                || state.is(BlockTags.DIRT)
                || state.is(BlockTags.SAND)
                || block == Blocks.SOUL_SAND
                || block == Blocks.SOUL_SOIL)
        {
            return true;
        }

        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);

        if (id == null)
        {
            return false;
        }

        String path = id.getPath();

        return path.contains("farmland") || path.contains("soil") || path.contains("dirt");
    }

    public static boolean isFreeAbove(Level level, BlockPos pos)
    {
        BlockState above = level.getBlockState(pos.above());

        return above.isAir() || above.canBeReplaced();
    }

    public static BlockState seedling(BlockState state)
    {
        Block block = state.getBlock();

        if (block instanceof CropBlock crop)
        {
            return crop.getStateForAge(0);
        }

        if (block instanceof NetherWartBlock)
        {
            return state.setValue(NetherWartBlock.AGE, 0);
        }

        if (block instanceof CocoaBlock)
        {
            return state.setValue(CocoaBlock.AGE, 0);
        }

        IntegerProperty age = ageProperty(state);

        if (age != null && isCrop(state))
        {
            return state.setValue(age, java.util.Collections.min(age.getPossibleValues()));
        }

        return null;
    }

    public enum Harvest
    {

        DONE,

        NOT_RIPE,

        CUT_NO_SEED,

        REFUSED
    }

    public static Harvest harvest(ServerPlayer player, BlockPos pos, BlockState state,
                                  List<ItemStack> sink, Set<Block> noReplant)
    {
        if (!isRipe(state))
        {
            return Harvest.NOT_RIPE;
        }

        if (noReplant.contains(state.getBlock()))
        {
            return Harvest.REFUSED;
        }

        ServerLevel level = player.serverLevel();
        boolean broken;
        List<ItemStack> drops;

        DropCapture.begin(player);

        try
        {
            broken = player.gameMode.destroyBlock(pos);
        }
        finally
        {
            drops = new ArrayList<>(DropCapture.end());
        }

        if (!broken)
        {
            return Harvest.REFUSED;
        }

        if (!level.getBlockState(pos).isAir())
        {
            sink.addAll(drops);

            return Harvest.DONE;
        }

        if (!replant(player, pos, state, drops))
        {

            if (level.getBlockState(pos).isAir())
            {
                level.setBlock(pos, state, Block.UPDATE_ALL);
                sync(player, pos);

                XOmniChain.LOGGER.warn("[chain] no seed to replant {} at {}, crop restored",
                        state.getBlock(), pos);
            }

            noReplant.add(state.getBlock());

            return Harvest.CUT_NO_SEED;
        }

        sink.addAll(drops);

        return Harvest.DONE;
    }

    public static Block plantedBlock(ItemStack stack)
    {
        if (stack.getItem() instanceof ItemNameBlockItem seeds)
        {
            return seeds.getBlock();
        }

        if (stack.getItem() instanceof BlockItem item)
        {
            return item.getBlock();
        }

        return null;
    }

    public static boolean isSeedItem(ItemStack stack)
    {
        if (stack.isEmpty())
        {
            return false;
        }

        if (stack.getItem() instanceof ItemNameBlockItem)
        {
            return true;
        }

        Block planted = plantedBlock(stack);

        if (planted instanceof CropBlock || planted instanceof NetherWartBlock
                || planted instanceof CocoaBlock || planted instanceof StemBlock
                || planted instanceof SaplingBlock)
        {
            return true;
        }

        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());

        if (id == null)
        {
            return false;
        }

        String path = id.getPath();

        return path.contains("seed") || path.contains("spore") || path.contains("pod")
                || path.contains("seedling") || path.contains("kernel") || path.contains("sapling");
    }

    private static void sync(ServerPlayer player, BlockPos pos)
    {
        ServerLevel level = player.serverLevel();
        BlockState after = level.getBlockState(pos);
        level.sendBlockUpdated(pos, after, after, Block.UPDATE_CLIENTS);

        if (player.connection != null)
        {
            player.connection.send(
                    new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(pos, after));
        }
    }

    public static boolean replant(ServerPlayer player, BlockPos pos, BlockState state, List<ItemStack> sink)
    {
        BlockState replanted = seedling(state);

        if (replanted == null)
        {
            return false;
        }

        ServerLevel level = player.serverLevel();

        if (!level.getBlockState(pos).isAir())
        {
            return false;
        }

        ItemStack seed = findSeed(level, pos, state, sink, player);

        if (seed == null)
        {
            reportMissingSeed(state.getBlock(), sink);

            return false;
        }

        seed.shrink(1);
        level.setBlock(pos, replanted, Block.UPDATE_ALL);
        sync(player, pos);

        return true;
    }

    public static ItemStack findSeed(ServerLevel level, BlockPos pos, BlockState state,
                                     List<ItemStack> drops, ServerPlayer player)
    {
        Block crop = state.getBlock();
        ItemStack template = crop.getCloneItemStack(level, pos, state);
        Item item = template.isEmpty() ? null : template.getItem();

        if (item != null)
        {
            ItemStack found = find(drops, item);

            if (found == null)
            {
                found = find(player.getInventory().items, item);
            }

            if (found != null)
            {
                return found;
            }
        }

        ItemStack found = findPlanting(drops, crop);

        if (found == null)
        {
            found = findPlanting(player.getInventory().items, crop);
        }

        return found;
    }

    private static ItemStack find(List<ItemStack> stacks, Item item)
    {
        for (ItemStack stack : stacks)
        {
            if (!stack.isEmpty() && stack.getItem() == item)
            {
                return stack;
            }
        }

        return null;
    }

    private static ItemStack findPlanting(List<ItemStack> stacks, Block crop)
    {
        for (ItemStack stack : stacks)
        {
            if (stack.isEmpty())
            {
                continue;
            }

            Item item = stack.getItem();

            if (item instanceof net.minecraft.world.item.ItemNameBlockItem seeds && seeds.getBlock() == crop)
            {
                return stack;
            }

            if (item instanceof net.minecraft.world.item.BlockItem block && block.getBlock() == crop)
            {
                return stack;
            }
        }

        return null;
    }

    private static void reportMissingSeed(Block block, List<ItemStack> drops)
    {
        long now = System.currentTimeMillis();

        if (now - lastSeedReport < 1000L)
        {
            return;
        }

        lastSeedReport = now;

        if (drops.isEmpty())
        {

            XOmniChain.LOGGER.warn("[chain] harvested {} but captured no drops at all; "
                            + "drop capture is not working, items are spawning in the world",
                    BuiltInRegistries.BLOCK.getKey(block));

            return;
        }

        StringBuilder dropped = new StringBuilder();

        for (ItemStack stack : drops)
        {
            if (dropped.length() > 0)
            {
                dropped.append(", ");
            }

            dropped.append(BuiltInRegistries.ITEM.getKey(stack.getItem()))
                    .append('x')
                    .append(stack.getCount());
        }

        XOmniChain.LOGGER.warn("[chain] harvested {} but found no seed to replant with; drops=[{}]",
                BuiltInRegistries.BLOCK.getKey(block), dropped);
    }
}
