package com.xiuming.xomnichain.chain;

import com.xiuming.xomnichain.XOmniChain;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import com.xiuming.xomnichain.platform.XocPlatform;

public final class ForcedBreak
{
    private static boolean warned;

    private ForcedBreak()
    {
    }

    public static boolean run(ServerPlayer player, BlockPos pos, BlockState state)
    {
        ServerLevel level = player.serverLevel();
        Block block = state.getBlock();
        BlockEntity entity = level.getBlockEntity(pos);

        if (block instanceof net.minecraft.world.level.block.GameMasterBlock
                && !player.canUseGameMasterBlocks())
        {
            return false;
        }

        if (player.blockActionRestricted(level, pos, player.gameMode.getGameModeForPlayer()))
        {
            return false;
        }

        if (player.isCreative())
        {

            level.removeBlock(pos, false);

            return true;
        }

        if (!warned)
        {
            warned = true;
            XOmniChain.LOGGER.warn("[chain] forced break at {} ({}) - bypassed a BlockEvent.BreakEvent cancel",
                    pos.toShortString(), state.getBlock());
        }

        block.playerWillDestroy(level, pos, state, player);
        BlockState afterWill = state;
        ItemStack held = player.getMainHandItem();
        ItemStack before = held.copy();
        boolean canHarvest = XocPlatform.canHarvestBlock(level, pos, afterWill, player);

        held.mineBlock(level, afterWill, pos, player);

        boolean removed = XocPlatform.onDestroyedByPlayer(level, pos, afterWill, player, canHarvest, level.getFluidState(pos));

        if (removed)
        {
            block.destroy(level, pos, afterWill);
        }

        if (canHarvest && removed)
        {
            block.playerDestroy(level, player, pos, afterWill, entity, before);
        }

        if (player.getMainHandItem().isEmpty() && !before.isEmpty())
        {
            XocPlatform.playerDestroyItem(player, before, InteractionHand.MAIN_HAND);
        }

        return removed;
    }
}
