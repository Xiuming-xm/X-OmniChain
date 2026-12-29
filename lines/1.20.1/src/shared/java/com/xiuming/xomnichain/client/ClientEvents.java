package com.xiuming.xomnichain.client;

import com.xiuming.xomnichain.platform.XocPlatform;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.chain.ChainMode;
import com.xiuming.xomnichain.chain.CropOps;
import com.xiuming.xomnichain.chain.FillFluidJob;
import com.xiuming.xomnichain.chain.PlantParts;
import com.xiuming.xomnichain.chain.PlantProbe;
import com.xiuming.xomnichain.chain.ShapeKind;
import com.xiuming.xomnichain.chain.ShapeScanner;
import com.xiuming.xomnichain.chain.ShapeSpec;
import com.xiuming.xomnichain.chain.TargetCollector;
import com.xiuming.xomnichain.chain.UseKind;
import com.xiuming.xomnichain.client.config.XocConfigManager;
import com.xiuming.xomnichain.config.XocConfig;
import com.xiuming.xomnichain.net.BindScrollPayload;
import com.xiuming.xomnichain.net.CancelChainPayload;
import com.xiuming.xomnichain.net.ChainToolScrollPayload;
import com.xiuming.xomnichain.net.KeyStatePayload;
import com.xiuming.xomnichain.net.RouteBypassPayload;
import com.xiuming.xomnichain.net.ShapePreviewQueryPayload;
import com.xiuming.xomnichain.net.UndoChainPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import com.xiuming.xomnichain.net.XocNet;

public final class ClientEvents
{

    private static int previewLimit(XocConfig config)
    {
        return Math.max(64, Math.min(config.normalMaxBlocks, 500000));
    }
    private static final int PREVIEW_LIFETIME = 4;

    private static final int NORMAL_REFRESH = 10;

    private static final int SHAPE_QUERY_INTERVAL = 10;

    private static final int RESEND_INTERVAL = 10;

    private static boolean chainHeld;
    private static int resendTimer;

    private static boolean bindHeld;

    private static boolean bypassRouteHeld;

    public static boolean bypassRouteEnabled()
    {
        return bypassRouteHeld;
    }

    private static boolean bypassRoutePressed;

    private static boolean cancelHeld;

    private static boolean undoHeld;

    private static boolean configPushed;

    private static int ticks;

    private static boolean awaitingSync;

    private static int joinTick;

    private static ShapeKey shapeKey;

    private static int shapeQueryTick;

    private static NormalKey normalKey;
    private static long normalBuiltAt;
    private static TargetCollector.NormalScan normalScan;
    private static long normalPublishAt;
    private static FillFluidJob.CavityScan cavityScan;
    private static long cavityPublishAt;

    private record NormalKey(BlockPos pos, Direction face, XocConfig config, Item tool,
                             boolean sameFamily, boolean harvest, boolean planting, boolean cutting)
    {
    }

    private record ShapeKey(BlockPos pos, Direction face, ShapeKind kind, int distance,
                            boolean stopAtGap, int width, int height, Item tool)
    {
    }

    private static PourKey pourKey;

    private record PourKey(BlockPos origin, Fluid fluid)
    {
    }

    private ClientEvents()
    {
    }

    public static void onLogin()
    {

        XocConfigManager.apply();

        ClientUndoState.clear();

        bypassRouteHeld = false;
        bypassRoutePressed = false;

        configPushed = false;

        awaitingSync = true;
        joinTick = ticks;
    }

    public static void markSynced()
    {
        awaitingSync = false;
        configPushed = true;
    }

