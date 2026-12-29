package com.xiuming.xomnichain.chain;

import com.xiuming.xomnichain.config.XocConfig;

public record ShapeSpec(int width, int height, int layers)
{

    public static final int MAX_SIDE = 9;

    public static final int MAX_LAYERS = 256;

    public static final int MAX_BLOCKS = 65536;

    public ShapeSpec
    {
        width = clamp(width, 1, MAX_SIDE);
        height = clamp(height, 1, MAX_SIDE);
        layers = clamp(layers, 1, MAX_LAYERS);
        layers = Math.max(1, Math.min(layers, MAX_BLOCKS / (width * height)));
    }

    public static ShapeSpec of(XocConfig cfg)
    {
        if (cfg == null)
        {
            return new ShapeSpec(1, 1, 1);
        }

        ShapeKind kind = cfg.shapeKind == null ? ShapeKind.SMALL_TUNNEL : cfg.shapeKind;
        int width = kind.isCustom() ? cfg.shapeWidth : kind.width();
        int height = kind.isCustom() ? cfg.shapeHeight : kind.height();
        int layers = kind.plane() ? 1 : cfg.shapeMaxDistance;

        return new ShapeSpec(width, height, layers);
    }

    public int volume()
    {
        return this.width * this.height * this.layers;
    }

    public String sizeKey()
    {
        return this.width + "×" + this.height + "×" + this.layers;
    }

    private static int clamp(int value, int min, int max)
    {
        return Math.max(min, Math.min(max, value));
    }
}
