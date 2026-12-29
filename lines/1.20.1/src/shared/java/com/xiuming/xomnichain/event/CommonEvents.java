package com.xiuming.xomnichain.event;

import com.xiuming.xomnichain.platform.XocPlatform;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.chain.BlockOps;
import com.xiuming.xomnichain.chain.ChainAction;
import com.xiuming.xomnichain.chain.ChainBenchmark;
import com.xiuming.xomnichain.chain.ChainEngine;
import com.xiuming.xomnichain.chain.ChainMode;
import com.xiuming.xomnichain.chain.ChunkForcer;
import com.xiuming.xomnichain.chain.CropOps;
import com.xiuming.xomnichain.chain.DropCapture;
import com.xiuming.xomnichain.chain.FillFluidJob;
import com.xiuming.xomnichain.chain.FillJob;
import com.xiuming.xomnichain.chain.LeafDrops;
import com.xiuming.xomnichain.chain.LeafSweep;
import com.xiuming.xomnichain.chain.PlantParts;
import com.xiuming.xomnichain.chain.UseKind;
import com.xiuming.xomnichain.compat.FtbTeamsCompat;
import com.xiuming.xomnichain.compat.backpack.BackpackBridge;
import com.xiuming.xomnichain.item.ChainToolItem;
import com.xiuming.xomnichain.config.ServerConfigStore;
import com.xiuming.xomnichain.config.XocConfig;
import com.xiuming.xomnichain.container.BoundContainers;
import com.xiuming.xomnichain.container.BoundFluid;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import com.xiuming.xomnichain.net.XocNet;
import net.minecraft.server.MinecraftServer;

public final class CommonEvents
{

    private static final double FLUID_REACH = 6.0D;

    private CommonEvents()
    {
    }

    public static void onServerStarting(MinecraftServer server)
    {
        ServerConfigStore.load(server);

        FtbTeamsCompat.repairServerCodecs();
    }

    public static void onServerStopping(MinecraftServer server)
    {
        ServerConfigStore.save(server);
    }

    public static void onServerTick(MinecraftServer server)
    {
        ChainEngine.tick(server);
        ChainBenchmark.tick(server);

        DropCapture.flushStale();

        LeafDrops.tick(server);
        LeafSweep.tick(server);
        FillJob.tick(server);
        FillFluidJob.tick(server);

    }

    public static boolean onBlockBreak(ServerPlayer player, BlockPos pos, BlockState state, boolean canceled)
    {
        if (canceled)
        {
            return false;
        }

        if (!ChainEngine.isBreaking(player) && BoundContainers.hasBindings(player)
                && BoundContainers.isBound(player, pos))
        {
            BoundContainers.unbind(player, pos);
            BoundContainers.sync(player);
            player.displayClientMessage(Component.translatable("xomnichain.message.unbound_broken",
                    pos.getX(), pos.getY(), pos.getZ()), true);
        }

        if (ChainEngine.isBreaking(player))
        {
            return false;
        }

        XocConfig config = ServerConfigStore.get(player);
        boolean held = KeyState.isChainHeld(player);

        if (config.mode == ChainMode.BIND || !held)
        {

            if (config.mode == ChainMode.BIND && held)
            {
                XOmniChain.LOGGER.info("[chain] break skipped: bind mode does not mine, block={}",
                        state.getBlock());
            }

            return false;
        }

        if (XOmniChain.TRACE)
        {
            XOmniChain.LOGGER.info("[chain] break: mode={} held={} pos={} block={} sneak={}",
                    config.mode, held, pos, state.getBlock(),
                    player.isShiftKeyDown());
        }

        PreClick harvestBreak = PRE_CLICK.get(player.getUUID());

        if (harvestBreak != null && harvestBreak.pos().equals(pos)
                && harvestBreak.tick() == player.serverLevel().getGameTime()
                && CropOps.isCrop(state))
        {
            XOmniChain.LOGGER.info("[chain] break skipped: right click harvest of {} at {}",
                    state.getBlock(), pos);

            return false;
        }

        boolean accepted = ChainEngine.requestStart(player, pos, state,
                ChainAction.BREAK, null);

        if (!accepted && !player.isCreative()
                && config.requireCorrectTool && !config.bypassToolCheck.matches(state)
                && BlockOps.isMustBreak(state, config)
                && !XocPlatform.canHarvestBlock(player.serverLevel(), pos, state, player)
                && !ChainEngine.isBusy(player))
        {
            ChainEngine.hintNoDrops(player, state);

            return true;
        }

        if (config.mode == ChainMode.NORMAL && PlantParts.isColumn(state)
                && (accepted || ChainEngine.isQueued(player, pos)))
        {
            return true;
        }

        return false;
    }