    public static boolean onScroll(Minecraft minecraft, double delta)
    {
        if (minecraft.player == null || minecraft.screen != null)
        {
            return false;
        }

        if (delta == 0.0D)
        {
            return false;
        }

        XocConfig live = ClientConfig.get();

        if (live.mode == ChainMode.SHAPE && live.shapeKind.isCustom()
                && (XocConfigManager.hotkeyHeld("shape_width_key")
                        || XocConfigManager.hotkeyHeld("shape_height_key")))
        {
            resizeCustomShape(minecraft, delta > 0.0D);

            return true;
        }

        if (minecraft.player.isShiftKeyDown()
                && minecraft.player.getMainHandItem().is(XOmniChain.CHAIN_TOOL))
        {
            XocNet.sendToServer(new ChainToolScrollPayload(delta > 0.0D ? 1 : -1));

            return true;
        }

        if (!XocConfigManager.chainHeld())
        {
            return false;
        }

        ChainMode current = ClientConfig.get().mode;
        boolean shift = minecraft.player.isShiftKeyDown();

        if (shift)
        {
            if (current == ChainMode.NORMAL)
            {
                int next = ClientConfig.adjustNormalLimit(delta > 0.0D);
                minecraft.player.displayClientMessage(Component.translatable(
                        "xomnichain.message.normal_max", next), true);

                return false;
            }

            if (current == ChainMode.SHAPE)
            {
                ShapeKind kind = ClientConfig.get().shapeKind.next(delta < 0.0D);
                ClientConfig.setShapeKind(kind);
                minecraft.player.displayClientMessage(Component.translatable(kind.translationKey()), true);

                return false;
            }

            if (current == ChainMode.BLAST)
            {
                int radius = ClientConfig.cycleBlastRadius(delta > 0.0D);
                int side = radius * 2 + 1;
                minecraft.player.displayClientMessage(
                        Component.translatable("xomnichain.message.blast_radius", radius, side, side), true);

                return false;
            }

            if (current == ChainMode.BIND)
            {

                XocNet.sendToServer(new BindScrollPayload(delta > 0.0D ? 1 : -1));

                return false;
            }
        }

        ChainMode mode = current.next(delta < 0.0D);
        ClientConfig.setMode(mode);
        minecraft.player.displayClientMessage(Component.translatable("xomnichain.hud.mode",
                Component.translatable("xomnichain.mode." + mode.id())), true);

        return true;
    }

    private static void resizeCustomShape(Minecraft minecraft, boolean forward)
    {
        boolean width = XocConfigManager.hotkeyHeld("shape_width_key");
        XocConfig config = ClientConfig.get();
        int step = forward ? 1 : -1;
        int next = Math.max(1, Math.min(ShapeSpec.MAX_SIDE,
                (width ? config.shapeWidth : config.shapeHeight) + step));

        if (width)
        {
            XocConfigManager.setInt("shape_width", next);
        }
        else
        {
            XocConfigManager.setInt("shape_height", next);
        }

        XocConfigManager.apply();

        XocConfig now = ClientConfig.get();
        minecraft.player.displayClientMessage(Component.translatable("xomnichain.message.shape_size",
                now.shapeWidth, now.shapeHeight), true);
    }

    private static void requestShapePreview(BlockPos pos, Direction face)
    {
        if (Minecraft.getInstance().getConnection() == null)
        {
            return;
        }

        XocNet.sendToServer(new ShapePreviewQueryPayload(pos, face));
    }

    public static void onClientTick(Minecraft minecraft)
    {
        com.xiuming.xomnichain.client.config.XocUiSelfCheck.tick(minecraft);

        if (minecraft.player == null || minecraft.level == null)
        {
            return;
        }

        XocConfigManager.tickKeys();

        ticks++;

        if (!configPushed && (!awaitingSync || ticks - joinTick > 40))
        {
            configPushed = true;
            ClientConfig.push();
        }

        ClientUndoState.tick();

        boolean cancel = minecraft.screen == null && XocConfigManager.cancelHeld();

        if (cancel && !cancelHeld)
        {
            XocNet.sendToServer(new CancelChainPayload());
        }

        cancelHeld = cancel;

        boolean undo = minecraft.screen == null && XocConfigManager.undoHeld();

        if (undo && !undoHeld)
        {
            XocNet.sendToServer(new UndoChainPayload());
        }

        undoHeld = undo;

        boolean bind = minecraft.screen == null && XocConfigManager.bindHeld();
        boolean held = minecraft.screen == null && XocConfigManager.chainHeld();

        if (held != chainHeld || bind != bindHeld)
        {
            chainHeld = held;
            bindHeld = bind;
            resendTimer = 0;
            UseKind kind = minecraft.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit
                    && minecraft.level != null
                    ? UseKind.classify(minecraft.player.getMainHandItem(),
                            minecraft.level.getBlockState(hit.getBlockPos()), minecraft.level,
                            hit.getBlockPos())
                    : null;
            net.minecraft.world.phys.BlockHitResult aimedHit =
                    minecraft.hitResult instanceof net.minecraft.world.phys.BlockHitResult h ? h : null;

            var aimedState = aimedHit == null || minecraft.level == null ? null
                    : minecraft.level.getBlockState(aimedHit.getBlockPos());
            boolean harvest = aimedState != null && minecraft.player != null
                    && XocPlatform.canHarvestBlock(minecraft.level, aimedHit.getBlockPos(), aimedState, minecraft.player);

            XOmniChain.LOGGER.info("[chain] client held={} bind={} item={} aimed={} kind={} "
                            + "harvest={} drops={}",
                    held, bind, minecraft.player == null ? "-" : minecraft.player.getMainHandItem().getItem(),
                    aimedHit == null || minecraft.level == null ? "-"
                            : minecraft.level.getBlockState(aimedHit.getBlockPos()).getBlock(),
                    kind, harvest,
                    aimedState == null || minecraft.player == null ? "-"
                            : minecraft.player.hasCorrectToolForDrops(aimedState));

            XocNet.sendToServer(new KeyStatePayload(held, bind));
        }
        else if (held && ++resendTimer >= RESEND_INTERVAL)
        {
            resendTimer = 0;
            XocNet.sendToServer(new KeyStatePayload(true, bind));
        }

        boolean pressed = minecraft.screen == null && XocConfigManager.bypassRouteHeld();

        if (pressed && !bypassRoutePressed && hasRouteBypassChannel(minecraft))
        {
            bypassRouteHeld = !bypassRouteHeld;
            XocNet.sendToServer(new RouteBypassPayload(bypassRouteHeld));
        }

        bypassRoutePressed = pressed;

        updatePreview(minecraft, held);
    }

