package com.xiuming.xomnichain.client.hud;

import java.util.ArrayList;
import java.util.List;

import com.xiuming.xomnichain.chain.ChainMode;
import com.xiuming.xomnichain.chain.ShapeKind;
import com.xiuming.xomnichain.client.ClientChainState;
import com.xiuming.xomnichain.client.ClientConfig;
import com.xiuming.xomnichain.config.XocConfig;
import net.minecraft.network.chat.Component;

public final class ModePanel
{
    private static final int DIM = 0xFF9A9A9A;
    private static final int NORMAL_COLOR = 0xFFE8E8E8;
    private static final int SHAPE_COLOR = 0xFF55CCFF;
    private static final int BLAST_COLOR = 0xFFFF8844;
    private static final int BIND_COLOR = 0xFF88FF88;

    private static final String TITLE_MODE = "xomnichain.hud.mode.title";
    private static final String TITLE_SUB = "xomnichain.hud.mode.sub";

    private ModePanel()
    {
    }

    public record Row(Component text, int color, boolean selected)
    {

        public Component rendered()
        {
            return this.selected
                    ? Component.literal("> ").append(this.text)
                    : Component.literal("  ").append(this.text);
        }
    }

    public static String titleKey(boolean shift)
    {
        return shift ? TITLE_SUB : TITLE_MODE;
    }

    public static List<Row> rows(XocConfig config, boolean shift)
    {
        return window(shift ? subRowsAll(config) : modeRowsAll(config));
    }

    private static List<Row> window(List<Row> all)
    {
        int n = all.size();

        if (n <= 3)
        {
            return all;
        }

        int selected = -1;

        for (int i = 0; i < n; i++)
        {
            if (all.get(i).selected())
            {
                selected = i;
                break;
            }
        }

        if (selected < 0)
        {
            return all.subList(0, 3);
        }

        Row prev = all.get((selected + n - 1) % n);
        Row current = all.get(selected);
        Row next = all.get((selected + 1) % n);

        return List.of(
                new Row(prev.text(), DIM, false),
                new Row(current.text(), current.color(), true),
                new Row(next.text(), DIM, false));
    }

    private static List<Row> modeRowsAll(XocConfig config)
    {
        List<Row> rows = new ArrayList<>();

        for (ChainMode mode : ChainMode.values())
        {
            boolean selected = mode == config.mode;
            rows.add(new Row(Component.translatable("xomnichain.hud.mode.row",
                    Component.translatable("xomnichain.mode." + mode.id()), suffix(config, mode)),
                    selected ? color(mode) : DIM, selected));
        }

        return rows;
    }

    private static List<Row> subRowsAll(XocConfig config)
    {
        List<Row> rows = new ArrayList<>();

        switch (config.mode)
        {
            case SHAPE ->
            {
                for (ShapeKind kind : ShapeKind.values())
                {
                    boolean selected = kind == config.shapeKind;
                    Component size = Component.literal(kind.isCustom()
                            ? config.shapeWidth + "x" + config.shapeHeight
                            : kind.width() + "x" + kind.height());
                    rows.add(new Row(Component.translatable("xomnichain.hud.mode.shape.entry",
                            Component.translatable(kind.translationKey()), size),
                            selected ? SHAPE_COLOR : DIM, selected));
                }
            }
            case BLAST ->
            {
                for (int radius : ClientConfig.blastRadii())
                {
                    int side = radius * 2 + 1;
                    boolean selected = radius == config.blastChunkRadius;
                    rows.add(new Row(Component.translatable("xomnichain.hud.mode.suffix.blast", side, side),
                            selected ? BLAST_COLOR : DIM, selected));
                }
            }
            case BIND ->
            {
                int priority = ClientChainState.bindPriority();
                rows.add(new Row(Component.translatable("xomnichain.hud.bind_prio",
                        Math.max(-2048, priority - 1)), DIM, false));
                rows.add(new Row(Component.translatable("xomnichain.hud.bind_prio",
                        priority), BIND_COLOR, true));
                rows.add(new Row(Component.translatable("xomnichain.hud.bind_prio",
                        Math.min(2048, priority + 1)), DIM, false));
            }
            default ->
            {
                int step = config.normalStep == 4 || config.normalStep == 8 ? config.normalStep : 2;
                int current = Math.max(1, config.normalMaxBlocks);
                int lower = Math.max(1, (current + step - 1) / step);
                int upper = (int) Math.min(500000L, (long) current * step);
                rows.add(new Row(Component.translatable("xomnichain.hud.mode.suffix.normal",
                        lower), DIM, false));
                rows.add(new Row(Component.translatable("xomnichain.hud.mode.suffix.normal",
                        current), NORMAL_COLOR, true));
                rows.add(new Row(Component.translatable("xomnichain.hud.mode.suffix.normal",
                        upper), DIM, false));
            }
        }

        return rows;
    }

    private static Component suffix(XocConfig config, ChainMode mode)
    {
        return switch (mode)
        {
            case SHAPE ->
            {
                ShapeKind kind = config.shapeKind;
                int width = kind.isCustom() ? config.shapeWidth : kind.width();
                int height = kind.isCustom() ? config.shapeHeight : kind.height();
                yield Component.translatable("xomnichain.hud.mode.shape.entry",
                        Component.translatable(kind.translationKey()),
                        Component.literal(width + "x" + height));
            }
            case BLAST ->
            {
                int side = config.blastChunkRadius * 2 + 1;
                yield Component.translatable("xomnichain.hud.mode.suffix.blast", side, side);
            }
            case BIND -> Component.translatable("xomnichain.hud.bind_prio", ClientChainState.bindPriority());
            default -> Component.translatable("xomnichain.hud.mode.suffix.normal", config.normalMaxBlocks);
        };
    }

    private static int color(ChainMode mode)
    {
        return switch (mode)
        {
            case SHAPE -> SHAPE_COLOR;
            case BLAST -> BLAST_COLOR;
            case BIND -> BIND_COLOR;
            default -> NORMAL_COLOR;
        };
    }
}