    public static void onExplosion(ServerLevel level, List<BlockPos> affected)
    {
        if (level == null || affected == null || affected.isEmpty())
        {
            return;
        }

        for (ServerPlayer player : level.players())
        {
            List<BlockPos> bound = BoundContainers.get(player);
            boolean changed = false;

            for (BlockPos pos : bound)
            {
                if (affected.contains(pos))
                {
                    BoundContainers.unbind(player, pos);
                    changed = true;
                }
            }

            if (changed)
            {
                BoundContainers.sync(player);
            }
        }
    }

    private static final Map<UUID, PreClick> PRE_CLICK = new HashMap<>();

    private record PreClick(BlockPos pos, BlockState state, long tick)
    {
    }

    public static void onRightClickBlockSnapshot(UseContext.Block ctx)
    {
        if (!(ctx.entity() instanceof ServerPlayer player) || ctx.hand() != InteractionHand.MAIN_HAND)
        {
            return;
        }

        PRE_CLICK.put(player.getUUID(), new PreClick(ctx.pos(),
                player.serverLevel().getBlockState(ctx.pos()),
                player.serverLevel().getGameTime()));
    }

    public static boolean onRightClickBlockBackpack(UseContext.Block ctx)
    {
        if (ctx.hand() != InteractionHand.MAIN_HAND
                || !ctx.entity().isSecondaryUseActive())
        {
            return false;
        }

        ItemStack held = ctx.entity().getMainHandItem();

        if (!(held.getItem() instanceof ChainToolItem)
                || !BackpackBridge.isBackpack(ctx.entity().level(), ctx.pos()))
        {
            return false;
        }

        ctx.setCanceled(true);
        ctx.setCancellationResult(InteractionResult.SUCCESS);

        if (ctx.entity() instanceof ServerPlayer player)
        {
            ChainToolItem.bindBackpack(player, ctx.pos(), held);
        }

        return true;
    }

    public static boolean onRightClickBlockPreempt(UseContext.Block ctx)
    {
        if (!(ctx.entity() instanceof ServerPlayer player)
                || ctx.hand() != InteractionHand.MAIN_HAND)
        {
            return false;
        }

        XocConfig config = ServerConfigStore.get(player);

        if (config.mode != ChainMode.NORMAL || !KeyState.isChainHeld(player)
                || ChainEngine.isBreaking(player))
        {
            return false;
        }

        BlockState state = player.serverLevel().getBlockState(ctx.pos());
        UseKind kind = UseKind.classify(player.getMainHandItem(), state, player.serverLevel(),
                ctx.pos());

        if (kind != UseKind.HARVEST || !config.allows(kind))
        {
            return false;
        }

        ctx.setCanceled(true);
        ctx.setCancellationResult(InteractionResult.SUCCESS);

        XOmniChain.LOGGER.info("[chain] preempt crop click: item={} block={} pos={}",
                player.getMainHandItem().getItem(), state.getBlock(), ctx.pos());

        ChainEngine.requestStart(player, ctx.pos(), state, ChainAction.USE, ctx.hitVec());

        return true;
    }