    private static boolean hasRouteBypassChannel(Minecraft minecraft)
    {
        if (minecraft.getConnection() == null)
        {
            return false;
        }

        try
        {
            return XocNet.canSendToServer(new RouteBypassPayload(true));
        }
        catch (RuntimeException e)
        {

            return false;
        }
    }

    private static void updatePreview(Minecraft minecraft, boolean held)
    {
        long now = minecraft.level.getGameTime();

        if (!held || ClientConfig.get().mode == ChainMode.BIND)
        {
            shapeKey = null;
            pourKey = null;
            normalKey = null;
            cavityScan = null;
            normalScan = null;

            if (!ClientChainState.preview().isEmpty())
            {
                ClientChainState.setPreview(List.of(), 0);
            }

            return;
        }

        XocConfig config = ClientConfig.get();

        if (config.mode != ChainMode.NORMAL)
        {
            normalKey = null;
            normalScan = null;
            pourKey = null;
            cavityScan = null;
        }

        if (config.mode != ChainMode.SHAPE)
        {
            shapeKey = null;
        }

        if (config.mode == ChainMode.BLAST)
        {
            return;
        }

        if (!(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK)
        {
            ClientChainState.setPreview(List.of(), now + PREVIEW_LIFETIME);

            return;
        }

        BlockState state = minecraft.level.getBlockState(hit.getBlockPos());

        if (state.isAir())
        {
            ClientChainState.setPreview(List.of(), now + PREVIEW_LIFETIME);

            return;
        }

        Fluid poured = config.mode == ChainMode.NORMAL
                ? FillFluidJob.bucketFluid(minecraft.player.getMainHandItem())
                : null;

        if (poured != null)
        {
            normalKey = null;
            normalScan = null;
            BlockPos origin = FillFluidJob.pourOrigin(minecraft.level, hit.getBlockPos(),
                    hit.getDirection(), poured);

            if (!FillFluidJob.canFill(minecraft.level, origin, poured))
            {

                pourKey = null;
                ClientChainState.setPreview(List.of(), now + PREVIEW_LIFETIME);

                return;
            }

            PourKey key = new PourKey(origin.immutable(), poured);
            boolean rebuiltNow = false;

            if (!key.equals(pourKey) || cavityScan == null)
            {
                pourKey = key;
                int outlineLimit = config.previewLimit <= 0 ? Integer.MAX_VALUE : config.previewLimit;
                cavityScan = new FillFluidJob.CavityScan(minecraft.level, origin, poured,
                        Math.max(1, config.normalMaxBlocks), outlineLimit);
                cavityPublishAt = 0;
                rebuiltNow = true;

                if (!config.incrementalPreview)
                {
                    while (!cavityScan.isDone())
                    {
                        cavityScan.step(Long.MAX_VALUE);
                    }
                }
            }

            if (cavityScan.isDone() && !rebuiltNow)
            {
                ClientChainState.extendPreview(now + PREVIEW_LIFETIME);

                return;
            }

            if (!cavityScan.isDone())
            {
                cavityScan.step(System.nanoTime() + 2_000_000L);
            }

            ClientChainState.setPreviewTotal(cavityScan.total(), now + PREVIEW_LIFETIME);

            if (cavityScan.isDone() || now >= cavityPublishAt)
            {
                ClientChainState.setPreview(cavityScan.outline(), cavityScan.total(),
                        now + PREVIEW_LIFETIME);
                cavityPublishAt = now + 3;
            }
            else
            {
                ClientChainState.extendPreview(now + PREVIEW_LIFETIME);
            }

            return;
        }

        pourKey = null;
        cavityScan = null;

        if (config.mode == ChainMode.SHAPE)
        {

            Direction direction = hit.getDirection().getOpposite();
            Item tool = minecraft.player.getMainHandItem().getItem();
            ShapeKey key = new ShapeKey(hit.getBlockPos().immutable(), direction, config.shapeKind,
                    config.shapeMaxDistance, config.shapeStopAtGap, config.shapeWidth,
                    config.shapeHeight, tool);
            boolean changed = !key.equals(shapeKey);

            if (changed || now - shapeQueryTick >= SHAPE_QUERY_INTERVAL)
            {
                shapeKey = key;
                shapeQueryTick = (int) now;
                requestShapePreview(hit.getBlockPos(), hit.getDirection());
            }

            if (!changed && ClientChainState.previewFromServer())
            {
                return;
            }

            if (!changed && ClientChainState.previewValid(now))
            {
                return;
            }

            ShapeSpec spec = ShapeSpec.of(config);
            List<BlockPos> shape = ShapeScanner.collect(minecraft.level, hit.getBlockPos(),
                    direction, spec, config.shapeStopAtGap,
                    each -> TargetCollector.shapeTarget(minecraft.player, each, config));

            shape.add(0, hit.getBlockPos());

            ClientChainState.setPreview(shape, now + PREVIEW_LIFETIME);

            return;
        }

        UseKind kind = UseKind.classify(minecraft.player.getMainHandItem(), state,
                minecraft.level, hit.getBlockPos());
        boolean sameFamily = kind.isRightClick();

        boolean harvest = kind == UseKind.HARVEST || (!sameFamily && CropOps.isCrop(state));
        boolean planting = kind == UseKind.PLANT;
        boolean cutting = kind == UseKind.KNIFE;

        NormalKey key = new NormalKey(hit.getBlockPos().immutable(), hit.getDirection(), config,
                minecraft.player.getMainHandItem().getItem(), sameFamily, harvest, planting, cutting);
        boolean rebuild = !key.equals(normalKey) || normalScan == null
                || (normalScan.isDone() && now - normalBuiltAt >= NORMAL_REFRESH);
        boolean rebuiltNow = false;

        if (rebuild)
        {
            normalKey = key;
            normalBuiltAt = now;
            normalPublishAt = 0;
            rebuiltNow = true;
            boolean cane = PlantParts.isCane(state);
            boolean caneHarvest = cane && !PlantParts.isBottom(minecraft.level, hit.getBlockPos(), state);
            BiPredicate<BlockPos, BlockState> keep = null;

            if (cutting)
            {
                keep = (pos, each) -> PlantProbe.isReady(each);
            }
            else if (planting)
            {
                keep = (pos, each) -> CropOps.isFreeAbove(minecraft.level, pos);
            }
            else if (harvest)
            {

                keep = (pos, each) -> (CropOps.isRipe(each) || PlantParts.isCane(each))
                        && !(caneHarvest && PlantParts.isBottom(minecraft.level, pos, each));
            }

            int outlineLimit = config.previewLimit <= 0 ? Integer.MAX_VALUE : config.previewLimit;
            normalScan = new TargetCollector.NormalScan(minecraft.level, hit.getBlockPos(), state,
                    config, previewLimit(config), sameFamily, cutting, outlineLimit, keep);

            if (!config.incrementalPreview)
            {
                while (!normalScan.isDone())
                {
                    normalScan.step(Long.MAX_VALUE);
                }
            }
        }

        if (normalScan.isDone() && !rebuiltNow)
        {
            ClientChainState.extendPreview(now + PREVIEW_LIFETIME);

            return;
        }

        if (!normalScan.isDone())
        {
            normalScan.step(System.nanoTime() + 2_000_000L);
        }

        boolean cane = PlantParts.isCane(state);
        boolean includeOrigin = kind != UseKind.HARVEST || CropOps.isRipe(state) || cane;
        ClientChainState.setPreviewTotal(normalScan.total() + (includeOrigin ? 1 : 0),
                now + PREVIEW_LIFETIME);

        if (!normalScan.isDone() && now < normalPublishAt)
        {
            ClientChainState.extendPreview(now + PREVIEW_LIFETIME);

            return;
        }
        List<BlockPos> outline = new ArrayList<>(normalScan.outline().size() + 1);

        if (includeOrigin)
        {
            outline.add(hit.getBlockPos());
        }

        outline.addAll(normalScan.outline());
        ClientChainState.setPreview(outline, normalScan.total() + (includeOrigin ? 1 : 0),
                now + PREVIEW_LIFETIME);
        normalPublishAt = now + 3;
    }
}
