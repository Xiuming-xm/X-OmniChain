package com.xiuming.xomnichain.chain;

import java.util.List;
import java.util.Set;

import com.xiuming.xomnichain.XOmniChain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class RightClickOps
{

    private static long lastPlantReport;

    private RightClickOps()
    {
    }

    public static boolean useOn(ServerPlayer player, BlockPos pos, BlockHitResult hit, List<ItemStack> sink,
                                Item refillItem, Set<Block> noReplant)
    {
        ServerLevel level = player.level();
        BlockState before = level.getBlockState(pos);

        if (before.isAir())
        {
            return false;
        }

        if (before.getMenuProvider(level, pos) != null)
        {
            return false;
        }

        ItemStack stack = player.getMainHandItem();

        if (stack.isEmpty() && refillItem != null && refillItem != net.minecraft.world.item.Items.AIR)
        {
            stack = swapIn(player, refillItem);
        }

        boolean planting = isPlantable(stack);

        if (planting)
        {
            if (!CropOps.isFreeAbove(level, pos))
            {

                return false;
            }

            hit = topFace(pos);
        }
        else if (hit == null)
        {

            hit = topFace(pos);
        }

        boolean ripe = CropOps.isRipe(before);

        boolean holdsBlock = stack.getItem() instanceof BlockItem && !planting;

        boolean acted = false;

        boolean ownHarvest = ripe && CropOps.isCrop(before)
                && com.xiuming.xomnichain.compat.RightClickHarvestCompat.isLoaded();

        if (ownHarvest)
        {
            CropOps.Harvest harvest = CropOps.harvest(player, pos, before, sink, noReplant);

            acted = harvest == CropOps.Harvest.DONE || harvest == CropOps.Harvest.CUT_NO_SEED;
        }
        else
        {
            if (!stack.isEmpty() && !holdsBlock)
            {

                DropCapture.begin(player);

                try
                {
                    InteractionResult result = player.gameMode.useItemOn(player, level, stack,
                            InteractionHand.MAIN_HAND, hit.withPosition(pos));

                    acted = result != null && result.consumesAction();
                }
                finally
                {
                    sink.addAll(DropCapture.end());
                }
            }

            if (!acted)
            {

                CropOps.Harvest harvest = CropOps.harvest(player, pos, before, sink, noReplant);

                acted = harvest == CropOps.Harvest.DONE || harvest == CropOps.Harvest.CUT_NO_SEED;

                if (!acted && planting && CropOps.isSoil(before))
                {
                    reportPlantRefused(pos, before, level.getBlockState(pos), stack);
                }
            }
        }

        if (!acted && !level.getBlockState(pos).equals(before))
        {
            acted = true;
        }

        if (ripe && !noReplant.contains(before.getBlock()) && level.getBlockState(pos).isAir())
        {
            acted |= CropOps.replant(player, pos, before, sink);
        }

        sync(player, pos, before);

        return acted;
    }

    private static BlockHitResult topFace(BlockPos pos)
    {
        return new BlockHitResult(Vec3.atBottomCenterOf(pos.above()), Direction.UP, pos, false);
    }

    private static void sync(ServerPlayer player, BlockPos pos, BlockState before)
    {
        ServerLevel level = player.level();
        BlockState after = level.getBlockState(pos);

        if (after == before)
        {
            return;
        }

        level.sendBlockUpdated(pos, before, after, Block.UPDATE_CLIENTS);

        if (player.connection != null)
        {
            player.connection.send(new ClientboundBlockUpdatePacket(pos, after));
        }
    }

    public static boolean isHarvestable(BlockState state)
    {
        return CropOps.isRipe(state);
    }

    private static boolean isPlantable(ItemStack stack)
    {
        return CropOps.isSeedItem(stack);
    }

    public static boolean hasSeed(ServerPlayer player, Item item)
    {
        if (item == null || item == net.minecraft.world.item.Items.AIR)
        {
            return true;
        }

        ItemStack held = player.getMainHandItem();

        if (!held.isEmpty() && held.getItem() == item)
        {
            return true;
        }

        var inventory = player.getInventory();

        for (int slot = 0; slot < inventory.getContainerSize(); slot++)
        {
            ItemStack stack = inventory.getItem(slot);

            if (!stack.isEmpty() && stack.getItem() == item)
            {
                return true;
            }
        }

        return false;
    }

    private static void reportPlantRefused(BlockPos pos, BlockState before, BlockState after, ItemStack stack)
    {
        long now = System.currentTimeMillis();

        if (now - lastPlantReport < 2000L)
        {
            return;
        }

        lastPlantReport = now;

        XOmniChain.LOGGER.warn("[chain] plant refused: pos={} before={} after={} item={} count={}",
                pos,
                BuiltInRegistries.BLOCK.getKey(before.getBlock()),
                BuiltInRegistries.BLOCK.getKey(after.getBlock()),
                BuiltInRegistries.ITEM.getKey(stack.getItem()),
                stack.getCount());
    }

    public static ItemStack swapIn(ServerPlayer player, Item item)
    {
        var inventory = player.getInventory();

        for (int slot = 0; slot < inventory.getContainerSize(); slot++)
        {
            if (slot == inventory.getSelectedSlot())
            {
                continue;
            }

            ItemStack stack = inventory.getItem(slot);

            if (!stack.isEmpty() && stack.getItem() == item)
            {
                inventory.setItem(slot, ItemStack.EMPTY);
                inventory.setItem(inventory.getSelectedSlot(), stack);

                return stack;
            }
        }

        return ItemStack.EMPTY;
    }
}