    public static void onRightClickBlock(UseContext.Block ctx)
    {
        if (!(ctx.entity() instanceof ServerPlayer player) || ctx.hand() != InteractionHand.MAIN_HAND)
        {
            return;
        }

        XocConfig config = ServerConfigStore.get(player);

        if (player.getMainHandItem().getItem() instanceof ChainToolItem
                && player.isSecondaryUseActive()
                && BackpackBridge.isBackpack(player.serverLevel(), ctx.pos()))
        {
            return;
        }

        if (config.mode == ChainMode.BIND)
        {
            if (KeyState.isBindHeld(player) && toggleBinding(player, ctx.pos()))
            {
                ctx.setCanceled(true);
            }

            return;
        }

        if (!KeyState.isChainHeld(player) || ChainEngine.isBreaking(player))
        {
            return;
        }

        BlockState state = player.serverLevel().getBlockState(ctx.pos());

        PreClick pre = PRE_CLICK.get(player.getUUID());

        if (pre != null && pre.pos().equals(ctx.pos()))
        {
            state = pre.state();
        }

        XOmniChain.LOGGER.info("[chain] rclick: mode={} item={} block={} kind={} canceled={} result={}",
                config.mode, player.getMainHandItem().getItem(), state.getBlock(),
                UseKind.classify(player.getMainHandItem(), state, player.serverLevel(), ctx.pos()),
                ctx.isCanceled(), ctx.cancellationResult());

        if (config.mode == ChainMode.NORMAL && player.getMainHandItem().is(Items.BUCKET))
        {
            BlockPos fluidPos = aimedFluid(player);

            if (fluidPos != null)
            {
                ctx.setCanceled(true);
                ctx.setCancellationResult(InteractionResult.SUCCESS);

                player.inventoryMenu.sendAllDataToRemote();

                FillJob.start(player, fluidPos);

                return;
            }
        }

        Fluid poured = FillFluidJob.bucketFluid(player.getMainHandItem());

        if (config.mode == ChainMode.NORMAL && poured != null)
        {
            BlockPos place = FillFluidJob.pourOrigin(player.serverLevel(), ctx.pos(),
                    ctx.hitVec().getDirection(), poured);

            if (FillFluidJob.start(player, place, poured))
            {
                ctx.setCanceled(true);
                ctx.setCancellationResult(InteractionResult.SUCCESS);
                player.inventoryMenu.sendAllDataToRemote();

                return;
            }
        }

        if (config.mode == ChainMode.BLAST && isBucket(player.getMainHandItem()))
        {
            BlockPos fluidPos = aimedFluid(player);

            if (fluidPos == null)
            {

                return;
            }

            ctx.setCanceled(true);
            ctx.setCancellationResult(InteractionResult.SUCCESS);
            player.inventoryMenu.sendAllDataToRemote();

            ChainEngine.requestStart(player, fluidPos,
                    player.serverLevel().getBlockState(fluidPos), ChainAction.CLEAR_FLUID,
                    ctx.hitVec());

            return;
        }

        UseKind actionKind = UseKind.classify(player.getMainHandItem(), state,
                player.serverLevel(), ctx.pos());

        if (ctx.isCanceled() && !CropOps.isCrop(state))
        {
            InteractionResult claimed = ctx.cancellationResult();

            boolean completed = claimed != null && claimed.consumesAction();
            boolean ourAction = actionKind != UseKind.BREAK && actionKind != UseKind.INTERACT
                    && config.allows(actionKind);

            if (!completed || !ourAction)
            {
                return;
            }
        }

        if (!config.chainInteractAll
                && (actionKind == UseKind.BREAK || actionKind == UseKind.INTERACT
                        || !config.allows(actionKind)))
        {
            return;
        }

        ChainEngine.requestStart(player, ctx.pos(), state, ChainAction.USE, ctx.hitVec());
    }

    public static void onRightClickItem(UseContext.Item ctx)
    {
        if (!(ctx.entity() instanceof ServerPlayer player)
                || ctx.hand() != InteractionHand.MAIN_HAND)
        {
            return;
        }

        XocConfig config = ServerConfigStore.get(player);

        if (!isBucket(player.getMainHandItem()) || !KeyState.isChainHeld(player)
                || ChainEngine.isBreaking(player))
        {
            return;
        }

        if (config.mode == ChainMode.NORMAL && FillFluidJob.bucketFluid(player.getMainHandItem()) != null)
        {
            if (FillFluidJob.startedRecently(player))
            {
                ctx.setCanceled(true);
                ctx.setCancellationResult(InteractionResult.SUCCESS);
                player.inventoryMenu.sendAllDataToRemote();
            }

            return;
        }

        boolean erase = config.mode == ChainMode.BLAST;
        boolean flush = config.mode == ChainMode.NORMAL && player.getMainHandItem().is(Items.BUCKET);

        if (!erase && !flush)
        {
            return;
        }

        BlockPos aimed = aimedFluid(player);

        if (aimed == null)
        {
            return;
        }

        ctx.setCanceled(true);
        ctx.setCancellationResult(InteractionResult.SUCCESS);
        player.inventoryMenu.sendAllDataToRemote();

        if (flush)
        {
            FillJob.start(player, aimed);

            return;
        }

        XOmniChain.LOGGER.info("[chain] fluid clear (item use): pos={}", aimed);

        ChainEngine.requestStart(player, aimed, player.serverLevel().getBlockState(aimed),
                ChainAction.CLEAR_FLUID, null);
    }

