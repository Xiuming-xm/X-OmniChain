package com.xiuming.xomnichain.client;

import java.util.ArrayList;
import java.util.List;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.chain.ChainMode;
import com.xiuming.xomnichain.chain.FillFluidJob;
import com.xiuming.xomnichain.chain.ShapeSpec;
import com.xiuming.xomnichain.chain.UseKind;
import com.xiuming.xcore.client.GuiDraw2D;
import com.xiuming.xcore.gui.GuiTheme;
import com.xiuming.xcore.hud.HudAnchor;
import com.xiuming.xcore.hud.HudPlacement;
import com.xiuming.xomnichain.client.config.XocConfigManager;
import com.xiuming.xomnichain.client.hud.ModePanel;
import com.xiuming.xomnichain.config.XocConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public final class HudRenderer
{
    private static final int NORMAL_COLOR = 0xFF6FE3C0;
    private static final int SHAPE_COLOR = 0xFF9DB8FF;
    private static final int BLAST_COLOR = 0xFFF0B45A;
    private static final int BIND_COLOR = 0xFF62DC73;
    private static final int FLUID_COLOR = 0xFF6FC8F0;
    private static final int FORCE_COLOR = 0xFFE0B44A;
    private static final int TEXT_COLOR = 0xFFEFEFEF;
    private static final int HINT_COLOR = 0xFFC8C8C8;
    private static final int UNDO_COLOR = 0xFFFFB060;
    private static final int DIM_COLOR = 0xFF9A9A9A;

    private static final int BYPASS_COLOR = 0xFFE8A0FF;

    private static final GuiTheme THEME = GuiTheme.terminalDark();

    private static final int ICON_STEP = 20;

    private static final int ROW = 12;

    private static final int PAD = 6;

    private static final int HEADER_H = 18;

    private static final int BAR_GAP = 5;

    private static final int RADIUS = 7;

    private HudRenderer()
    {
    }

    private record Line(Component text, int color, int barValue, int barMax)
    {
        static Line of(Component text, int color)
        {
            return new Line(text, color, -1, 0);
        }

        boolean hasBar()
        {
            return this.barValue >= 0 && this.barMax > 0;
        }
    }

    public static void onRenderGui(Minecraft minecraft, GuiGraphics graphics)
    {
        if (minecraft.player == null || minecraft.screen != null || minecraft.options.hideGui)
        {
            return;
        }

        XocConfig config = ClientConfig.get();
        boolean bindMode = config.mode == ChainMode.BIND;
        boolean held = XocConfigManager.chainHeld();

        drawUndoHint(minecraft, graphics);

        if (ClientEvents.bypassRouteEnabled())
        {
            drawBypassBadge(minecraft, graphics);
        }

        if (!held && !ClientChainState.isRunning() && !bindMode)
        {
            return;
        }

        int color = accentFor(config.mode);

        refreshMemo(minecraft, config);

        List<Line> lines = new ArrayList<>(8);
        boolean shift = minecraft.player.isShiftKeyDown();

        if (config.showModeList)
        {

            for (ModePanel.Row row : ModePanel.rows(config, shift))
            {
                lines.add(Line.of(row.rendered(), row.color()));
            }
        }
        else
        {
            lines.add(Line.of(Component.translatable("xomnichain.hud.mode",
                    Component.translatable("xomnichain.mode." + config.mode.id())), color));
        }

        if (bindMode && !config.showModeList)
        {
            int priority = aimedBoundPriority(minecraft);

            if (priority == Integer.MIN_VALUE)
            {
                priority = ClientChainState.bindPriority();
            }

            lines.add(Line.of(Component.translatable("xomnichain.hud.bind_prio_cur", priority),
                    TEXT_COLOR));
        }
        else if (held && !ClientChainState.isRunning())
        {
            appendActionLines(lines, config, color);
            appendPreviewLines(lines, config, color);
        }

        appendProgressLines(lines, color);

        drawPanel(graphics, minecraft, config, lines, color);
    }

    private static void appendActionLines(List<Line> lines, XocConfig config, int color)
    {
        if (config.mode == ChainMode.BLAST)
        {
            appendBlastInfo(lines, config);

            return;
        }

        if (config.mode == ChainMode.SHAPE)
        {
            ShapeSpec spec = ShapeSpec.of(config);

            lines.add(Line.of(Component.translatable("xomnichain.hud.shape_info",
                    Component.translatable(config.shapeKind.translationKey()), spec.sizeKey(),
                    spec.layers()), HINT_COLOR));
        }
        else if (memoPoured != null)
        {
            lines.add(Line.of(Component.translatable("xomnichain.hud.fill_fluid",
                    fluidName(memoPoured)), FLUID_COLOR));
        }
        else if (memoScoop)
        {
            lines.add(Line.of(Component.translatable("xomnichain.hud.fill"), HINT_COLOR));
        }
        else if (memoHint != null)
        {
            lines.add(Line.of(Component.translatable(memoHint.translationKey()), HINT_COLOR));
        }

        if (memoForced)
        {
            lines.add(Line.of(Component.translatable("xomnichain.hud.force_update"), FORCE_COLOR));
        }
    }

    private static void appendBlastInfo(List<Line> lines, XocConfig config)
    {
        Component fluid = aimedFluid(Minecraft.getInstance());

        if (fluid != null)
        {
            lines.add(Line.of(Component.translatable("xomnichain.hud.fluid_clear", fluid), FLUID_COLOR));
        }

        int side = 2 * Math.max(0, config.blastChunkRadius) + 1;
        boolean bound = !ClientChainState.bound().isEmpty();

        lines.add(Line.of(Component.translatable(bound
                ? "xomnichain.hud.blast_range_bound"
                : "xomnichain.hud.blast_range_unbound", side, side), HINT_COLOR));
    }

    private static void appendPreviewLines(List<Line> lines, XocConfig config, int color)
    {
        if (config.mode == ChainMode.BLAST)
        {
            return;
        }

        int count = ClientChainState.previewTotal();

        if (count > 0)
        {
            lines.add(Line.of(Component.translatable(memoPoured == null
                    ? "xomnichain.hud.preview_count"
                    : "xomnichain.hud.fill_fluid_count", count), color));
        }

        if (config.mode == ChainMode.SHAPE && count <= 1)
        {
            lines.add(Line.of(Component.translatable("xomnichain.hud.shape_empty"), FORCE_COLOR));
        }
    }

    private static void appendProgressLines(List<Line> lines, int color)
    {
        if (!ClientChainState.isRunning())
        {
            return;
        }

        int scanTotal = ClientChainState.scanTotal();
        int scanned = ClientChainState.scanDone();

        if (ClientChainState.capped())
        {
            lines.add(Line.of(Component.translatable("xomnichain.hud.scan_capped"), FORCE_COLOR));
        }

        if (scanTotal > 0 && scanned < scanTotal)
        {
            int percent = scanned * 100 / scanTotal;

            lines.add(new Line(Component.translatable("xomnichain.hud.scanning_progress",
                    scanned, scanTotal, percent, ClientChainState.total()), TEXT_COLOR,
                    scanned, scanTotal));

            if (ClientChainState.scanStalledMs() > 1200L)
            {
                lines.add(Line.of(Component.translatable("xomnichain.hud.scan_waiting",
                        ClientChainState.scanRemaining()), HINT_COLOR));
            }
        }
        else if (ClientChainState.total() > 0)
        {
            lines.add(new Line(Component.translatable("xomnichain.hud.progress",
                    ClientChainState.done(), ClientChainState.total()), TEXT_COLOR,
                    ClientChainState.done(), ClientChainState.total()));
        }
        else
        {
            lines.add(Line.of(Component.translatable("xomnichain.hud.loading_chunks",
                    Math.max(1, ClientChainState.scanRemaining())), TEXT_COLOR));
        }
    }

    private static void drawPanel(GuiGraphics graphics, Minecraft minecraft, XocConfig config,
                                  List<Line> lines, int color)
    {
        final int screenWidth = minecraft.getWindow().getGuiScaledWidth();
        final int screenHeight = minecraft.getWindow().getGuiScaledHeight();
        final PanelMetrics metrics = measure(minecraft, screenWidth, lines);
        final int[] origin = panelOrigin(config, screenWidth, screenHeight, metrics.width, metrics.height);
        drawVectorPanel(graphics, minecraft, origin[0], origin[1], lines, metrics, memoIcon, color);
    }

    private record PanelMetrics(int width, int height, int textWidth)
    {
    }

    private static PanelMetrics measure(Minecraft minecraft, int screenWidth, List<Line> lines)
    {
        int natural = 0;

        for (final Line line : lines)
        {
            natural = Math.max(natural, minecraft.font.width(line.text()));
        }

        final int maxPanel = Math.max(120, screenWidth - 8);
        final int textMax = Math.max(24, maxPanel - PAD * 2 - ICON_STEP);
        final int textWidth = Math.min(natural, textMax);
        final int width = Math.min(maxPanel, Math.max(120, PAD * 2 + ICON_STEP + textWidth));
        int bars = 0;

        for (int i = 1; i < lines.size(); i++)
        {
            if (lines.get(i).hasBar())
            {
                bars++;
            }
        }

        final int contentRows = Math.max(0, lines.size() - 1);
        final int height = PAD * 2 + HEADER_H + 4 + contentRows * ROW + bars * BAR_GAP;
        return new PanelMetrics(width, height, Math.max(0, width - PAD * 2 - ICON_STEP));
    }

    private static void drawVectorPanel(GuiGraphics graphics, Minecraft minecraft, int x, int y,
                                        List<Line> lines, PanelMetrics metrics, ItemStack icon, int accent)
    {
        if (lines.isEmpty())
        {
            return;
        }

        final GuiDraw2D d = new GuiDraw2D(graphics);
        final int w = metrics.width;
        final int h = metrics.height;
        d.roundedRect(x, y, w, h, RADIUS, withAlpha(THEME.panel(), 0xDC));
        d.roundedOutline(x, y, w, h, RADIUS, 1.0F, withAlpha(accent, 0x80));

        final Line header = lines.get(0);
        d.roundedRect(x + PAD, y + PAD, w - PAD * 2, HEADER_H, 5.0F, withAlpha(accent, 0x22));
        final int slotX = x + PAD + 2;
        final int slotY = y + PAD + 1;
        d.roundedRect(slotX, slotY, 16.0F, 16.0F, 4.0F, withAlpha(THEME.panelAlt(), 0xB0));

        if (icon != null && !icon.isEmpty())
        {
            graphics.renderItem(icon, slotX, slotY);
        }
        else
        {

            d.circle(slotX + 6.0F, slotY + 8.0F, 3.0F, withAlpha(accent, 0xC0));
            d.circle(slotX + 10.0F, slotY + 8.0F, 3.0F, withAlpha(accent, 0xC0));
            d.circle(slotX + 6.0F, slotY + 8.0F, 1.5F, withAlpha(THEME.panel(), 0xE0));
            d.circle(slotX + 10.0F, slotY + 8.0F, 1.5F, withAlpha(THEME.panel(), 0xE0));
        }

        final int textX = x + PAD + ICON_STEP;
        final int maxText = Math.max(8, w - PAD * 2 - ICON_STEP);
        drawClamped(graphics, minecraft, header.text(), textX, y + PAD + 5, header.color(), maxText);

        int rowY = y + PAD + HEADER_H + 4;
        final int barW = Math.max(40, Math.min(maxText, metrics.textWidth));

        for (int i = 1; i < lines.size(); i++)
        {
            final Line line = lines.get(i);
            d.roundedRect(x + PAD + 7.0F, rowY + 3.0F, 3.0F, 3.0F, 1.5F, withAlpha(line.color(), 0xCC));
            drawClamped(graphics, minecraft, line.text(), textX, rowY, line.color(), maxText);

            if (line.hasBar())
            {
                final int barY = rowY + 10;
                d.roundedRect(textX, barY, barW, 3.0F, 1.5F, withAlpha(THEME.textMuted(), 0x40));
                final int filled = Math.min(barW, (int) Math.round(barW
                        * Math.max(0, line.barValue()) / (double) line.barMax()));

                if (filled > 0)
                {
                    d.roundedRect(textX, barY, Math.max(2, filled), 3.0F, 1.5F, line.color());
                }

                rowY += ROW + BAR_GAP;
            }
            else
            {
                rowY += ROW;
            }
        }
    }

    private static List<Line> previewLines(Minecraft minecraft)
    {
        final XocConfig config = ClientConfig.get();
        final boolean shift = minecraft.player != null && minecraft.player.isShiftKeyDown();
        final List<Line> lines = new ArrayList<Line>(8);

        for (final ModePanel.Row row : ModePanel.rows(config, shift))
        {
            lines.add(Line.of(row.rendered(), row.color()));
        }

        lines.add(new Line(Component.translatable("xomnichain.hud.progress", 1234, 4096),
                TEXT_COLOR, 1234, 4096));
        return lines;
    }

    private static int accentFor(ChainMode mode)
    {
        return switch (mode)
        {
            case SHAPE -> SHAPE_COLOR;
            case BLAST -> BLAST_COLOR;
            case BIND -> BIND_COLOR;
            default -> NORMAL_COLOR;
        };
    }

    private static int withAlpha(int argb, int alpha)
    {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (argb & 0x00FFFFFF);
    }

    public static int[] panelOrigin(XocConfig config, int screenWidth, int screenHeight,
                                    int panelWidth, int panelHeight)
    {
        return panelOrigin(config, screenWidth, screenHeight, panelWidth, panelHeight,
                config.hudOffsetX, config.hudOffsetY);
    }

    public static int[] panelOrigin(XocConfig config, int screenWidth, int screenHeight,
                                    int panelWidth, int panelHeight, int offsetX, int offsetY)
    {
        return new HudPlacement(HudAnchor.byId(config.hudAnchor), offsetX, offsetY)
                .resolveOrigin(screenWidth, screenHeight, panelWidth, panelHeight);
    }

    public static void paintPreview(GuiGraphics graphics, Minecraft minecraft, int x, int y)
    {
        final List<Line> lines = previewLines(minecraft);
        final PanelMetrics metrics = measure(minecraft,
                minecraft.getWindow().getGuiScaledWidth(), lines);
        drawVectorPanel(graphics, minecraft, x, y, lines, metrics, ItemStack.EMPTY,
                accentFor(ClientConfig.get().mode));
    }

    public static int[] measurePreview(Minecraft minecraft)
    {
        final List<Line> lines = previewLines(minecraft);
        final PanelMetrics metrics = measure(minecraft,
                minecraft.getWindow().getGuiScaledWidth(), lines);
        return new int[] { metrics.width, metrics.height };
    }

    private static void drawClamped(GuiGraphics graphics, Minecraft minecraft, Component text,
                                    int x, int y, int color, int maxWidth)
    {
        String plain = text.getString();

        if (minecraft.font.width(text) > maxWidth)
        {

            String cut = minecraft.font.plainSubstrByWidth(plain, Math.max(8, maxWidth - 6)) + "…";

            graphics.drawString(minecraft.font, cut, x, y, color, true);

            return;
        }

        graphics.drawString(minecraft.font, text, x, y, color, true);
    }

    private static void drawBypassBadge(Minecraft minecraft, GuiGraphics graphics)
    {
        final Component line = Component.translatable("xomnichain.hud.route_bypass");
        final int width = minecraft.font.width(line);
        final GuiDraw2D d = new GuiDraw2D(graphics);
        d.roundedRect(4.0F, 4.0F, width + 18.0F, 18.0F, 5.0F, withAlpha(THEME.panel(), 0xD8));
        d.roundedOutline(4.0F, 4.0F, width + 18.0F, 18.0F, 5.0F, 1.0F, withAlpha(BYPASS_COLOR, 0x80));
        d.circle(12.0F, 13.0F, 2.5F, BYPASS_COLOR);
        graphics.drawString(minecraft.font, line, 17, 9, BYPASS_COLOR, true);
    }

    private static void drawUndoHint(Minecraft minecraft, GuiGraphics graphics)
    {
        if (!ClientUndoState.available())
        {
            return;
        }

        int seconds = ClientUndoState.secondsLeft();

        if (seconds <= 0)
        {
            return;
        }

        final Component line = Component.translatable("xomnichain.hud.undo", seconds);
        final int width = minecraft.font.width(line);
        final int centerX = minecraft.getWindow().getGuiScaledWidth() / 2;
        final int x = centerX - width / 2 - 8;
        final int y = minecraft.getWindow().getGuiScaledHeight() / 2 + 18;
        final GuiDraw2D d = new GuiDraw2D(graphics);
        d.roundedRect(x, y, width + 16.0F, 18.0F, 5.0F, withAlpha(THEME.panel(), 0xD8));
        d.roundedOutline(x, y, width + 16.0F, 18.0F, 5.0F, 1.0F, withAlpha(UNDO_COLOR, 0x80));
        graphics.drawString(minecraft.font, line, x + 8, y + 5, UNDO_COLOR, true);
    }

    private static long memoKey = Long.MIN_VALUE;
    private static ItemStack memoIcon = ItemStack.EMPTY;
    private static UseKind memoHint;
    private static boolean memoForced;
    private static boolean memoScoop;
    private static Fluid memoPoured;

    private static void refreshMemo(Minecraft minecraft, XocConfig config)
    {
        long tick = minecraft.level == null ? 0L : minecraft.level.getGameTime();
        BlockPos pos = minecraft.hitResult instanceof BlockHitResult hit ? hit.getBlockPos() : null;
        ItemStack hand = minecraft.player.getMainHandItem();
        boolean attack = minecraft.options.keyAttack.isDown();
        boolean use = minecraft.options.keyUse.isDown();

        long key = tick * 31L
                + (pos == null ? 0 : pos.asLong())
                + hand.getItem().hashCode() * 17L
                + config.mode.ordinal() * 7L
                + (attack ? 1 : 0)
                + (use ? 2 : 0);

        if (key == memoKey)
        {
            return;
        }

        memoKey = key;

        memoScoop = isScoopGesture(minecraft);
        memoPoured = pouredFluid(minecraft);
        memoHint = hintOf(minecraft);
        memoForced = aimedForced(minecraft, config);
        memoIcon = iconFor(minecraft);
    }

    private static final double FLUID_REACH = 6.0D;

    private static boolean isScoopGesture(Minecraft minecraft)
    {
        if (ClientConfig.get().mode != ChainMode.NORMAL || minecraft.player == null
                || minecraft.level == null)
        {
            return false;
        }

        if (minecraft.player.getMainHandItem().getItem() != Items.BUCKET)
        {
            return false;
        }

        HitResult hit = minecraft.player.pick(FLUID_REACH, 1.0F, true);

        if (!(hit instanceof BlockHitResult blockHit))
        {
            return false;
        }

        return !minecraft.level.getBlockState(blockHit.getBlockPos()).getFluidState().isEmpty();
    }

    private static Fluid pouredFluid(Minecraft minecraft)
    {
        if (ClientConfig.get().mode != ChainMode.NORMAL || minecraft.player == null
                || minecraft.level == null)
        {
            return null;
        }

        if (!(minecraft.hitResult instanceof BlockHitResult hit))
        {
            return null;
        }

        Fluid fluid = FillFluidJob.bucketFluid(minecraft.player.getMainHandItem());

        if (fluid == null)
        {
            return null;
        }

        BlockPos origin = FillFluidJob.pourOrigin(minecraft.level, hit.getBlockPos(),
                hit.getDirection(), fluid);

        return FillFluidJob.canFill(minecraft.level, origin, fluid) ? fluid : null;
    }

    private static Component aimedFluid(Minecraft minecraft)
    {
        if (minecraft.level == null || !(minecraft.hitResult instanceof BlockHitResult hit))
        {
            return null;
        }

        ItemStack hand = minecraft.player.getMainHandItem();

        if (!(hand.is(Items.BUCKET) || hand.getItem() instanceof BucketItem))
        {
            return null;
        }

        BlockState aimed = minecraft.level.getBlockState(hit.getBlockPos());

        if (!(aimed.getBlock() instanceof LiquidBlock) || aimed.getFluidState().isEmpty())
        {
            return null;
        }

        return aimed.getFluidState().createLegacyBlock().getBlock().getName();
    }

    private static ItemStack iconFor(Minecraft minecraft)
    {
        UseKind hint = memoHint;
        ItemStack hand = minecraft.player.getMainHandItem();

        if (hint != null && hint != UseKind.BREAK && !hand.isEmpty())
        {
            return hand;
        }

        if (ClientConfig.get().mode == ChainMode.BLAST && rightClicking(minecraft)
                && !hand.isEmpty() && aimedFluid(minecraft) != null)
        {
            return hand;
        }

        if (!hand.isEmpty() && (memoScoop || memoPoured != null))
        {
            return hand;
        }

        if (minecraft.hitResult instanceof BlockHitResult hit && minecraft.level != null)
        {
            BlockState aimed = minecraft.level.getBlockState(hit.getBlockPos());
            ItemStack block = aimed.getBlock().getCloneItemStack(minecraft.level, hit.getBlockPos(), aimed);

            if (!block.isEmpty())
            {
                return block;
            }

            ItemStack item = new ItemStack(aimed.getBlock().asItem());

            if (!item.isEmpty())
            {
                return item;
            }
        }

        return hand;
    }

    private static Component fluidName(Fluid fluid)
    {
        return fluid.defaultFluidState().createLegacyBlock().getBlock().getName();
    }

    private static boolean aimedForced(Minecraft minecraft, XocConfig config)
    {
        if (config.forceUpdate.isEmpty())
        {
            return false;
        }

        if (!(minecraft.hitResult instanceof BlockHitResult hit) || minecraft.level == null)
        {
            return false;
        }

        return config.forceUpdate.matches(minecraft.level.getBlockState(hit.getBlockPos()));
    }

    private static int aimedBoundPriority(Minecraft minecraft)
    {
        if (!(minecraft.hitResult instanceof BlockHitResult hit))
        {
            return Integer.MIN_VALUE;
        }

        return ClientChainState.boundPriorityAt(hit.getBlockPos());
    }

    private static UseKind hintOf(Minecraft minecraft)
    {
        if (!(minecraft.hitResult instanceof BlockHitResult hit) || minecraft.level == null)
        {
            return null;
        }

        BlockState aimed = minecraft.level.getBlockState(hit.getBlockPos());

        if (minecraft.options.keyAttack.isDown())
        {
            return UseKind.BREAK;
        }

        return UseKind.classify(minecraft.player.getMainHandItem(), aimed,
                minecraft.level, hit.getBlockPos());
    }

    private static boolean rightClicking(Minecraft minecraft)
    {
        return minecraft.screen == null && minecraft.options.keyUse.isDown();
    }
}
