package com.xiuming.xomnichain.chain;

public enum ShapeKind
{

    SMALL_TUNNEL("small_tunnel", 1, 1, false),

    TUNNEL_1X2("tunnel_1x2", 1, 2, false),

    LARGE_TUNNEL("large_tunnel", 3, 3, false),

    SQUARE("square", 3, 3, true),

    CUSTOM("custom", 0, 0, false);

    private final String id;
    private final int width;
    private final int height;
    private final boolean plane;

    ShapeKind(String id, int width, int height, boolean plane)
    {
        this.id = id;
        this.width = width;
        this.height = height;
        this.plane = plane;
    }

    public String id()
    {
        return this.id;
    }

    public int width()
    {
        return this.width;
    }

    public int height()
    {
        return this.height;
    }

    public boolean plane()
    {
        return this.plane;
    }

    public boolean isCustom()
    {
        return this == CUSTOM;
    }

    public String translationKey()
    {
        return "xomnichain.shape." + this.id;
    }

    public ShapeKind next(boolean forward)
    {
        ShapeKind[] values = values();
        int step = forward ? 1 : values.length - 1;

        return values[(this.ordinal() + step) % values.length];
    }

    public static ShapeKind byId(String id)
    {
        for (ShapeKind kind : values())
        {
            if (kind.id.equals(id))
            {
                return kind;
            }
        }

        return SMALL_TUNNEL;
    }
}