    private static BlockPos aimedFluid(ServerPlayer player)
    {
        HitResult hit = player.pick(FLUID_REACH, 1.0F, true);

        if (!(hit instanceof BlockHitResult blockHit))
        {
            return null;
        }

        BlockState state = player.serverLevel().getBlockState(blockHit.getBlockPos());

        if (!(state.getBlock() instanceof LiquidBlock) || state.getFluidState().isEmpty())
        {
            return null;
        }

        return blockHit.getBlockPos();
    }

    private static boolean isBucket(ItemStack stack)
    {
        return !stack.isEmpty() && (stack.is(Items.BUCKET) || stack.getItem() instanceof BucketItem);
    }

    private static boolean toggleBinding(ServerPlayer player, BlockPos pos)
    {
        if (BoundContainers.isBound(player, pos))
        {
            BoundContainers.unbind(player, pos);
            BoundContainers.sync(player);
            player.displayClientMessage(Component.translatable("xomnichain.message.unbound_one",
                    pos.getX(), pos.getY(), pos.getZ()), true);

            return true;
        }

        BoundContainers.BindResult result = BoundContainers.bind(player, pos);

        if (result != BoundContainers.BindResult.OK)
        {

            String key = switch (result)
            {
                case ALREADY -> "xomnichain.message.bind_already";
                case AE_USE_TOOL -> "xomnichain.message.bind_ae_use_tool";
                default -> "xomnichain.message.bind_failed";
            };

            player.displayClientMessage(Component.translatable(key), true);

            return false;
        }

        BoundContainers.sync(player);

        int members = BoundContainers.sizeOf(player, pos);

        if (members > 1)
        {
            player.displayClientMessage(Component.translatable("xomnichain.message.bound_structure",
                    members, pos.getX(), pos.getY(), pos.getZ()), true);
        }
        else
        {
            player.displayClientMessage(Component.translatable("xomnichain.message.bound",
                    pos.getX(), pos.getY(), pos.getZ()), true);
        }

        return true;
    }

    public static void onLogin(ServerPlayer player)
    {
        if (player != null)
        {
            KeyState.clear(player);
            BoundContainers.sync(player);

            String archived = ServerConfigStore.archive(player);

            if (archived != null)
            {

                XocNet.sendToPlayer(player,
                        new com.xiuming.xomnichain.net.ConfigSyncPayload(withBuild(archived)));
            }

        }
    }

    private static String withBuild(String json)
    {
        try
        {
            com.google.gson.JsonObject root =
                    new com.google.gson.JsonParser().parse(json).getAsJsonObject();
            root.addProperty("_build", XOmniChain.BUILD);

            return root.toString();
        }
        catch (RuntimeException e)
        {
            return json;
        }
    }

    public static void onChangedDimension(ServerPlayer player)
    {
        if (player != null)
        {
            BoundContainers.sync(player);
        }
    }

    public static void onLogout(ServerPlayer player)
    {
        if (player != null)
        {
            ChainEngine.abort(player);
            KeyState.clear(player);
            ChunkForcer.releaseContainers(player.getServer(), player.getUUID());
            LeafDrops.clear(player);
            LeafSweep.drop(player.getUUID());
            FillJob.cancel(player);
            FillFluidJob.cancel(player);
            ServerConfigStore.save(player.server);

            ServerConfigStore.unload(player.getUUID());
        }
    }
}
